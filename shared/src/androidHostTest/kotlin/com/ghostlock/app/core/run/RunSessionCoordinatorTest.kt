package com.ghostlock.app.core.run

import com.ghostlock.app.core.log.LogHub
import com.ghostlock.app.composition.backend.BackendCatalogView
import com.ghostlock.app.composition.backend.PluginObjectRef
import com.ghostlock.app.composition.backend.ResolvedBackendProjection
import com.ghostlock.app.core.runhost.RunHostIdentity
import com.ghostlock.app.domain.backend.AbortPolicy
import com.ghostlock.app.domain.backend.BackendAvailability
import com.ghostlock.app.domain.backend.BackendDescriptor
import com.ghostlock.app.domain.backend.BackendSelectionPolicy
import com.ghostlock.app.domain.backend.ExecutionDomain
import com.ghostlock.app.domain.finish.FinishDefinition
import com.ghostlock.app.domain.finish.FinishItemDefinition
import com.ghostlock.app.domain.finish.FinishKind
import com.ghostlock.app.domain.finish.FinishRepository
import com.ghostlock.app.domain.finish.FinishSeverity
import com.ghostlock.app.domain.payload.PayloadDefinition
import com.ghostlock.app.domain.payload.PayloadRepository
import com.ghostlock.app.domain.privilege.AttackExecutorKind
import com.ghostlock.app.domain.privilege.ExecutorSelectionResult
import com.ghostlock.app.domain.privilege.ObservePrivilegeUseCase
import com.ghostlock.app.domain.privilege.PrivilegePort
import com.ghostlock.app.domain.privilege.PrivilegeState
import com.ghostlock.app.domain.run.DiagnosticOutcome
import com.ghostlock.app.domain.run.LogDraft
import com.ghostlock.app.domain.run.LogLevel
import com.ghostlock.app.domain.run.LogOrigin
import com.ghostlock.app.domain.run.LogDocumentFormatter
import com.ghostlock.app.domain.run.LogFilePrefix
import com.ghostlock.app.domain.run.LogFileSink
import com.ghostlock.app.domain.run.LogFormatConfig
import com.ghostlock.app.domain.run.LogSinkBinding
import com.ghostlock.app.domain.run.LogSink
import com.ghostlock.app.domain.run.LogSinkEvent
import com.ghostlock.app.domain.run.LogSinkRequest
import com.ghostlock.app.domain.run.LogSinkRole
import com.ghostlock.app.domain.run.RunCapability
import com.ghostlock.app.domain.run.RunCommand
import com.ghostlock.app.domain.run.RunExecutionResult
import com.ghostlock.app.domain.run.RunPresentationPort
import com.ghostlock.app.domain.run.RunReport
import com.ghostlock.app.domain.run.RunSessionState
import com.ghostlock.app.domain.run.RunSessionPhase
import com.ghostlock.app.domain.run.RunTerminal
import com.ghostlock.app.domain.run.StageResult
import com.ghostlock.app.domain.settings.OperationalPreferences
import com.ghostlock.app.domain.settings.OperationalPreferencesPort
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import com.ghostlock.plugin.core.PluginContentSha256
import com.ghostlock.plugin.core.PluginPackageIdentity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Application coordinator ownership, cutoff, fixed-target, and pre-commit failure tests. */
class RunSessionCoordinatorTest {
    /** Payload, Finish, settings, and executor are captured before asynchronous preparation resumes. */
    @Test
    fun actorCutoffsAndExecutorTargetDoNotDrift() = runBlocking {
        val payload = FakePayloadRepository(PayloadDefinition(safeMode = true))
        val initialFinish = FinishDefinition(
            items = listOf(
                FinishItemDefinition(
                    id = "before-cutoff",
                    kind = FinishKind.Command,
                    severity = FinishSeverity.Normal,
                    alwaysRun = true,
                    args = listOf("echo", "before-cutoff"),
                ),
            ),
        )
        val finish = FakeFinishRepository(initialFinish)
        val preferences = FakeOperationalPreferencesPort()
        val preferenceGate = CompletableDeferred<OperationalPreferences>()
        preferences.nextSnapshot = preferenceGate
        val privilege = FakePrivilegePort(AttackExecutorKind.SHIZUKU)
        var capturedTarget: AttackExecutorKind? = null
        var capturedPayload: PayloadDefinition? = null
        var capturedFinish: FinishDefinition? = null
        val dispatch = FakeDispatch { _, target, cutoff ->
            capturedTarget = target
            capturedPayload = cutoff.payload.await()
            capturedFinish = cutoff.finish.await()
            RunDispatchPreparation.Failed(RunDispatchFailureStage.FREEZE, "Synthetic")
        }
        val fixture = fixture(payload, finish, preferences, privilege, dispatch)

        val accepted = fixture.coordinator.start(RunCommand(SPEC.key))
        payload.current = PayloadDefinition(safeMode = false)
        finish.current = FinishDefinition(items = emptyList())
        privilege.setExecutor(AttackExecutorKind.APP)
        preferenceGate.complete(preferences.current)

        assertFalse(accepted.await())
        assertEquals(AttackExecutorKind.SHIZUKU, capturedTarget)
        assertEquals(true, capturedPayload?.safeMode)
        assertEquals(initialFinish, capturedFinish)
    }

