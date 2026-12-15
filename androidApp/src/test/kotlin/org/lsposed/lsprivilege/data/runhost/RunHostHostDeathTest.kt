package org.lsposed.lsprivilege.data.runhost

import android.os.Binder
import android.os.DeadObjectException
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.content.Intent
import org.lsposed.lsprivilege.core.runhost.RunHostArtifactKind
import org.lsposed.lsprivilege.core.runhost.RunHostCode
import org.lsposed.lsprivilege.core.runhost.RunHostIdentity
import org.lsposed.lsprivilege.core.runhost.RunHostSnapshotModel
import org.lsposed.lsprivilege.core.runhost.RunHostState
import org.lsposed.lsprivilege.data.runhost.client.RunHostClientOutcome
import org.lsposed.lsprivilege.data.runhost.client.RunHostClientTestLatches
import org.lsposed.lsprivilege.data.runhost.client.RunHostLogConnector
import org.lsposed.lsprivilege.data.runhost.client.RunHostLoggingOwner
import org.lsposed.lsprivilege.data.runhost.client.ShizukuRunHostBinding
import org.lsposed.lsprivilege.data.runhost.client.ShizukuRunHostClient
import org.lsposed.lsprivilege.data.runhost.wire.toWire
import org.lsposed.lsprivilege.domain.run.DiagnosticOutcome
import org.lsposed.lsprivilege.run.IRunHost
import org.lsposed.lsprivilege.run.IRunHostCallback
import org.lsposed.lsprivilege.run.IRunHostKrpcEndpoint
import org.lsposed.lsprivilege.run.RunHostRequest
import org.lsposed.lsprivilege.run.RunHostSnapshotReply
import org.lsposed.lsprivilege.run.RunInputArtifactParcel
import org.lsposed.lsprivilege.run.RunExecutionInputParcel
import org.lsposed.lsprivilege.run.RunExecutionPreparation
import java.io.File
import java.nio.file.Files
import org.lsposed.lsprivilege.domain.run.LogConnectorEnd
import org.lsposed.lsprivilege.domain.run.RunCapability
import org.lsposed.lsprivilege.domain.run.RunTerminal
import org.lsposed.lsprivilege.domain.run.StageResult
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.lsposed.lsprivilege.runhost.appuid.AppUidRunHostService
import org.lsposed.lsprivilege.runhost.appuid.committedInputBusiness
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** Host-death mapping remains an explicit transport failure, never a product report. */
@RunWith(RobolectricTestRunner::class)
class RunHostHostDeathTest {
    @Test
    fun abnormalPeerCallbackDeathAndUnbindCommitOneExitWhileOrderlyPeerCloseDoesNot() {
        val service = Robolectric.buildService(AppUidRunHostService::class.java).create().get()
        val exits = AtomicInteger()
        val exited = CountDownLatch(1)
        service.replaceExitActionForTest {
            exits.incrementAndGet()
            exited.countDown()
        }
        val host = IRunHost.Stub.asInterface(service.onBind(Intent()))
        val callbackBinder = ControllableBinder()
        val callback = object : IRunHostCallback {
            override fun asBinder(): IBinder = callbackBinder
            override fun onTerminal(snapshot: org.lsposed.lsprivilege.run.RunHostSnapshot) = Unit
        }
        assertEquals(RunHostCode.OK.wireValue, host.setCallback("7".repeat(32), 1L, callback))
        val appEndpoint = inertKrpcEndpoint()
        val workerEndpoint = requireNotNull(host.openKrpcEndpoint("7".repeat(32), 1L, appEndpoint))

        val executor = java.util.concurrent.Executors.newFixedThreadPool(3)
        try {
            val actions = listOf(
                executor.submit { workerEndpoint.failTransport(org.lsposed.lsprivilege.logging.rpc.AndroidKrpcFailureCode.TRANSPORT_FAILURE) },
                executor.submit { callbackBinder.die() },
                executor.submit { service.onUnbind(Intent()) },
            )
            actions.forEach { it.get(5, TimeUnit.SECONDS) }
            assertTrue(exited.await(15, TimeUnit.SECONDS))
            assertEquals(1, exits.get())
        } finally {
            executor.shutdownNow()
        }

        val orderlyService = Robolectric.buildService(AppUidRunHostService::class.java).create().get()
        val orderlyExits = AtomicInteger()
        val orderlyExited = CountDownLatch(1)
        orderlyService.replaceExitActionForTest {
            orderlyExits.incrementAndGet()
            orderlyExited.countDown()
        }
        val orderlyHost = IRunHost.Stub.asInterface(orderlyService.onBind(Intent()))
        val orderlyWorker = requireNotNull(
            orderlyHost.openKrpcEndpoint("8".repeat(32), 1L, inertKrpcEndpoint()),
        )
        orderlyWorker.closeTransport()
        assertEquals(0, orderlyExits.get())
        orderlyService.onUnbind(Intent())
        assertTrue(orderlyExited.await(15, TimeUnit.SECONDS))
        assertEquals(1, orderlyExits.get())
    }

