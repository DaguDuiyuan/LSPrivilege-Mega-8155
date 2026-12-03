package com.ghostlock.app.core.run

import com.ghostlock.app.core.log.LogHub
import com.ghostlock.app.composition.backend.BackendCatalogView
import com.ghostlock.app.composition.backend.ResolvedBackendProjection
import com.ghostlock.app.domain.backend.AbortPolicy
import com.ghostlock.app.domain.backend.BackendAvailability
import com.ghostlock.app.domain.backend.BackendAvailabilityReason
import com.ghostlock.app.domain.backend.BackendDescriptor
import com.ghostlock.app.domain.finish.FinishDefinition
import com.ghostlock.app.domain.finish.FinishRepository
import com.ghostlock.app.domain.payload.PayloadDefinition
import com.ghostlock.app.domain.payload.PayloadRepository
import com.ghostlock.app.domain.privilege.AttackExecutorState
import com.ghostlock.app.domain.privilege.ObservePrivilegeUseCase
import com.ghostlock.app.domain.run.LogFormatConfig
import com.ghostlock.app.domain.run.LogLevel
import com.ghostlock.app.domain.run.LogSinkRequest
import com.ghostlock.app.domain.run.RunCapability
import com.ghostlock.app.domain.run.RunCommand
import com.ghostlock.app.domain.run.RunPresentationPort
import com.ghostlock.app.domain.run.RunSessionPort
import com.ghostlock.app.domain.run.RunSessionPhase
import com.ghostlock.app.domain.run.RunSessionState
import com.ghostlock.app.domain.run.RunExecutionResult
import com.ghostlock.app.domain.run.LogDraft
import com.ghostlock.app.domain.run.LogOrigin
import com.ghostlock.app.domain.run.RunReport
import com.ghostlock.app.domain.run.RunTerminal
import com.ghostlock.app.domain.run.StageResult
import com.ghostlock.app.domain.run.StageState
import com.ghostlock.app.domain.run.ExitKind
import com.ghostlock.app.domain.run.DiagnosticOutcome
import com.ghostlock.app.domain.settings.OperationalPreferences
import com.ghostlock.app.domain.settings.OperationalPreferencesPort
import com.ghostlock.app.domain.settings.TerminalLogLevel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Application-scoped owner of execution admission, active work/cancellation, typed result, and accepted lease lifetime.
 *
 * @param catalogView One terminal READY catalog generation, or null before/after failed bootstrap.
 * @param availability Dynamic resource-free readiness resolver by stable backend key.
 * @param backendLabel Presentation-owned localized label resolver.
 * @param selectedKey Current selected stable backend key.
 * @param logHub Existing product log chain and read-only run-state projection.
 * @param dispatch Android freeze, request assembly, and fixed-target dispatch boundary.
 * @param sinkProvider Prebuilt unopened storage-sink provider.
 * @param presentation Shared Android presentation boundary for abort text and font resolution.
 * @param operationalPreferencesPort Actor-backed operational settings authority.
 * @param payloadRepository Actor-backed Payload authority.
 * @param finishRepository Actor-backed Finish authority.
 * @param applicationScope Application-lifetime coroutine scope.
 * @param observePrivilege Sole privilege state observer.
 */