    /** Both explicit Android preparation stages preserve their stable blocked-reason prefixes. */
    @Test
    fun preparationFailuresRemainDistinctAndNeverCreateSinks() = runBlocking {
        RunDispatchFailureStage.entries.forEach { stage ->
            val providerCalls = AtomicInteger(0)
            val dispatch = FakeDispatch { _, _, _ -> RunDispatchPreparation.Failed(stage, "Synthetic") }
            val fixture = fixture(
                dispatch = dispatch,
                sinkProvider = LogSinkProvider { _, _ ->
                    providerCalls.incrementAndGet()
                    emptyList()
                },
            )
            assertFalse(fixture.coordinator.start(RunCommand(SPEC.key)).await())
            val expected = when (stage) {
                RunDispatchFailureStage.FREEZE -> "Run input freeze failed: Synthetic"
                RunDispatchFailureStage.REQUEST_ASSEMBLY ->
                    "Typed RunHost request assembly failed: Synthetic"
            }
            assertEquals(listOf(expected), fixture.hub.state.value.blockedReasons)
            assertEquals(0, providerCalls.get())
        }
    }

    /** Log sink setup failure degrades logging without rejecting accepted execution. */
    @Test
    fun providerThrowDoesNotRejectExecutionOrLeakLease() = runBlocking {
        val lease = FakeLease()
        val fixture = fixture(
            dispatch = preparedDispatch(lease),
            sinkProvider = LogSinkProvider { _, _ -> error("provider") },
        )
        assertTrue(fixture.coordinator.start(RunCommand(SPEC.key)).await())
        waitFor { lease.closeCount.get() == 1 }
        assertEquals(1, lease.dispatchCount.get())
        assertEquals(RunTerminal.DIAGNOSTIC_COMPLETE, fixture.hub.state.value.report?.terminal)
        assertEquals(1, lease.closeCount.get())
    }

    /** Invalid log-session setup degrades logging while the execution owner retains its lease. */
    @Test
    fun invalidLogSessionDoesNotRejectPreparedExecution() = runBlocking {
        val lease = FakeLease()
        val fixture = fixture(
            dispatch = preparedDispatch(lease),
            sinkProvider = LogSinkProvider { _, _ -> emptyList() },
        )
        assertTrue(fixture.coordinator.start(RunCommand(SPEC.key)).await())
        waitFor { lease.closeCount.get() == 1 }
        assertEquals(1, lease.closeCount.get())
        assertEquals(1, lease.dispatchCount.get())
        assertEquals(RunTerminal.DIAGNOSTIC_COMPLETE, fixture.hub.state.value.report?.terminal)
    }