    @Test
    fun committedAppUidExitRejectsOrdinaryBusinessWithoutReopeningCleanupControl() {
        val service = Robolectric.buildService(AppUidRunHostService::class.java).create().get()
        val field = AppUidRunHostService::class.java.getDeclaredField("exitCommitted").also { it.isAccessible = true }
        (field.get(service) as AtomicBoolean).set(true)
        val host = IRunHost.Stub.asInterface(service.onBind(Intent()))

        assertEquals(RunHostCode.HOST_DIED.wireValue, host.cancel("0".repeat(32), 1L))
        assertEquals(RunHostCode.HOST_DIED.wireValue, host.requestClose("0".repeat(32), 1L))
        assertEquals(RunHostCode.HOST_DIED.wireValue, host.getSnapshot("0".repeat(32), 1L).code)

        requestFixture().use { fixture ->
            val archive = fixture.request.pluginArchiveFd
            val artifact = fixture.request.artifacts.single().fd
            assertEquals(RunHostCode.HOST_DIED.wireValue, host.prepare(fixture.request))
            assertFalse(requireNotNull(archive).fileDescriptor.valid())
            assertFalse(requireNotNull(artifact).fileDescriptor.valid())
            assertTrue(fixture.request.pluginArchiveFd == null)
            assertTrue(fixture.request.artifacts.single().fd == null)
        }

        val inputFiles = List(2) { index -> Files.writeString(Files.createTempFile("committed-v2-$index", ".bin"), "$index") }
        val descriptors = inputFiles.map { path ->
            ParcelFileDescriptor.open(path.toFile(), ParcelFileDescriptor.MODE_READ_ONLY)
        }
        val runId = "4".repeat(32)
        val workspace = service.noBackupFilesDir.toPath().resolve("plugin-run-v2/sessions/$runId")
        workspace.toFile().deleteRecursively()
        val execution = RunExecutionPreparation().also { preparation ->
            preparation.runId = runId
            preparation.generation = 1L
            preparation.descriptor = byteArrayOf()
            preparation.inputs = descriptors.mapIndexed { index, descriptor ->
                RunExecutionInputParcel().also { input ->
                    input.fileId = "input-$index"
                    input.byteCount = 1L
                    input.sha256 = "0".repeat(64)
                    input.fd = descriptor
                }
            }
        }
        assertEquals(RunHostCode.HOST_DIED.wireValue, host.prepareExecution(execution))
        descriptors.forEach { assertFalse(it.fileDescriptor.valid()) }
        execution.inputs.forEach { assertTrue(it.fd == null) }
        assertFalse(Files.exists(workspace))

        var businessCalls = 0
        assertEquals(
            RunHostCode.HOST_DIED.wireValue,
            committedInputBusiness(
                committed = true,
                closeDecoded = { error("close failure is best-effort") },
                call = { businessCalls += 1; RunHostCode.OK.wireValue },
            ),
        )
        assertEquals(0, businessCalls)
    }

    private fun requestFixture(): TestRequestFixture {
        val directory = File(RuntimeEnvironment.getApplication().cacheDir, "host-death-test-${System.nanoTime()}")
            .apply { mkdir() }
        val archive = File(directory, "plugin.zip").apply { writeText("fake transport only") }
        val profile = File(directory, "profile.json").apply { writeText("{}") }
        val request = RunHostRequest().also { parcel ->
            parcel.runId = "0123456789abcdef0123456789abcdef"
            parcel.generation = 1L
            parcel.backendKey = "DIAGNOSE"
            parcel.pluginArchiveFd = ParcelFileDescriptor.open(archive, ParcelFileDescriptor.MODE_READ_ONLY)
            parcel.profileArtifactId = "profile"
            parcel.payloadItems = emptyList()
            parcel.finishItems = emptyList()
            parcel.artifacts = listOf(RunInputArtifactParcel().also { artifact ->
                artifact.logicalId = "profile"
                artifact.kind = RunHostArtifactKind.PROFILE.wireValue
                artifact.byteCount = profile.length()
                artifact.sha256 = "b".repeat(64)
                artifact.fd = ParcelFileDescriptor.open(profile, ParcelFileDescriptor.MODE_READ_ONLY)
            })
        }
        return TestRequestFixture(request, directory)
    }

