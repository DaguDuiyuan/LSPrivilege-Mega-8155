package org.lsposed.lsprivilege.data.runhost

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.Process
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.lsposed.lsprivilege.core.runhost.RunHostCode
import org.lsposed.lsprivilege.data.runhost.wire.RunHostKrpcBinderEndpoint
import org.lsposed.lsprivilege.run.IRunHost
import org.lsposed.lsprivilege.run.IRunHostKrpcEndpoint
import org.lsposed.lsprivilege.run.IRunHostCallback
import org.lsposed.lsprivilege.run.RunExecutionInputParcel
import org.lsposed.lsprivilege.run.RunExecutionPreparation
import org.lsposed.lsprivilege.runhost.appuid.AppUidRunHostService
import org.lsposed.lsprivilege.logging.rpc.AndroidKrpcTransport
import org.lsposed.lsprivilege.logging.rpc.AndroidRunHostLoggingClient
import org.lsposed.lsprivilege.logging.rpc.BarrierResult
import org.lsposed.lsprivilege.logging.rpc.RunLoggingIdentity
import org.lsposed.lsprivilege.logging.rpc.WorkerLogItem
import org.lsposed.lsprivilege.plugin.api.v2.OperationId
import org.lsposed.lsprivilege.plugin.api.v2.OperationRef
import org.lsposed.lsprivilege.plugin.api.v2.OperationSurfaceId
import org.lsposed.lsprivilege.plugin.api.v2.OperationValue
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assume
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Real App-UID H6 source coverage; execution Q travels only through the composite KRPC call. */
@RunWith(AndroidJUnit4::class)
class CompositeExecutionInstrumentationTest {
    @Test
    fun normalLoadedProfileUsesOneCompositeExecutionAndClosesFreshHost() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val nonce = InstrumentationRegistry.getArguments().getString("lsprivilege.host.deathGateNonce")
            ?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{16,80}")) }
        val runId = UUID.randomUUID().toString().replace("-", "")
        val testPid = Process.myPid()
        val marker = nonce?.let { File(context.noBackupFilesDir, "host-death-gate-$it-normal.marker") }
        val host = FixtureHost.bind("loaded-profile", runId)
        if (nonce != null && marker != null) writeGateMarker(marker, instrumentation, nonce, "NORMAL_RUNNING", runId, testPid, host.workerPid)
        try {
            val run = host.execute(Channel<Unit>(Channel.UNLIMITED).receiveAsFlow())
            run.finish()
            assertSuccessfulEventContract(run.events, run.fixture.runId, "ran:loaded-profile")
            assertTrue(run.logs.any { it.contains("FIXTURE_RUN_DECODED instrumentation-profile") })
            assertTrue(run.logs.any { it.contains("FIXTURE_RUN loaded-profile") })
            assertEquals(1, run.logs.count { it.contains("FIXTURE_RUN_CLOSED") })
            assertTrue(run.barriers.isNotEmpty())
            assertTrue(host.awaitWorkerGone())
            if (nonce != null && marker != null) {
                writeGateMarker(marker, instrumentation, nonce, "NORMAL_PASS", runId, testPid, host.workerPid)
                Log.i(TAG, "HOST_DEATH_GATE_FRESH_NORMAL_PASS nonce=$nonce runId=$runId testPid=$testPid workerPid=${host.workerPid}")
            }
        } finally {
            host.closeQuietly()
        }
    }

    @Test
    fun cooperativeStopUsesSameExecutionCallAndDeliversHandlerOnce() = runBlocking {
        val host = FixtureHost.bind("cooperative-stop")
        try {
            val commands = Channel<Unit>(Channel.UNLIMITED)
            val run = host.execute(commands.receiveAsFlow())
            withTimeout(30_000L) { run.waiting.await() }
            commands.send(Unit)
            run.finish()
            assertSuccessfulEventContract(run.events, run.fixture.runId, "ran:cooperative-stop")
            assertEquals(1, run.logs.count { it.contains("FIXTURE_STOP_REQUESTED") })
            assertEquals(1, run.logs.count { it.contains("STOP_HANDLER_ENTERED ${run.fixture.runId}") })
            assertEquals(1, run.logs.count { it.contains("FIXTURE_RUN_CLOSED") })
            assertTrue(run.barriers.isNotEmpty())
            assertTrue(host.awaitWorkerGone())
        } finally {
            host.closeQuietly()
        }
    }

    /** External emulator gate staging is opt-in and is never a runtime pass by itself. */
    @Test
    fun stageHostDeathEvidenceForExternalGateOnly() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        val nonce = args.getString("lsprivilege.host.deathGateNonce")
        Assume.assumeTrue(args.getString("lsprivilege.host.deathGate") == "true")
        Assume.assumeTrue(nonce != null && nonce.matches(Regex("[A-Za-z0-9_-]{16,80}")))
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val testPid = Process.myPid()
        check(testPid > 1)
        check(Process.myUid() == context.applicationInfo.uid) {
            "external gate requires instrumentation process to share the target app UID"
        }
        val runId = UUID.randomUUID().toString().replace("-", "")
        val marker = File(context.noBackupFilesDir, "host-death-gate-$nonce.marker")
        val host = FixtureHost.bind("gated-stop-handler", runId)
        val run = host.execute(Channel<Unit>(Channel.UNLIMITED).receiveAsFlow())
        withTimeout(30_000L) { run.waiting.await() }
        writeGateMarker(marker, instrumentation, nonce!!, "STAGED", run.fixture.runId, testPid, host.workerPid)
        Log.i(TAG, "HOST_DEATH_GATE_STAGED nonce=$nonce runId=${run.fixture.runId} workerPid=${host.workerPid} testPid=$testPid")
        // The emulator-only external gate terminates this exact instrumentation PID and owns cutoff proof.
        CountDownLatch(1).await()
    }

    private fun writeGateMarker(
        marker: File,
        instrumentation: android.app.Instrumentation,
        nonce: String,
        state: String,
        runId: String,
        testPid: Int,
        workerPid: Int,
    ) {
        check(testPid > 1)
        check(workerPid > 1)
        val context = instrumentation.targetContext
        val testCmdline = File("/proc/$testPid/cmdline").readBytes().decodeToString().substringBefore('\u0000')
        marker.writeText(listOf(
            "nonce=$nonce", "state=$state", "runId=$runId", "testPid=$testPid", "workerPid=$workerPid",
            "targetPackage=${context.packageName}", "testPackage=${instrumentation.context.packageName}",
            "targetUid=${context.applicationInfo.uid}", "testUid=${Process.myUid()}", "testCmdline=$testCmdline",
        ).joinToString("\n", postfix = "\n"))
    }


    private fun assertSuccessfulEventContract(events: List<RunHostTestSupport.Event>, runId: String, expected: String) {
        assertEquals(2, events.size)
        assertEquals("STARTED", events[0].kind)
        assertEquals(runId, events[0].runId)
        val terminal = events[1]
        assertEquals("TERMINAL", terminal.kind)
        assertEquals(runId, terminal.runId)
        assertEquals("COMPLETED", terminal.outcomeKind)
        assertEquals(OperationValue.StringValue(expected), terminal.completedValue)
        assertEquals("NONE", terminal.effect)
        assertEquals(null, terminal.runtimeFailure)
        assertEquals(listOf("1|$PLUGIN_ID|attack|run|COMPLETED|NONE|"), terminal.operationFacts)
    }

    private class FixtureHost private constructor(
        val context: Context,
        private val acquired: FixtureHostAcquisitionOrchestrator.Acquired<
            PhysicalFixture, ServiceConnection, IRunHost, RunHostKrpcBinderEndpoint, CoroutineScope,
            AndroidRunHostLoggingClient,
        >,
    ) {
        val fixture get() = acquired.fixture
        val remote get() = acquired.remote
        val client get() = acquired.client
        val scope get() = acquired.scope
        val workerPid get() = acquired.workerPid
        suspend fun execute(commands: kotlinx.coroutines.flow.Flow<Unit>): Execution {
            val logs = java.util.Collections.synchronizedList(mutableListOf<String>())
            val barriers = java.util.Collections.synchronizedList(mutableListOf<Long>())
            val waiting = CompletableDeferred<Unit>()
            val replies = Channel<BarrierResult>(Channel.UNLIMITED)
            val logging = scope.launch {
                client.connect(RunLoggingIdentity(fixture.runId, GENERATION), replies.receiveAsFlow()).collect { item ->
                    when (item) {
                        is WorkerLogItem.Record -> {
                            logs += item.value.message
                            if (item.value.message.startsWith("FIXTURE_RUN_WAITING")) waiting.complete(Unit)
                        }
                        is WorkerLogItem.Barrier -> {
                            barriers += item.value.id
                            replies.send(BarrierResult(item.value.id, complete = true))
                        }
                    }
                }
            }
            val operation = OperationRef(OperationSurfaceId(PLUGIN_ID, "attack"), OperationId("run"))
            val events = java.util.Collections.synchronizedList(mutableListOf<RunHostTestSupport.Event>())
            val execution = scope.async {
                RunHostTestSupport.execute(client, fixture.runId, operation, fixture.requestValue(), commands).collect(events::add)
            }
            return Execution(fixture, events, logs, barriers, waiting) {
                withTimeout(60_000L) { execution.await() }
                // requestClose owns worker cleanup and the final logging barrier.
                assertEquals(RunHostCode.OK.wireValue, remote.requestClose(fixture.runId, GENERATION))
                withTimeout(30_000L) { logging.join() }
                remote.destroy()
            }
        }

        suspend fun awaitWorkerGone(): Boolean = withTimeout(15_000L) {
            while (File("/proc/$workerPid").exists()) kotlinx.coroutines.delay(100)
            true
        }

        fun closeQuietly() {
            runCatching { acquired.closeOwner.close() }
            scope.cancel()
        }

        companion object {
            suspend fun bind(profileValue: String, runId: String = UUID.randomUUID().toString().replace("-", "")): FixtureHost {
                val instrumentation = InstrumentationRegistry.getInstrumentation()
                val context = instrumentation.targetContext
                val port = object : FixtureHostAcquisitionOrchestrator.Port<
                    PhysicalFixture, ServiceConnection, IRunHost, RunHostKrpcBinderEndpoint,
                    IRunHostKrpcEndpoint, CoroutineScope, AndroidRunHostLoggingClient, RunExecutionInputParcel,
                > {
                    override fun createFixture(profileValue: String) = PhysicalFixture.load(context, profileValue, runId)
                    override fun closeFixture(fixture: PhysicalFixture) = fixture.close()
                    override fun bind(fixture: PhysicalFixture): ServiceConnection {
                        val connected = CompletableDeferred<IRunHost>()
                        val connection = object : ServiceConnection {
                            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                                connected.complete(IRunHost.Stub.asInterface(binder))
                            }
                            override fun onServiceDisconnected(name: ComponentName) = Unit
                        }
                        check(context.bindService(
                            Intent(context, AppUidRunHostService::class.java), connection, Context.BIND_AUTO_CREATE,
                        )) { "could not bind non-exported AppUidRunHostService" }
                        pendingConnections[connection] = connected
                        return connection
                    }
                    override fun unbind(binding: ServiceConnection) {
                        pendingConnections.remove(binding)
                        runCatching { context.unbindService(binding) }
                    }
                    override suspend fun awaitRemote(binding: ServiceConnection, fixture: PhysicalFixture): IRunHost =
                        withTimeout(30_000L) { requireNotNull(pendingConnections[binding]).await() }
                    override fun closeRemote(remote: IRunHost, fixture: PhysicalFixture) {
                        runCatching { remote.requestClose(fixture.runId, GENERATION) }
                        runCatching { remote.destroy() }
                    }
                    override fun setCallback(remote: IRunHost, fixture: PhysicalFixture) {
                        assertEquals(RunHostCode.OK.wireValue, remote.setCallback(
                            fixture.runId, GENERATION, object : IRunHostCallback.Stub() {
                                override fun onTerminal(snapshot: org.lsposed.lsprivilege.run.RunHostSnapshot) = Unit
                            },
                        ))
                    }
                    override fun openPeer() = RunHostKrpcBinderEndpoint()
                    override fun closePeer(peer: RunHostKrpcBinderEndpoint) = peer.close()
                    override fun openEndpoint(
                        remote: IRunHost, fixture: PhysicalFixture, peer: RunHostKrpcBinderEndpoint,
                    ): IRunHostKrpcEndpoint = requireNotNull(remote.openKrpcEndpoint(fixture.runId, GENERATION, peer.binder))
                    override fun connectPeer(peer: RunHostKrpcBinderEndpoint, endpoint: IRunHostKrpcEndpoint) {
                        peer.connect(endpoint)
                    }
                    override fun createScope() = CoroutineScope(SupervisorJob() + Dispatchers.IO)
                    override fun cancelScope(scope: CoroutineScope) = scope.cancel()
                    override fun createClient(peer: RunHostKrpcBinderEndpoint, scope: CoroutineScope) =
                        AndroidRunHostLoggingClient(AndroidKrpcTransport(
                            peer, scope.coroutineContext, IBinder.getSuggestedMaxIpcSizeBytes(),
                        ))
                    override fun closeClient(client: AndroidRunHostLoggingClient) = client.close()
                    override fun inputs(fixture: PhysicalFixture): Sequence<RunExecutionInputParcel> = fixture.inputs()
                    override fun closeInput(input: RunExecutionInputParcel) { input.fd?.close() }
                    override suspend fun prepare(remote: IRunHost, fixture: PhysicalFixture, inputs: List<RunExecutionInputParcel>) {
                        val preparation = RunExecutionPreparation().also { value ->
                            value.runId = fixture.runId
                            value.generation = GENERATION
                            value.descriptor = fixture.physicalDescriptor
                            value.inputs = inputs
                        }
                        assertEquals(RunHostCode.OK.wireValue, remote.prepareExecution(preparation))
                    }
                    override suspend fun workerPid(fixture: PhysicalFixture): Int = awaitWorkerPid(context)
                }
                val orchestrator = FixtureHostAcquisitionOrchestrator(port)
                return FixtureHost(context, orchestrator.acquire(profileValue))
            }

            private val pendingConnections = java.util.Collections.synchronizedMap(mutableMapOf<ServiceConnection, CompletableDeferred<IRunHost>>())
        }
    }

    private class Execution(
        val fixture: PhysicalFixture,
        val events: List<RunHostTestSupport.Event>,
        val logs: List<String>,
        val barriers: List<Long>,
        val waiting: CompletableDeferred<Unit>,
        private val finishBlock: suspend () -> Unit,
    ) {
        suspend fun finish() = finishBlock()
    }

    private class PhysicalFixture private constructor(
        val runId: String,
        private val directory: File,
        val physicalDescriptor: ByteArray,
        private val manifestId: String,
        private val codeId: String,
        private val profileId: String,
        private val profileBytes: ByteArray,
    ) : AutoCloseable {
        fun requestValue(): OperationValue = OperationValue.ObjectValue(mapOf(
            "profile" to OperationValue.ObjectValue(mapOf(
                "recordId" to OperationValue.StringValue("instrumentation-profile"),
                "ownerGroupId" to OperationValue.StringValue(PLUGIN_ID),
                "ownerPluginId" to OperationValue.StringValue(PLUGIN_ID),
                "typeLocalId" to OperationValue.StringValue("profile"),
                "payloadDigest" to OperationValue.StringValue(sha256(profileBytes)),
                "revision" to OperationValue.SignedIntegerValue("1"),
            )),
        ))

        fun inputs(): Sequence<RunExecutionInputParcel> = sequence {
            yield(input(manifestId, File(directory, "manifest.json")))
            yield(input(codeId, File(directory, "fixture-dex.jar")))
            yield(input(profileId, File(directory, "profile.json")))
        }

        private fun input(id: String, file: File) = RunExecutionInputParcel().also {
            it.fileId = id
            it.byteCount = file.length()
            it.sha256 = sha256(file.readBytes())
            it.fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }

        override fun close() {
            directory.deleteRecursively()
        }

        companion object {
            fun load(context: Context, profileValue: String, runId: String): PhysicalFixture {
                val asset = "host-fixture-v2"
                val directory = File(context.cacheDir, "host-fixture-$runId").apply { mkdirs() }
                try {
                    for (name in listOf("manifest.json", "fixture-dex.jar", "profile.json", "physical.json")) {
                        context.assets.open("$asset/$name").use { source -> File(directory, name).outputStream().use(source::copyTo) }
                    }
                    val profileBytes = "{\"value\":\"$profileValue:$runId\"}".encodeToByteArray()
                    File(directory, "profile.json").writeBytes(profileBytes)
                    val physical = JSONObject(File(directory, "physical.json").readText())
                    physical.getJSONArray("configurations").getJSONObject(0).put("payloadDigest", sha256(profileBytes))
                    val physicalBytes = physical.toString().encodeToByteArray()
                    File(directory, "physical.json").writeBytes(physicalBytes)
                    val files = physical.getJSONArray("files")
                    val manifestId = (0 until files.length()).map { files.getJSONObject(it) }
                        .single { it.getString("role") == "MANIFEST" }.getString("id")
                    val codeId = (0 until files.length()).map { files.getJSONObject(it) }
                        .single { it.getString("role") == "CODE" }.getString("id")
                    val config = physical.getJSONArray("configurations").getJSONObject(0)
                    return PhysicalFixture(
                        runId, directory, physicalBytes, manifestId, codeId,
                        config.getString("fileId"), profileBytes,
                    )
                } catch (failure: Throwable) {
                    directory.deleteRecursively()
                    throw failure
                }
            }
        }
    }

    companion object {
        private const val GENERATION = 1L
        private const val TAG = "LSPrivilegeHostFixtureGate"
        private const val PLUGIN_ID = "dev.lsprivilege.hostfixture"

        private suspend fun awaitWorkerPid(context: Context): Int = withTimeout(15_000L) {
            val processName = context.packageName + ":flowhost"
            val manager = context.getSystemService(android.app.ActivityManager::class.java)
            while (true) {
                val pids = manager.runningAppProcesses.orEmpty()
                    .filter { it.processName == processName }.map { it.pid }
                if (pids.size == 1) return@withTimeout pids.single()
                kotlinx.coroutines.delay(100)
            }
            @Suppress("UNREACHABLE_CODE")
            0
        }

        private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
            .digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