    /** A competing start is rejected before its sink provider or prepared lease is used. */
    @Test
    fun coordinatorCompetitionRejectsBeforeStorageProvider() = runBlocking {
        val prepareGate = CompletableDeferred<Unit>()
        val lease = FakeLease()
        val dispatch = FakeDispatch { _, _, _ ->
            prepareGate.await()
            RunDispatchPreparation.Prepared(lease)
        }
        val providerCalls = AtomicInteger(0)
        val fixture = fixture(
            dispatch = dispatch,
            sinkProvider = LogSinkProvider { _, _ ->
                providerCalls.incrementAndGet()
                listOf(LogSinkBinding(LogSinkRole.PRIVATE_FILE, RecordingFileSink()))
            },
        )
        val pending = fixture.coordinator.start(RunCommand(SPEC.key))
        assertFalse(fixture.coordinator.start(RunCommand(SPEC.key)).await())
        assertEquals(0, providerCalls.get())
        prepareGate.complete(Unit)

        assertTrue(pending.await())
        waitFor { lease.closeCount.get() == 1 }
        assertEquals(1, providerCalls.get())
        assertEquals(1, lease.dispatchCount.get())
        assertEquals(1, lease.closeCount.get())
        Unit
    }

    /** Accepted commit transfers one lease, starts dispatch once, and terminates it once. */
    @Test
    fun acceptedCommitDispatchesAndClosesLeaseOnce() = runBlocking {
        val lease = FakeLease()
        val fixture = fixture(dispatch = preparedDispatch(lease))

        assertTrue(fixture.coordinator.start(RunCommand(SPEC.key)).await())
        waitFor { lease.closeCount.get() == 1 }

        assertEquals(1, lease.dispatchCount.get())
        assertEquals(1, lease.closeCount.get())
        assertEquals(RunTerminal.DIAGNOSTIC_COMPLETE, fixture.hub.state.value.report?.terminal)
    }

    @Test
    fun sourceIncompleteWarningDoesNotChangeTypedReport() = runBlocking {
        val lease = FakeLease().apply {
            drafts = listOf(
                LogDraft(LogOrigin.Native, LogLevel.Info, "accepted-prefix"),
                LogDraft(LogOrigin.Kotlin, LogLevel.Warn, "log source incomplete: marker-missing"),
            )
        }
        val fixture = fixture(dispatch = preparedDispatch(lease))

        assertTrue(fixture.coordinator.start(RunCommand(SPEC.key)).await())
        waitFor { lease.closeCount.get() == 1 && fixture.hub.state.value.report != null }
        waitFor {
            fixture.hub.state.value.entries.any { row ->
                row.message == "log source incomplete: marker-missing"
            }
        }
        assertEquals(RunTerminal.DIAGNOSTIC_COMPLETE, fixture.hub.state.value.report?.terminal)
        assertEquals(1, fixture.hub.state.value.entries.count { row ->
            row.message == "log source incomplete: marker-missing"
        })
    }

    @Test
    fun dispatchThrowClosesAcceptedLeaseOnceAndPreservesNoReport() = runBlocking {
        val lease = FakeLease().apply { dispatchFailure = IllegalStateException("dispatch") }
        val fixture = fixture(dispatch = preparedDispatch(lease))

        assertTrue(fixture.coordinator.start(RunCommand(SPEC.key)).await())
        waitFor { lease.closeCount.get() == 1 }
        assertEquals(1, lease.dispatchCount.get())
        assertEquals(null, fixture.hub.state.value.report)
        assertEquals(com.ghostlock.app.domain.run.RunSessionPhase.Done, fixture.hub.state.value.phase)
    }

    @Test
    fun slowOrFailingLogSinkDoesNotHoldExecutionSlot() = runBlocking {
        for (acceptEvents in listOf(true, false)) {
            val lease = FakeLease()
            val providerCalls = AtomicInteger(0)
            val sink = NonCompletingFileSink(acceptEvents)
            val fixture = fixture(
                dispatch = preparedDispatch(lease),
                sinkProvider = LogSinkProvider { _, _ ->
                    providerCalls.incrementAndGet()
                    listOf(LogSinkBinding(LogSinkRole.PRIVATE_FILE, sink))
                },
            )

            assertTrue(fixture.coordinator.start(RunCommand(SPEC.key)).await())
            waitFor { lease.closeCount.get() == 1 }
            assertEquals(com.ghostlock.app.domain.run.RunSessionPhase.Done, fixture.hub.state.value.phase)
            assertTrue(fixture.coordinator.start(RunCommand(SPEC.key)).await())
            waitFor { lease.closeCount.get() == 2 }
            assertEquals(2, providerCalls.get())
        }
    }