    private fun inertKrpcEndpoint(): IRunHostKrpcEndpoint = object : IRunHostKrpcEndpoint.Stub() {
        override fun send(message: org.lsposed.lsprivilege.run.RunHostKrpcMessage) = Unit
        override fun closeTransport() = Unit
        override fun failTransport(stableCode: Int) = Unit
    }

    /** Binder death during callback registration maps to HOST_DIED. */
    @Test
    fun deadBinderCannotProduceTerminalReport() = runBlocking {
        requestFixture().use { fixture ->
            val host = object : IRunHost.Stub() {
                override fun openKrpcEndpoint(
                    runId: String,
                    generation: Long,
                    appEndpoint: IRunHostKrpcEndpoint,
                ): IRunHostKrpcEndpoint? = null

                override fun setCallback(runId: String, generation: Long, callback: IRunHostCallback): Int =
                    throw DeadObjectException()

                override fun prepare(request: RunHostRequest): Int = RunHostCode.BAD_STATE.wireValue
                override fun start(runId: String, generation: Long): Int = RunHostCode.BAD_STATE.wireValue
                override fun getSnapshot(runId: String, generation: Long): RunHostSnapshotReply =
                    RunHostSnapshotReply().also { it.code = RunHostCode.HOST_DIED.wireValue }

                override fun cancel(runId: String, generation: Long): Int = RunHostCode.HOST_DIED.wireValue
                override fun requestClose(runId: String, generation: Long): Int = RunHostCode.HOST_DIED.wireValue
                override fun prepareExecution(preparation: org.lsposed.lsprivilege.run.RunExecutionPreparation): Int = -1
                override fun destroy() = Unit
            }
            var closed = false
            val client = ShizukuRunHostClient(
                object : ShizukuRunHostBinding {
                    override suspend fun bind(): IRunHost = host
                    override fun close(host: IRunHost) {
                        closed = true
                    }
                },
                testLoggingLatches(),
            )
            val connector = RunHostLogConnector(
                RunHostIdentity(fixture.request.runId, fixture.request.generation),
            )
            val collection = async { connector.collect { } }
            val outcome = client.run(fixture.request, connector)
            assertTrue(outcome is RunHostClientOutcome.TransportFailure)
            assertEquals(
                RunHostCode.HOST_DIED,
                (outcome as RunHostClientOutcome.TransportFailure).code,
            )
            assertTrue(collection.await() is LogConnectorEnd.Incomplete)
            assertTrue(closed)
        }
    }

    /** A valid terminal is returned only after close/destroy and the expected physical binder death. */
    @Test
    fun terminalWaitsForExpectedBinderDeath() = runBlocking {
        requestFixture().use { fixture ->
            val events = CopyOnWriteArrayList<String>()
            val bindingClosed = CountDownLatch(1)
            val binder = ControllableBinder { events += "binder-death" }
            val host = TerminalHost(
                binder = binder,
                snapshot = terminalSnapshot(fixture.request),
                onTerminal = { events += "terminal-callback" },
                onRequestClose = { events += "request-close" },
                onDestroy = {
                    events += "destroy"
                    Thread(
                        {
                            if (bindingClosed.await(2L, TimeUnit.SECONDS)) binder.die()
                        },
                        "runhost-test-delayed-death",
                    ).start()
                },
            )
            val client = ShizukuRunHostClient(
                object : ShizukuRunHostBinding {
                    override suspend fun bind(): IRunHost = host

                    override fun close(host: IRunHost) {
                        events += "binding-close"
                        bindingClosed.countDown()
                    }
                },
                RunHostClientTestLatches(
                    afterTerminalDrainBeforeClose = { events += "terminal-drained" },
                    loggingOwnerFactory = testLoggingLatches().loggingOwnerFactory,
                ),
            )

            val (outcome, logEnd) = runClient(client, fixture.request)
            events += "client-return"

            assertTrue(outcome is RunHostClientOutcome.Terminal)
            assertEquals(LogConnectorEnd.Drained, logEnd)
            assertFalse(binder.isBinderAlive)
            assertEquals(
                listOf(
                    "terminal-callback",
                    "terminal-drained",
                    "request-close",
                    "destroy",
                    "binding-close",
                    "binder-death",
                    "client-return",
                ),
                events.toList(),
            )
        }
    }

