package org.lsposed.lsprivilege.data.runhost

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Binder
import android.os.DeadObjectException
import android.os.IBinder
import android.os.Process
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.lsposed.lsprivilege.core.runhost.RunHostCode
import org.lsposed.lsprivilege.core.runhost.RunHostIdentity
import org.lsposed.lsprivilege.core.log.RunIdentity
import org.lsposed.lsprivilege.core.log.RunLoggingRequest
import org.lsposed.lsprivilege.data.logging.AndroidLogProducts
import org.lsposed.lsprivilege.data.runhost.client.AppRunHostClient
import org.lsposed.lsprivilege.data.runhost.client.RunHostClientOutcome
import org.lsposed.lsprivilege.data.runhost.client.RunHostClientTestLatches
import org.lsposed.lsprivilege.data.runhost.client.RunHostLogConnector
import org.lsposed.lsprivilege.data.runhost.client.RunHostLoggingOwner
import org.lsposed.lsprivilege.data.runhost.client.RunHostLoggingClientOwner
import org.lsposed.lsprivilege.data.runhost.client.ShizukuRunHostBinding
import org.lsposed.lsprivilege.data.runhost.client.ShizukuRunHostClient
import org.lsposed.lsprivilege.domain.run.LogConnectorEnd
import org.lsposed.lsprivilege.domain.run.LogOrigin
import org.lsposed.lsprivilege.domain.run.RunSessionState
import org.lsposed.lsprivilege.domain.settings.TerminalLogLevel
import org.lsposed.lsprivilege.logging.runtime.Log4jRuntime
import org.lsposed.lsprivilege.run.IRunHost
import org.lsposed.lsprivilege.run.IRunHostCallback
import org.lsposed.lsprivilege.run.IRunHostKrpcEndpoint
import org.lsposed.lsprivilege.run.RunHostRequest
import org.lsposed.lsprivilege.run.RunHostSnapshotReply
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import rikka.shizuku.Shizuku