    @Test
    fun failedLogStreamDoesNotRejectExecutionAdmission() = runBlocking {
        val hub = LogHub(LogDocumentFormatter())
        val oldFile = RecordingFileSink()
        val oldToken = hub.start(
            runningContext(),
            sinkRequest(),
            listOf(LogSinkBinding(LogSinkRole.PRIVATE_FILE, oldFile)),
        )
        hub.finish(oldToken, RunSessionPhase.Done, diagnosticReport(), emptyList())
        withTimeout(5_000L) { oldFile.finished.await() }
        assertTrue(hub.filePrefix() != null)

        val triggerFile = RecordingFileSink()
        val failedDispatcher = object : LogSink {
            override fun tryEmit(event: LogSinkEvent): Boolean = error("synthetic-dispatcher-failure")
            override fun abort(reason: String) = Unit
        }
        hub.start(
            runningContext(),
            sinkRequest(),
            listOf(
                LogSinkBinding(LogSinkRole.PRIVATE_FILE, triggerFile),
                LogSinkBinding(LogSinkRole.MEDIA_STORE, failedDispatcher),
            ),
        )
        waitFor {
            LogHub::class.java.getDeclaredField("streamFailure").also { it.isAccessible = true }
                .get(hub) != null
        }
        val leases = java.util.concurrent.CopyOnWriteArrayList<FakeLease>()
        val dispatch = FakeDispatch { _, _, _ ->
            RunDispatchPreparation.Prepared(FakeLease().also(leases::add))
        }
        val createdSinks = java.util.concurrent.CopyOnWriteArrayList<RecordingFileSink>()
        val fixture = fixture(
            dispatch = dispatch,
            hub = hub,
            sinkProvider = LogSinkProvider { _, _ ->
                listOf(RecordingFileSink().also(createdSinks::add).let { sink ->
                    LogSinkBinding(LogSinkRole.PRIVATE_FILE, sink)
                })
            },
        )

        assertTrue(fixture.coordinator.start(RunCommand(SPEC.key)).await())
        waitFor { leases.size == 1 && leases[0].closeCount.get() == 1 }
        assertEquals(1, leases[0].dispatchCount.get())
        assertEquals(RunTerminal.DIAGNOSTIC_COMPLETE, hub.state.value.report?.terminal)
        assertNull(withTimeout(1_000L) { hub.filePrefix() })

        assertTrue(fixture.coordinator.start(RunCommand(SPEC.key)).await())
        waitFor { leases.size == 2 && leases[1].closeCount.get() == 1 }
        assertEquals(RunTerminal.DIAGNOSTIC_COMPLETE, hub.state.value.report?.terminal)
        assertNull(withTimeout(1_000L) { hub.filePrefix() })
        assertTrue(createdSinks.all { sink -> sink.abortCount.get() == 1 })
    }

    @Test
    fun dispatchResultTerminalClaimRejectsCompetingAbortBeforeLogCommit() = runBlocking {
        val hub = LogHub(LogDocumentFormatter())
        val lease = FakeLease().apply {
            dispatchReturnGate = CompletableDeferred()
            dispatchReturned = CountDownLatch(1)
        }
        val fixture = fixture(dispatch = preparedDispatch(lease), hub = hub)
        val hubLockField = LogHub::class.java.getDeclaredField("lock").also { it.isAccessible = true }
        val hubLock = requireNotNull(hubLockField.get(hub))
        val coordinatorLockField = RunSessionCoordinator::class.java.getDeclaredField("executionLock")
            .also { it.isAccessible = true }
        val coordinatorLock = requireNotNull(coordinatorLockField.get(fixture.coordinator))
        val terminalClaimField = RunSessionCoordinator::class.java.getDeclaredField("terminalClaim")
            .also { it.isAccessible = true }

        assertTrue(fixture.coordinator.start(RunCommand(SPEC.key)).await())
        synchronized(hubLock) {
            lease.dispatchReturnGate?.complete(Unit)
            assertTrue(lease.dispatchReturned?.await(5, TimeUnit.SECONDS) == true)
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
            var claimed = false
            while (System.nanoTime() < deadline && !claimed) {
                claimed = synchronized(coordinatorLock) {
                    requireNotNull(terminalClaimField.get(fixture.coordinator)).toString() == "RESULT"
                }
                if (!claimed) Thread.yield()
            }
            assertTrue("typed result did not claim terminal before log commit", claimed)
            assertFalse(fixture.coordinator.abort())
            assertEquals(RunSessionPhase.Running, hub.state.value.phase)
        }
        waitFor { lease.closeCount.get() == 1 }
        assertEquals(RunTerminal.DIAGNOSTIC_COMPLETE, hub.state.value.report?.terminal)
        assertEquals(RunSessionPhase.Done, hub.state.value.phase)
    }