    /** Binding release cannot masquerade as death; timeout quarantines until a late death arrives. */
    @Test
    fun bindingCloseWithoutDeathTimesOutAndQuarantines() = runBlocking {
        requestFixture().use { fixture ->
            val firstBinder = ControllableBinder()
            var host: IRunHost = TerminalHost(firstBinder, terminalSnapshot(fixture.request))
            var bindCount = 0
            var closeCount = 0
            val client = ShizukuRunHostClient(
                object : ShizukuRunHostBinding {
                    override suspend fun bind(): IRunHost {
                        bindCount += 1
                        return host
                    }

                    override fun close(host: IRunHost) {
                        closeCount += 1
                    }
                },
                testLoggingLatches(),
            )

            val (timedOut, firstEnd) = withTimeout(8_000L) {
                runClient(client, fixture.request)
            }
            assertEquals(
                RunHostCode.INTERNAL_CONTRACT_FAILURE,
                (timedOut as RunHostClientOutcome.TransportFailure).code,
            )
            assertEquals(LogConnectorEnd.Drained, firstEnd)
            assertTrue(firstBinder.isBinderAlive)
            assertEquals(1, bindCount)
            assertEquals(1, closeCount)

            val (quarantined, secondEnd) = runClient(client, fixture.request)
            assertEquals(
                RunHostCode.INTERNAL_CONTRACT_FAILURE,
                (quarantined as RunHostClientOutcome.TransportFailure).code,
            )
            assertTrue(secondEnd is LogConnectorEnd.Incomplete)
            assertEquals(1, bindCount)
            assertEquals(1, closeCount)

            firstBinder.die()
            val recoveredBinder = ControllableBinder()
            host = RejectingHost(recoveredBinder, dieOnDestroy = true)
            val (recovered, thirdEnd) = runClient(client, fixture.request)
            assertEquals(
                RunHostCode.INVALID_REQUEST,
                (recovered as RunHostClientOutcome.Rejected).code,
            )
            assertTrue(thirdEnd is LogConnectorEnd.Incomplete)
            assertEquals(2, bindCount)
            assertEquals(2, closeCount)
            assertFalse(recoveredBinder.isBinderAlive)
        }
    }

    private suspend fun runClient(
        client: ShizukuRunHostClient,
        request: RunHostRequest,
    ): Pair<RunHostClientOutcome, LogConnectorEnd> = coroutineScope {
        val connector = RunHostLogConnector(RunHostIdentity(request.runId, request.generation))
        val collection = async { connector.collect { } }
        client.run(request, connector) to collection.await()
    }

    /** Fake host that publishes one valid terminal snapshot and delegates teardown effects. */
    private class TerminalHost(
        private val binder: ControllableBinder,
        private val snapshot: RunHostSnapshotModel,
        private val onTerminal: () -> Unit = {},
        private val onRequestClose: () -> Unit = {},
        private val onDestroy: () -> Unit = {},
    ) : IRunHost {
        private lateinit var callback: IRunHostCallback

        override fun openKrpcEndpoint(
            runId: String,
            generation: Long,
            appEndpoint: IRunHostKrpcEndpoint,
        ): IRunHostKrpcEndpoint? = null

        override fun asBinder(): IBinder = binder

        override fun setCallback(
            runId: String,
            generation: Long,
            callback: IRunHostCallback,
        ): Int {
            this.callback = callback
            return RunHostCode.OK.wireValue
        }

        override fun prepare(request: RunHostRequest): Int = RunHostCode.OK.wireValue

        override fun start(runId: String, generation: Long): Int {
            onTerminal()
            callback.onTerminal(snapshot.toWire())
            return RunHostCode.OK.wireValue
        }

        override fun getSnapshot(runId: String, generation: Long): RunHostSnapshotReply =
            RunHostSnapshotReply().also { reply ->
                reply.code = RunHostCode.OK.wireValue
                reply.snapshot = snapshot.toWire()
            }

        override fun cancel(runId: String, generation: Long): Int = RunHostCode.BAD_STATE.wireValue

        override fun requestClose(runId: String, generation: Long): Int {
            onRequestClose()
            return RunHostCode.OK.wireValue
        }

        override fun prepareExecution(preparation: org.lsposed.lsprivilege.run.RunExecutionPreparation): Int = -1
        override fun destroy() = onDestroy()
    }