/** Device lifecycle coverage for one-shot plugin hosts, rejection cleanup, and quarantine. */
@RunWith(AndroidJUnit4::class)
class PluginRunHostProcessLifecycleTest {
    /** A real App UID worker record reaches the App product file and UI once before its barrier reply. */
    @Test
    fun appUidLoggingRpcDrainsWorkerRecordIntoAppProducts() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val products = AndroidLogProducts.forApplication(context)
        Log4jRuntime.start(products.appenders())
        val loggingOwner = AtomicReference<RunHostLoggingClientOwner?>()
        RunHostRequestFixture.create(context).use { fixture ->
            val identity = RunIdentity(fixture.request.runId, fixture.request.generation)
            val productSession = products.openRun(
                RunLoggingRequest(
                    identity = identity,
                    backendKey = fixture.request.backendKey,
                    minimumLevel = TerminalLogLevel.Info,
                    showTimestamp = false,
                    automaticExport = false,
                    exportLocation = "Downloads/LSPrivilege",
                ),
                RunSessionState(
                    backendKey = fixture.request.backendKey,
                    backendLabel = fixture.request.backendKey,
                    startAllowed = true,
                ),
            )
            try {
                val client = AppRunHostClient(
                    context,
                    RunHostClientTestLatches(
                        loggingOwnerFactory = { host, ownerIdentity, scope, onIncomplete ->
                            RunHostLoggingClientOwner(host, ownerIdentity, scope, onIncomplete)
                                .also(loggingOwner::set)
                        },
                    ),
                )
                val (outcome, logEnd) = withTimeout(30_000L) { runApp(client, fixture.request) }
                assertTrue(outcome is RunHostClientOutcome.Terminal)
                val failure = loggingOwner.get()?.failureCause
                if (failure != null) {
                    throw AssertionError("logging owner failure:\n${failure.stackTraceToString()}", failure)
                }
                assertEquals(LogConnectorEnd.Drained, logEnd)

                val prefix = requireNotNull(products.privatePrefix(productSession))
                val bytes = prefix.file.readBytes().copyOf(prefix.byteLength.toInt())
                val contents = bytes.decodeToString()
                assertTrue("worker record missing from App private run log", "diagnose:start" in contents)
                val projectedRows = products.projection.state.value.entries.toList()
                    .filter { it.message == "diagnose:start" }
                assertEquals(1, projectedRows.size)
                assertEquals(LogOrigin.Kotlin, projectedRows.single().origin)
            } finally {
                products.closeRun(productSession)
            }
        }
    }

    /** Killing the actual App UID service after logging bootstrap fails the owner session as incomplete. */
    @Test
    fun appUidServiceDeathAfterLoggingBootstrapMarksSessionIncomplete() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val hostPid = CopyOnWriteArrayList<Int>()
        val client = AppRunHostClient(
            context,
            RunHostClientTestLatches(
                afterBindBeforeCallback = { hostPid += appHostPid(context) },
                loggingOwnerFactory = { host, identity, scope, onIncomplete ->
                    val owner = RunHostLoggingClientOwner(host, identity, scope, onIncomplete)
                    Process.killProcess(hostPid.single())
                    owner
                },
            ),
        )
        RunHostRequestFixture.create(context).use { fixture ->
            val (outcome, logEnd) = withTimeout(30_000L) { runApp(client, fixture.request) }
            assertEquals(RunHostCode.HOST_DIED, (outcome as RunHostClientOutcome.TransportFailure).code)
            assertTrue(logEnd is LogConnectorEnd.Incomplete)
        }
        assertEquals(1, hostPid.size)
        assertTrue(RunHostProcessProbe.awaitAppProcessGone(hostPid.single()))
    }

    /** Two accepted App runs each complete only after their one-shot binder has physically died. */
    @Test
    fun consecutiveAppRunsUseFreshOneShotHosts() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pids = CopyOnWriteArrayList<Int>()
        val client = AppRunHostClient(
            context,
            RunHostClientTestLatches(
                afterBindBeforeCallback = { pids += appHostPid(context) },
            ),
        )
        repeat(2) {
            val expectedPidIndex = pids.size
            RunHostRequestFixture.create(context).use { fixture ->
                val (outcome, logEnd) = withTimeout(30_000L) {
                    runApp(client, fixture.request)
                }
                assertTrue(outcome is RunHostClientOutcome.Terminal)
                assertEquals(LogConnectorEnd.Drained, logEnd)
            }
            assertEquals(expectedPidIndex + 1, pids.size)
            assertTrue(RunHostProcessProbe.awaitAppProcessGone(pids[expectedPidIndex]))
        }
        assertEquals(2, pids.distinct().size)
    }

    /** A real prepare rejection still tears down its host, so the same client can run again. */
    @Test
    fun prepareRejectDoesNotLeaveAnAppHostReusable() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pids = CopyOnWriteArrayList<Int>()
        val client = AppRunHostClient(
            context,
            RunHostClientTestLatches(
                afterBindBeforeCallback = { pids += appHostPid(context) },
            ),
        )
        RunHostRequestFixture.create(context).use { rejected ->
            rejected.request.backendKey = "invalid backend key"
            val (outcome, logEnd) = withTimeout(30_000L) {
                runApp(client, rejected.request)
            }
            assertTrue(outcome is RunHostClientOutcome.Rejected)
            assertTrue(logEnd is LogConnectorEnd.Incomplete)
        }
        assertEquals(1, pids.size)
        assertTrue(RunHostProcessProbe.awaitAppProcessGone(pids.single()))
        RunHostRequestFixture.create(context).use { valid ->
            val (outcome, logEnd) = withTimeout(30_000L) {
                runApp(client, valid.request)
            }
            assertTrue(outcome is RunHostClientOutcome.Terminal)
            assertEquals(LogConnectorEnd.Drained, logEnd)
        }
        assertEquals(2, pids.size)
        assertTrue(RunHostProcessProbe.awaitAppProcessGone(pids.last()))
        assertEquals(2, pids.distinct().size)
    }

    /** Two accepted Shizuku runs each use a fresh daemon(false) UserService process. */
    @Test
    fun consecutiveShizukuRunsUseFreshOneShotHosts() = runBlocking {
        assumeTrue("Shizuku shell domain is not ready", shizukuReady())
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pids = CopyOnWriteArrayList<Int>()
        val client = ShizukuRunHostClient(
            context,
            RunHostClientTestLatches(
                afterBindBeforeCallback = {
                    pids += RunHostProcessProbe.captureShizukuRunHostPid(context)
                },
            ),
        )
        repeat(2) {
            val expectedPidIndex = pids.size
            RunHostRequestFixture.create(context).use { fixture ->
                val (outcome, logEnd) = withTimeout(30_000L) {
                    runShizuku(client, fixture.request)
                }
                assertTrue(outcome is RunHostClientOutcome.Terminal)
                assertEquals(LogConnectorEnd.Drained, logEnd)
            }
            assertEquals(expectedPidIndex + 1, pids.size)
            assertTrue(RunHostProcessProbe.awaitShizukuProcessGone(pids[expectedPidIndex]))
        }
        assertEquals(2, pids.distinct().size)
    }

    /** A rejected Shizuku archive dies before a subsequent fresh UserService run starts. */
    @Test
    fun prepareRejectDoesNotLeaveAShizukuHostReusable() = runBlocking {
        assumeTrue("Shizuku shell domain is not ready", shizukuReady())
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pids = CopyOnWriteArrayList<Int>()
        val client = ShizukuRunHostClient(
            context,
            RunHostClientTestLatches(
                afterBindBeforeCallback = {
                    pids += RunHostProcessProbe.captureShizukuRunHostPid(context)
                },
            ),
        )
        RunHostRequestFixture.create(context).use { rejected ->
            rejected.request.backendKey = "invalid backend key"
            val (outcome, logEnd) = withTimeout(30_000L) {
                runShizuku(client, rejected.request)
            }
            assertTrue(outcome is RunHostClientOutcome.Rejected)
            assertTrue(logEnd is LogConnectorEnd.Incomplete)
        }
        assertEquals(1, pids.size)
        assertTrue(RunHostProcessProbe.awaitShizukuProcessGone(pids.single()))
        RunHostRequestFixture.create(context).use { valid ->
            val (outcome, logEnd) = withTimeout(30_000L) {
                runShizuku(client, valid.request)
            }
            assertTrue(outcome is RunHostClientOutcome.Terminal)
            assertEquals(LogConnectorEnd.Drained, logEnd)
        }
        assertEquals(2, pids.size)
        assertTrue(RunHostProcessProbe.awaitShizukuProcessGone(pids.last()))
        assertEquals(2, pids.distinct().size)
    }

    /** A live binder that misses teardown is quarantined until its late death is observed. */
    @Test
    fun teardownTimeoutQuarantinesUntilLateBinderDeath() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val firstBinder = ControllableBinder()
        var host: IRunHost = RejectingHost(firstBinder, dieOnDestroy = false)
        var bindCount = 0
        val client = ShizukuRunHostClient(
            object : ShizukuRunHostBinding {
                override suspend fun bind(): IRunHost {
                    bindCount += 1
                    return host
                }

                override fun close(host: IRunHost) = Unit
            },
            RunHostClientTestLatches(
                loggingOwnerFactory = { _, _, _, _ ->
                    object : RunHostLoggingOwner {
                        override suspend fun awaitLoggingCallClosed() = Unit

                        override fun close() = Unit
                    }
                },
            ),
        )
        RunHostRequestFixture.create(context).use { fixture ->
            val (timedOut, firstEnd) = withTimeout(8_000L) {
                runShizuku(client, fixture.request)
            }
            assertEquals(
                RunHostCode.INTERNAL_CONTRACT_FAILURE,
                (timedOut as RunHostClientOutcome.TransportFailure).code,
            )
            assertTrue(firstEnd is LogConnectorEnd.Incomplete)
            assertEquals(1, bindCount)

            val (quarantined, secondEnd) = runShizuku(client, fixture.request)
            assertEquals(
                RunHostCode.INTERNAL_CONTRACT_FAILURE,
                (quarantined as RunHostClientOutcome.TransportFailure).code,
            )
            assertTrue(secondEnd is LogConnectorEnd.Incomplete)
            assertEquals(1, bindCount)

            firstBinder.die()
            val recoveredBinder = ControllableBinder()
            host = RejectingHost(recoveredBinder, dieOnDestroy = true)
            val (recovered, thirdEnd) = runShizuku(client, fixture.request)
            assertEquals(RunHostCode.INVALID_REQUEST, (recovered as RunHostClientOutcome.Rejected).code)
            assertTrue(thirdEnd is LogConnectorEnd.Incomplete)
            assertEquals(2, bindCount)
            assertTrue(!recoveredBinder.isBinderAlive)
        }
    }

    /**
     * External shell-only gate: killing the instrumentation process after bind must interrupt adb
     * instrumentation rather than produce a JUnit PASS. Normal suites skip this method.
     */
    @Test
    fun externalGateKillsMainProcessAfterRunHostBind(): Unit = runBlocking {
        assumeTrue(
            "run with -e $KILL_MAIN_AFTER_BIND_ARGUMENT true; success is instrumentation connection loss",
            InstrumentationRegistry.getArguments().getString(KILL_MAIN_AFTER_BIND_ARGUMENT) == "true",
        )
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        RunHostRequestFixture.create(context).use { fixture ->
            val client = AppRunHostClient(
                context,
                RunHostClientTestLatches(
                    afterBindBeforeCallback = {
                        recordAppHostPid(context, "after-bind-before-callback")
                        Process.killProcess(Process.myPid())
                    },
                ),
            )
            runApp(client, fixture.request)
            error("instrumentation survived the external kill-main gate")
        }
    }

    /** Shell-only gate for Shizuku's daemon(false) cleanup after terminal drain but before close. */
    @Test
    fun externalGateKillsMainProcessAfterTerminalDrain(): Unit = runBlocking {
        assumeTrue(
            "run with -e $KILL_MAIN_AFTER_TERMINAL_ARGUMENT true; success is instrumentation connection loss",
            InstrumentationRegistry.getArguments().getString(KILL_MAIN_AFTER_TERMINAL_ARGUMENT) == "true",
        )
        assumeTrue(
            "Shizuku shell domain is not ready",
            shizukuReady(),
        )
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        RunHostRequestFixture.create(context).use { fixture ->
            val client = ShizukuRunHostClient(
                context,
                RunHostClientTestLatches(
                    afterTerminalDrainBeforeClose = {
                        val hostPid = RunHostProcessProbe.captureShizukuRunHostPid(context)
                        recordExternalGate("after-terminal-drain-before-close", "shizuku", hostPid)
                        Process.killProcess(Process.myPid())
                    },
                ),
            )
            runShizuku(client, fixture.request)
            error("instrumentation survived the external kill-main gate")
        }
    }

    private fun appHostPid(context: Context): Int {
        val processName = context.packageName + ":flowhost"
        val matches = context.getSystemService(ActivityManager::class.java)
            .runningAppProcesses.orEmpty()
            .filter { process -> process.processName == processName }
        require(matches.size == 1) { "expected one $processName process, found ${matches.size}" }
        return matches.single().pid
    }

    private fun recordAppHostPid(context: Context, phase: String) {
        recordExternalGate(phase, "app", appHostPid(context))
    }

    private fun shizukuReady(): Boolean = runCatching {
        Shizuku.pingBinder() &&
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED &&
            Shizuku.getUid() == SHELL_UID &&
            Shizuku.getSELinuxContext()?.contains(SHELL_DOMAIN) == true
    }.getOrDefault(false)

    private fun recordExternalGate(phase: String, domain: String, pid: Int) {
        Log.i(
            EXTERNAL_GATE_TAG,
            "PluginRunHostProcessLifecycleTest.kt:$phase domain=$domain runHostPid=$pid",
        )
    }

    private suspend fun runApp(
        client: AppRunHostClient,
        request: RunHostRequest,
    ): Pair<RunHostClientOutcome, LogConnectorEnd> = coroutineScope {
        val connector = RunHostLogConnector(RunHostIdentity(request.runId, request.generation))
        val collection = async { connector.collect { } }
        client.run(request, connector) to collection.await()
    }

    private suspend fun runShizuku(
        client: ShizukuRunHostClient,
        request: RunHostRequest,
    ): Pair<RunHostClientOutcome, LogConnectorEnd> = coroutineScope {
        val connector = RunHostLogConnector(RunHostIdentity(request.runId, request.generation))
        val collection = async { connector.collect { } }
        client.run(request, connector) to collection.await()
    }

    /** Minimal rejecting host whose binder death can be delayed past the client timeout. */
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

        override fun prepareExecution(preparation: org.lsposed.lsprivilege.run.RunExecutionPreparation): Int =
            RunHostCode.INVALID_REQUEST.wireValue

        override fun start(runId: String, generation: Long): Int = RunHostCode.BAD_STATE.wireValue

        override fun getSnapshot(runId: String, generation: Long): RunHostSnapshotReply =
            RunHostSnapshotReply().also { it.code = RunHostCode.BAD_STATE.wireValue }

        override fun cancel(runId: String, generation: Long): Int = RunHostCode.BAD_STATE.wireValue

        override fun requestClose(runId: String, generation: Long): Int = RunHostCode.OK.wireValue

        override fun destroy() {
            if (dieOnDestroy) binder.die()
        }
    }

    /** Binder test double with explicit late-death delivery and real liveness transitions. */
    private class ControllableBinder : Binder() {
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
            val current = recipients.toList()
            recipients.clear()
            current.forEach(IBinder.DeathRecipient::binderDied)
        }
    }

    private companion object {
        const val KILL_MAIN_AFTER_BIND_ARGUMENT = "lsprivilege.runhost.kill-main-after-bind"
        const val KILL_MAIN_AFTER_TERMINAL_ARGUMENT = "lsprivilege.runhost.kill-main-after-terminal"
        const val EXTERNAL_GATE_TAG = "LSPrivilegeRunHostGate"
        const val SHELL_UID = 2000
        const val SHELL_DOMAIN = "u:r:shell:s0"
    }
}