    @Test
    fun abortTerminalClaimWinsWhenDispatchReturnsAfterCancellation() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val hub = LogHub(LogDocumentFormatter(), dispatcher)
        val lease = FakeLease().apply {
            dispatchEntered = CompletableDeferred()
            dispatchReturnGate = CompletableDeferred()
        }
        val fixture = fixture(dispatch = preparedDispatch(lease), hub = hub, applicationScope = this)

        assertTrue(fixture.coordinator.start(RunCommand(SPEC.key)).await())
        testScheduler.runCurrent()
        lease.dispatchEntered?.await()
        assertTrue(fixture.coordinator.abort())
        lease.dispatchReturnGate?.complete(Unit)
        testScheduler.runCurrent()

        assertEquals(1, lease.closeCount.get())
        assertEquals(null, hub.state.value.report)
        assertEquals(RunSessionPhase.Aborted, hub.state.value.phase)
        assertFalse(fixture.coordinator.abort())
    }

    /** Cancellation before the accepted execute body enters still closes its lease and releases the slot. */
    @Test
    fun acceptedAbortBeforeExecuteEntryClosesLeaseAndReleasesSlot() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val hub = LogHub(LogDocumentFormatter(), dispatcher)
        val lease = FakeLease()
        val fixture = fixture(
            dispatch = preparedDispatch(lease),
            hub = hub,
            applicationScope = this,
        )

        assertTrue(fixture.coordinator.start(RunCommand(SPEC.key)).await())
        assertEquals(0, lease.dispatchCount.get())
        assertTrue(fixture.coordinator.abort())
        testScheduler.runCurrent()

        assertEquals(1, lease.closeCount.get())
        assertEquals(0, lease.dispatchCount.get())
        assertEquals(com.ghostlock.app.domain.run.RunSessionPhase.Aborted, hub.state.value.phase)

        assertTrue(fixture.coordinator.start(RunCommand(SPEC.key)).await())
        assertTrue(fixture.coordinator.abort())
        testScheduler.runCurrent()
        assertEquals(2, lease.closeCount.get())
    }

    /** Creates one coordinator fixture with only the requested failure seam replaced. */
    private fun fixture(
        payload: FakePayloadRepository = FakePayloadRepository(PayloadDefinition()),
        finish: FakeFinishRepository = FakeFinishRepository(FinishDefinition()),
        preferences: FakeOperationalPreferencesPort = FakeOperationalPreferencesPort(),
        privilege: FakePrivilegePort = FakePrivilegePort(AttackExecutorKind.APP),
        dispatch: RunDispatchPort,
        sinkProvider: LogSinkProvider = LogSinkProvider { _, _ ->
            listOf(LogSinkBinding(LogSinkRole.PRIVATE_FILE, RecordingFileSink()))
        },
        hub: LogHub = LogHub(LogDocumentFormatter()),
        applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    ): Fixture {
        val coordinator = RunSessionCoordinator(
            catalogView = {
                BackendCatalogView(
                    revision = 1L,
                    projections = listOf(ResolvedBackendProjection(SPEC, PLUGIN_OBJECT)),
                )
            },
            availability = { BackendAvailability.Ready() },
            backendLabel = { "Fixture" },
            selectedKey = { SPEC.key },
            logHub = hub,
            dispatch = dispatch,
            sinkProvider = sinkProvider,
            presentation = FakePresentation,
            operationalPreferencesPort = preferences,
            payloadRepository = payload,
            finishRepository = finish,
            applicationScope = applicationScope,
            observePrivilege = ObservePrivilegeUseCase(privilege),
        )
        return Fixture(coordinator, hub)
    }

    /** Returns a dispatch port that always yields [lease]. */
    private fun preparedDispatch(lease: RunDispatchLease): RunDispatchPort =
        FakeDispatch { _, _, _ -> RunDispatchPreparation.Prepared(lease) }

    /** Waits for one asynchronous LogHub state transition. */
    private suspend fun waitFor(condition: () -> Boolean) = withTimeout(5_000L) {
        while (!condition()) delay(5L)
    }

    /** Existing startable context used to create a deliberate LogHub acceptance race. */
    private fun runningContext(): RunSessionState = RunSessionState(
        backendKey = SPEC.key,
        backendLabel = "Fixture",
        startAllowed = true,
    )

    /** Existing sink identity used by the deliberate direct LogHub run. */
    private fun sinkRequest(): LogSinkRequest = LogSinkRequest(
        enabled = false,
        runId = IDENTITY.runId,
        generation = IDENTITY.generation,
        backendKey = SPEC.key,
        relativePath = "Download/ghostlock-log",
        formatConfig = LogFormatConfig(false),
    )

    /** Legal diagnostic completion returned by fake accepted dispatches. */
    private fun diagnosticReport(): RunReport = diagnosticReportStatic()

    private data class Fixture(
        val coordinator: RunSessionCoordinator,
        val hub: LogHub,
    )

    /** Mutable privilege authority used to prove target capture. */
    private class FakePrivilegePort(initial: AttackExecutorKind) : PrivilegePort {
        private val mutable = MutableStateFlow(state(initial))
        override val state: StateFlow<PrivilegeState> = mutable

        fun setExecutor(kind: AttackExecutorKind) {
            mutable.value = state(kind)
        }

        override fun refresh() = Unit

        override suspend fun select(kind: AttackExecutorKind): ExecutorSelectionResult {
            setExecutor(kind)
            return ExecutorSelectionResult.SELECTED
        }

        private fun state(kind: AttackExecutorKind): PrivilegeState = PrivilegeState(
            selectedExecutor = kind,
            appUid = 10_000,
            shizukuAvailable = true,
            shizukuGranted = true,
        )
    }

    /** Actor-like Payload fake whose snapshot returns the value captured at invocation time. */
    private class FakePayloadRepository(initial: PayloadDefinition) : PayloadRepository {
        var current: PayloadDefinition = initial

        override fun submit(
            transform: (PayloadDefinition) -> PayloadDefinition,
        ): Deferred<PayloadDefinition> {
            current = transform(current)
            return CompletableDeferred(current)
        }

        override fun snapshot(): Deferred<PayloadDefinition> = CompletableDeferred(current)
    }

    /** Actor-like Finish fake whose snapshot returns the value captured at invocation time. */
    private class FakeFinishRepository(initial: FinishDefinition) : FinishRepository {
        var current: FinishDefinition = initial

        override fun submit(
            transform: (FinishDefinition) -> FinishDefinition,
        ): Deferred<FinishDefinition> {
            current = transform(current)
            return CompletableDeferred(current)
        }

        override fun snapshot(): Deferred<FinishDefinition> = CompletableDeferred(current)
    }

    /** Operational settings fake with an optional externally controlled snapshot completion. */
    private class FakeOperationalPreferencesPort : OperationalPreferencesPort {
        var current = OperationalPreferences(autoExportLogs = false)
        var nextSnapshot: Deferred<OperationalPreferences>? = null
        private val mutable = MutableStateFlow(current)
        override val preferences: StateFlow<OperationalPreferences> = mutable

        override fun submit(
            transform: (OperationalPreferences) -> OperationalPreferences,
        ): Deferred<OperationalPreferences> {
            current = transform(current)
            mutable.value = current
            return CompletableDeferred(current)
        }

        override suspend fun awaitInitial(): OperationalPreferences = current

        override fun snapshot(): Deferred<OperationalPreferences> =
            nextSnapshot.also { nextSnapshot = null } ?: CompletableDeferred(current)

        override fun importTerminalFont(uri: String): Deferred<Boolean> = CompletableDeferred(false)

        override fun selectLogExportDirectory(uri: String): Deferred<Boolean> = CompletableDeferred(false)
    }

    /** Lambda-backed dispatch seam with the real fixed-target port surface. */
    private class FakeDispatch(
        private val block: suspend (
            BackendDescriptor,
            AttackExecutorKind,
            RunInputCutoff,
        ) -> RunDispatchPreparation,
    ) : RunDispatchPort {
        override val shizukuTypedHostAvailable: Boolean = true

        override suspend fun prepare(
            spec: BackendDescriptor,
            target: AttackExecutorKind,
            cutoff: RunInputCutoff,
        ): RunDispatchPreparation = block(spec, target, cutoff)
    }

    /** Request lease fake that records every close invocation to detect duplicate ownership. */
    private class FakeLease : RunDispatchLease {
        override val identity: RunHostIdentity = IDENTITY
        override val backendKey: String = SPEC.key
        val dispatchCount = AtomicInteger(0)
        val closeCount = AtomicInteger(0)
        var dispatchEntered: CompletableDeferred<Unit>? = null
        var dispatchReturnGate: CompletableDeferred<Unit>? = null
        var dispatchReturned: CountDownLatch? = null
        var drafts: List<LogDraft> = emptyList()
        var dispatchFailure: Throwable? = null

        override suspend fun dispatch(
            emit: suspend (LogDraft) -> Unit,
        ): RunExecutionResult {
            dispatchCount.incrementAndGet()
            dispatchEntered?.complete(Unit)
            dispatchReturnGate?.let { gate -> withContext(NonCancellable) { gate.await() } }
            drafts.forEach { draft -> emit(draft) }
            dispatchFailure?.let { throw it }
            dispatchReturned?.countDown()
            return RunExecutionResult.Completed(diagnosticReportStatic())
        }

        override fun close() {
            closeCount.incrementAndGet()
        }
    }

    /** In-memory private-file role with observable rejection cleanup. */
    private class RecordingFileSink : LogFileSink {
        val abortCount = AtomicInteger(0)
        private val completion = CompletableDeferred<LogFilePrefix>()
        override val finished: Deferred<LogFilePrefix> = completion

        override fun tryEmit(event: LogSinkEvent): Boolean {
            if (event is LogSinkEvent.End && !completion.isCompleted) {
                val file = Files.createTempFile("run-session-log", ".txt").toFile()
                completion.complete(LogFilePrefix(file.absolutePath, 0L))
            }
            return true
        }

        override fun abort(reason: String) {
            abortCount.incrementAndGet()
            if (!completion.isCompleted) completion.completeExceptionally(IllegalStateException(reason))
        }
    }

    /** Represents a worker that never completes, or one that has failed to accept events. */
    private class NonCompletingFileSink(private val accepts: Boolean) : LogFileSink {
        override val finished: Deferred<LogFilePrefix> = CompletableDeferred()
        override fun tryEmit(event: LogSinkEvent): Boolean = accepts
        override fun abort(reason: String) = Unit
    }

    private object FakePresentation : RunPresentationPort {
        override fun abortDisabledMessage(): String = "abort-disabled"
        override fun resolveTerminalFont(reference: String?): String? = reference
        override suspend fun shareTerminal(chooserTitle: String): Boolean = true
    }

    private companion object {
        val IDENTITY = RunHostIdentity("0123456789abcdef0123456789abcdef", 1L)
        val SPEC = BackendDescriptor(
            key = "product-test",
            selectionPolicy = BackendSelectionPolicy.SELECTABLE,
            abortPolicy = AbortPolicy.SAFE_DURING_RUN,
            executionDomain = ExecutionDomain.APP_OR_SHIZUKU,
            runCapability = RunCapability.PRODUCT_ROOT,
        )
        val PLUGIN_OBJECT = PluginObjectRef(
            packageIdentity = PluginPackageIdentity("com.ghostlock.firstparty", "fixture"),
            variant = "android-arm64-v8a",
            versionCode = 1L,
            pluginContentSha256 = PluginContentSha256("a".repeat(64)),
        )

        fun diagnosticReportStatic(): RunReport = RunReport(
            runCapability = RunCapability.DIAGNOSTIC_ONLY,
            diagnosticOutcome = DiagnosticOutcome.PASS,
            backendPrimitive = StageResult.SUCCESS,
            rootScriptDispatch = StageResult.SKIPPED,
            payloadItems = emptyList(),
            payloadOverall = StageResult.SKIPPED,
            finishItems = emptyList(),
            finishOverall = StageResult.SKIPPED,
            backendCleanup = StageResult.SUCCESS,
            terminal = RunTerminal.DIAGNOSTIC_COMPLETE,
        )
    }
}