    /** Rejecting recovery host whose authorized destroy can produce the expected binder death. */
    private class RejectingHost(
        private val binder: ControllableBinder,
        private val dieOnDestroy: Boolean,
    ) : IRunHost {
        override fun asBinder(): IBinder = binder

        override fun openKrpcEndpoint(
            runId: String,
            generation: Long,
            appEndpoint: IRunHostKrpcEndpoint,
        ): IRunHostKrpcEndpoint? = null

        override fun setCallback(
            runId: String,
            generation: Long,
            callback: IRunHostCallback,
        ): Int = RunHostCode.OK.wireValue

        override fun prepare(request: RunHostRequest): Int = RunHostCode.INVALID_REQUEST.wireValue

        override fun start(runId: String, generation: Long): Int = RunHostCode.BAD_STATE.wireValue

        override fun getSnapshot(runId: String, generation: Long): RunHostSnapshotReply =
            RunHostSnapshotReply().also { it.code = RunHostCode.BAD_STATE.wireValue }

        override fun cancel(runId: String, generation: Long): Int = RunHostCode.BAD_STATE.wireValue

        override fun requestClose(runId: String, generation: Long): Int = RunHostCode.OK.wireValue

        override fun prepareExecution(preparation: org.lsposed.lsprivilege.run.RunExecutionPreparation): Int = -1
        override fun destroy() {
            if (dieOnDestroy) binder.die()
        }
    }

    private fun testLoggingLatches() = RunHostClientTestLatches(
        loggingOwnerFactory = { _, _, _, _ ->
            object : RunHostLoggingOwner {
                override suspend fun awaitLoggingCallClosed() = Unit
                override fun close() = Unit
            }
        },
    )

    /** Binder test double with explicit liveness and late-death delivery. */
    private class ControllableBinder(
        private val onDie: () -> Unit = {},
    ) : Binder() {
        private val recipients = CopyOnWriteArrayList<IBinder.DeathRecipient>()

        @Volatile
        private var alive = true

        override fun isBinderAlive(): Boolean = alive

        override fun pingBinder(): Boolean = alive

        override fun linkToDeath(recipient: IBinder.DeathRecipient, flags: Int) {
            if (!alive) throw DeadObjectException()
            recipients += recipient
        }

        override fun unlinkToDeath(recipient: IBinder.DeathRecipient, flags: Int): Boolean =
            recipients.remove(recipient)

        fun die() {
            if (!alive) return
            alive = false
            onDie()
            val current = recipients.toList()
            recipients.clear()
            current.forEach(IBinder.DeathRecipient::binderDied)
        }
    }

    /** Returns one valid terminal diagnostic snapshot for the fake transport. */
    private fun terminalSnapshot(request: RunHostRequest): RunHostSnapshotModel = RunHostSnapshotModel(
        identity = RunHostIdentity(request.runId, request.generation),
        state = RunHostState.TERMINAL,
        lastCode = RunHostCode.OK,
        runCapability = RunCapability.DIAGNOSTIC_ONLY,
        diagnosticOutcome = DiagnosticOutcome.PASS,
        backendPrimitive = StageResult.SUCCESS,
        scriptDispatch = StageResult.SUCCESS,
        payloadItems = emptyList(),
        payloadOverall = StageResult.SKIPPED,
        finishItems = emptyList(),
        finishOverall = StageResult.SKIPPED,
        backendCleanup = StageResult.SUCCESS,
        terminal = RunTerminal.DIAGNOSTIC_COMPLETE,
    )

    private class TestRequestFixture(
        val request: RunHostRequest,
        private val directory: File,
    ) : AutoCloseable {
        override fun close() {
            runCatching { request.pluginArchiveFd.close() }
            request.artifacts.forEach { artifact -> runCatching { artifact.fd.close() } }
            directory.deleteRecursively()
        }
    }
}