class RunSessionCoordinator(
    private val catalogView: () -> BackendCatalogView?,
    private val availability: (String) -> BackendAvailability?,
    private val backendLabel: (String) -> String?,
    private val selectedKey: () -> String?,
    private val logHub: LogHub,
    private val dispatch: RunDispatchPort,
    private val sinkProvider: LogSinkProvider,
    private val presentation: RunPresentationPort,
    private val operationalPreferencesPort: OperationalPreferencesPort,
    private val payloadRepository: PayloadRepository,
    private val finishRepository: FinishRepository,
    private val applicationScope: CoroutineScope,
    observePrivilege: ObservePrivilegeUseCase,
) : RunSessionPort {
    private val operationalPreferences = operationalPreferencesPort.preferences
    private val privilege = observePrivilege()
    private val executionLock = Any()
    private var executionReserved = false
    private var activeExecution: Job? = null
    private var activeLogToken: Long? = null
    private var activeAbortable = false
    private var terminalClaim = TerminalClaim.NONE

    override val state: StateFlow<RunSessionState> = logHub.state

    /** Refreshes the idle projection from one current privilege and settings snapshot. */
    override fun refresh() {
        val spec = currentProjection()?.descriptor
        val executor = privilege.value.attackExecutor()
        logHub.updateContext(buildContext(spec, decision(spec, executor)))
    }

    /**
     * Captures admission, executor target, settings, Payload, and Finish before asynchronous preparation.
     *
     * @param command Exact UI-selected backend command.
     * @return Deferred acceptance result; true only after the execution session reserves its run slot.
     */
    override fun start(command: RunCommand): Deferred<Boolean> {
        val readyView = catalogView()
        val selected = selectedKey()
        val projection = readyView?.resolve(selected)?.takeIf { candidate ->
            candidate.descriptor.selectable && candidate.descriptor.key == command.backendKey
        } ?: run {
            refresh()
            return CompletableDeferred(false)
        }
        val spec = projection.descriptor
        val executor = privilege.value.attackExecutor()
        if (synchronized(executionLock) { executionReserved }) return CompletableDeferred(false)

        val preferenceCutoff = operationalPreferencesPort.snapshot()
        val inputCutoff = captureInputCutoff(projection)
        val admission = synchronized(executionLock) {
            if (executionReserved) return CompletableDeferred(false)
            decision(spec, executor).also { decision ->
                if (decision.allowed) executionReserved = true
            }
        }
        if (!admission.allowed) {
            logHub.updateContext(buildContext(spec, admission))
            return CompletableDeferred(false)
        }

        return applicationScope.async(start = CoroutineStart.UNDISPATCHED) {
            var accepted = false
            try {
            val preferences = runCatching { preferenceCutoff.await() }.getOrElse { problem ->
                logHub.updateContext(
                    buildContext(spec, admission).copy(
                        startAllowed = false,
                        blockedReasons = listOf(
                            "Operational settings snapshot failed: " + problem::class.java.simpleName,
                        ),
                    ),
                )
                return@async false
            }
            val context = buildContext(spec, admission, preferences)
            when (val prepared = dispatch.prepare(spec, executor.kind, inputCutoff)) {
                is RunDispatchPreparation.Failed -> {
                    val prefix = when (prepared.stage) {
                        RunDispatchFailureStage.FREEZE -> "Run input freeze failed: "
                        RunDispatchFailureStage.REQUEST_ASSEMBLY -> "Typed RunHost request assembly failed: "
                    }
                    logHub.updateContext(
                        context.copy(
                            startAllowed = false,
                            blockedReasons = listOf(prefix + prepared.causeTypeName),
                        ),
                    )
                    false
                }

                is RunDispatchPreparation.Prepared -> acceptPrepared(
                    lease = prepared.lease,
                    context = context,
                    preferences = preferences,
                ).also { accepted = it }
            }
            } finally {
                if (!accepted) releaseExecutionSlot()
            }
        }
    }

    /** Propagates explicit cancellation through the accepted execution. */
    override fun abort(): Boolean {
        val decision = synchronized(executionLock) {
            val current = activeExecution ?: return false
            if (!current.isActive) return false
            if (terminalClaim != TerminalClaim.NONE) return false
            if (!activeAbortable) {
                activeLogToken?.let { token ->
                    logHub.append(token, LogDraft(LogOrigin.Kotlin, LogLevel.Warn, presentation.abortDisabledMessage()))
                }
                return false
            }
            terminalClaim = TerminalClaim.ABORT
            logHub.projectPhase(RunSessionPhase.Aborting)
            current
        }
        decision.cancel(CancellationException(presentation.abortDisabledMessage()))
        return true
    }

    /** Clears only retained UI rows. */
    override fun clearTerminal() = logHub.clearTerminal()

    /** Transfers one prepared lease only after the execution session is accepted. */
    private fun acceptPrepared(
        lease: RunDispatchLease,
        context: RunSessionState,
        preferences: OperationalPreferences,
    ): Boolean {
        val request = LogSinkRequest(
            enabled = preferences.autoExportLogs,
            runId = lease.identity.runId,
            generation = lease.identity.generation,
            backendKey = lease.backendKey,
            relativePath = preferences.logExportLocation,
            formatConfig = LogFormatConfig(showTimestamp = preferences.showLogTimestamp),
        )
        val leaseClosed = AtomicBoolean(false)
        fun closeLease() {
            if (leaseClosed.compareAndSet(false, true)) lease.close()
        }
        return try {
            val token = runCatching {
                val sinks = sinkProvider.create(request) { failure ->
                    logHub.reportSinkFailure(request, failure)
                }
                logHub.start(context = context, sinkRequest = request, storageSinks = sinks)
            }.getOrNull()
            if (token == null) logHub.projectExecution(RunSessionPhase.Running, null)
            val job = applicationScope.launch(start = CoroutineStart.LAZY) {
                try {
                    val result = lease.dispatch { draft -> token?.let { logHub.append(it, draft) } }
                    finishExecution(token, result)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (problem: Throwable) {
                    finishExecution(token, RunExecutionResult.TransportFailure("execution:${problem::class.java.simpleName}"))
                }
            }
            synchronized(executionLock) {
                activeLogToken = token
                activeExecution = job
                activeAbortable = context.abortable
                terminalClaim = TerminalClaim.NONE
            }
            job.invokeOnCompletion { cause ->
                val aborted = synchronized(executionLock) {
                    if (cause is CancellationException && terminalClaim == TerminalClaim.NONE) {
                        terminalClaim = TerminalClaim.ABORT
                    }
                    terminalClaim == TerminalClaim.ABORT
                }
                try {
                    if (aborted) {
                        if (token != null) logHub.abortLogSession(token)
                        else logHub.projectExecution(RunSessionPhase.Aborted, null)
                    }
                } finally {
                    runCatching { closeLease() }
                    synchronized(executionLock) {
                        if (activeExecution === job) activeExecution = null
                        if (activeLogToken == token) activeLogToken = null
                        activeAbortable = false
                        terminalClaim = TerminalClaim.NONE
                    }
                    releaseExecutionSlot()
                }
            }
            job.start()
            true
        } catch (problem: Throwable) {
            closeLease()
            throw problem
        }
    }

    /** Captures exact actor transactions synchronously before any host preparation begins. */
    private fun captureInputCutoff(projection: ResolvedBackendProjection): RunInputCutoff {
        val spec = projection.descriptor
        return when (spec.runCapability) {
        RunCapability.PRODUCT_ROOT -> RunInputCutoff(
            backendKey = spec.key,
            pluginObjectRef = projection.objectRef,
            payload = payloadRepository.snapshot(),
            finish = finishRepository.snapshot(),
        )

        RunCapability.DIAGNOSTIC_ONLY -> RunInputCutoff(
            backendKey = spec.key,
            pluginObjectRef = projection.objectRef,
            payload = CompletableDeferred(PayloadDefinition(items = emptyList())),
            finish = CompletableDeferred(FinishDefinition()),
        )

        RunCapability.UNRESOLVED -> error("registry backend capability is unresolved")
        }
    }

    /** Resolves only the exact current selectable projection from one READY generation. */
    private fun currentProjection(): ResolvedBackendProjection? {
        val view = catalogView()
        val key = selectedKey()
        return view?.resolve(key)?.takeIf { projection -> projection.descriptor.selectable }
    }

    /** Computes one fail-closed decision from the same executor snapshot used for dispatch. */
    private fun decision(spec: BackendDescriptor?, executor: AttackExecutorState): RunDecision =
        RunAdmissionPolicy.decide(
            spec = spec,
            availability = spec?.let { availability(it.key) } ?: BackendAvailability.NotReady(
                listOf(BackendAvailabilityReason("backend-missing", "No backend is selected.")),
            ),
            context = RunAdmissionContext(
                backendRunInProgress = synchronized(executionLock) { executionReserved },
                executor = executor,
                shizukuTypedHostAvailable = dispatch.shizukuTypedHostAvailable,
            ),
        )

    /** Projects current domain facts into the existing presentation state contract. */
    private fun buildContext(
        spec: BackendDescriptor?,
        admission: RunDecision,
        preferences: OperationalPreferences = operationalPreferences.value,
    ): RunSessionState = RunSessionState(
        backendKey = spec?.key,
        backendLabel = spec?.let { descriptor ->
            backendLabel(descriptor.key) ?: descriptor.key
        } ?: "-",
        startAllowed = admission.allowed,
        blockedReasons = admission.reasons,
        abortable = spec?.abortPolicy == AbortPolicy.SAFE_DURING_RUN,
        warnOnRerun = preferences.warnOnRerun,
        showTimestamp = preferences.showLogTimestamp,
        minimumLogLevel = preferences.logLevel.toLogLevel(),
        terminalFontPath = presentation.resolveTerminalFont(preferences.terminalFontPath),
    )

    /** Releases admission after preparation failure or accepted execution finalization. */
    private fun releaseExecutionSlot() {
        synchronized(executionLock) { executionReserved = false }
    }

    /** Execution owner chooses terminal projection; summaries remain ordinary threshold-filtered drafts. */
    private fun finishExecution(token: Long?, result: RunExecutionResult) {
        val claimed = synchronized(executionLock) {
            if (terminalClaim != TerminalClaim.NONE) false
            else {
                terminalClaim = TerminalClaim.RESULT
                true
            }
        }
        if (!claimed) return

        val report = (result as? RunExecutionResult.Completed)?.report
        val phase = when {
            report?.terminal == RunTerminal.REBOOT_REQUESTED -> RunSessionPhase.HandoffRequested
            result is RunExecutionResult.Blocked -> RunSessionPhase.Idle
            else -> RunSessionPhase.Done
        }
        val summaries = when (result) {
            is RunExecutionResult.Blocked -> result.reasons.map { LogDraft(LogOrigin.Kotlin, LogLevel.Warn, it) }
            is RunExecutionResult.Refused -> result.reasons.map { LogDraft(LogOrigin.Kotlin, LogLevel.Warn, it) }
            is RunExecutionResult.TransportFailure -> listOf(LogDraft(LogOrigin.Kotlin, LogLevel.Error, result.reason))
            is RunExecutionResult.Completed -> reportSummaries(result.report)
        }
        if (token == null) logHub.projectExecution(phase, report)
        else logHub.finish(token, phase, report, summaries)
    }

    /** Keeps typed report facts in the execution owner while emitting the existing nine ordinary Info rows. */
    private fun reportSummaries(report: RunReport): List<LogDraft> = listOf(
        reportRecord("Capability", report.runCapability.name),
        reportRecord("Diagnostic", report.diagnosticOutcome.name,
            stateColor(report.diagnosticOutcome == DiagnosticOutcome.PASS, report.diagnosticOutcome == DiagnosticOutcome.FAIL)),
        stageRecord("Backend primitive", report.backendPrimitive),
        stageRecord("Root-script dispatch", report.rootScriptDispatch),
        stageRecord("Payload", report.payloadOverall, report.payloadItems.size),
        stageRecord("Finish", report.finishOverall, report.finishItems.size),
        stageRecord("Backend cleanup", report.backendCleanup),
        reportRecord("Terminal", report.terminal.name,
            stateColor(report.terminal in setOf(RunTerminal.SUCCESS, RunTerminal.DIAGNOSTIC_COMPLETE),
                report.terminal == RunTerminal.FAILED,
                report.terminal in setOf(RunTerminal.DEGRADED, RunTerminal.UNKNOWN,
                    RunTerminal.NEEDS_ATTENTION, RunTerminal.REBOOT_REQUIRED))),
        reportRecord("Product success", if (report.isProductSuccess) "YES" else "NO",
            if (report.isProductSuccess) ANSI_GREEN else null),
    )

    private fun stageRecord(name: String, stage: StageResult, count: Int? = null): LogDraft {
        val exit = if (stage.exitKind == ExitKind.NONE) "" else "/${stage.exitKind.name}=${stage.exitValue}"
        val items = count?.let { " ($it)" }.orEmpty()
        return reportRecord(name, "${stage.state.name}/${stage.reason.name}$exit$items",
            stateColor(stage.state == StageState.SUCCESS, stage.state == StageState.FAILED,
                stage.state in setOf(StageState.UNKNOWN, StageState.CANCELLED)))
    }

    private fun reportRecord(name: String, value: String, color: String? = null): LogDraft =
        LogDraft(LogOrigin.Kotlin, LogLevel.Info,
            "$name: " + if (color == null) value else color + value + ANSI_RESET)

    private fun stateColor(success: Boolean, failure: Boolean, warning: Boolean = false): String? = when {
        success -> ANSI_GREEN
        failure -> ANSI_RED
        warning -> ANSI_YELLOW
        else -> null
    }

    private companion object {
        const val ANSI_RESET = "\u001B[0m"
        const val ANSI_RED = "\u001B[31m"
        const val ANSI_GREEN = "\u001B[32m"
        const val ANSI_YELLOW = "\u001B[33m"
    }

    /** One active execution has exactly one result or abort terminal claimant. */
    private enum class TerminalClaim { NONE, RESULT, ABORT }
}

/** Maps the storage-neutral setting to the canonical run-log level. */
private fun TerminalLogLevel.toLogLevel(): LogLevel = when (this) {
    TerminalLogLevel.Verbose -> LogLevel.Verbose
    TerminalLogLevel.Debug -> LogLevel.Debug
    TerminalLogLevel.Info -> LogLevel.Info
    TerminalLogLevel.Warn -> LogLevel.Warn
    TerminalLogLevel.Error -> LogLevel.Error
}
