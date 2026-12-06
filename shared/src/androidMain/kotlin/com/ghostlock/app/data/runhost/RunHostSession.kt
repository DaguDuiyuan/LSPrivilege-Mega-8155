package com.ghostlock.app.data.runhost

import android.content.Context
import com.ghostlock.app.core.runhost.RunHostCode
import com.ghostlock.app.core.runhost.RunHostEventSink
import com.ghostlock.app.core.runhost.RunHostIdentity
import com.ghostlock.app.core.runhost.RunHostRequestModel
import com.ghostlock.app.core.runhost.RunHostSnapshotModel
import com.ghostlock.app.core.runhost.RunHostController
import com.ghostlock.app.data.run.AndroidRunWorkspace
import com.ghostlock.app.data.runhost.host.AndroidRunHostEnvironment
import com.ghostlock.app.data.runhost.host.AndroidRunHostPreparationAdapter
import com.ghostlock.app.data.runhost.host.RunHostRole
import com.ghostlock.app.domain.run.LogDraft
import com.ghostlock.logging.rpc.AndroidKrpcPeer
import com.ghostlock.logging.rpc.awaitFinalLogBarrier
import com.ghostlock.logging.rpc.RunHostLoggingSession
import com.ghostlock.logging.rpc.RunLoggingIdentity
import com.ghostlock.logging.rpc.RunLoggingKrpcServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import android.os.IBinder
import com.ghostlock.logging.rpc.AndroidKrpcTransport
import com.ghostlock.plugin.host.v2.LocalRunMaterializer
import com.ghostlock.plugin.host.v2.MaterializedRunWorkspace
import com.ghostlock.plugin.host.v2.PhysicalRunCarrierCodec
import com.ghostlock.plugin.host.v2.physicalPreparationFromCarrier
import com.ghostlock.plugin.host.v2.inputFacts
import com.ghostlock.plugin.host.v2.runSha256
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.util.concurrent.atomic.AtomicBoolean
import org.apache.logging.log4j.ThreadContext

/** Narrow callback contract for one host session. */
interface RunHostEvents {
    fun onTerminal(snapshot: RunHostSnapshotModel): Boolean
}

data class ExecutionPreparationInput(
    val fileId: String,
    val byteCount: Long,
    val sha256: String,
    val copyTo: (Path) -> Unit,
)

/** Immutable snapshot result with the stable OK/non-null invariant. */
data class RunHostSessionSnapshotReply(
    val code: RunHostCode,
    val snapshot: RunHostSnapshotModel?,
) {
    init {
        require((code == RunHostCode.OK) == (snapshot != null)) {
            "snapshot must exist exactly for an OK result"
        }
    }
}

/** Public host-process boundary; controller, materializer and role-specific details remain internal. */
interface RunHostSession {
    fun setCallback(identity: RunHostIdentity, events: RunHostEvents): RunHostCode

    /** Installs the per-run logging service on its exclusive platform transport. */
    fun openLogging(identity: RunHostIdentity, peer: AndroidKrpcPeer): RunHostCode = RunHostCode.NOT_READY

    fun prepare(
        model: RunHostRequestModel,
        duplicateDescriptors: () -> OwnedRunHostRequestDescriptors,
    ): RunHostCode

    fun prepareExecution(
        identity: RunHostIdentity,
        descriptor: ByteArray,
        inputs: List<ExecutionPreparationInput>,
    ): RunHostCode = RunHostCode.BAD_STATE

    fun executionPreparationCallClosed() = Unit

    fun start(identity: RunHostIdentity): RunHostCode

    fun snapshot(identity: RunHostIdentity): RunHostSessionSnapshotReply

    fun cancel(identity: RunHostIdentity): RunHostCode

    fun requestClose(identity: RunHostIdentity): RunHostCode

    fun frameworkDestroyAuthorized(): Boolean

    fun closeOwnedResources(onClosed: () -> Unit = {}) = onClosed()

    companion object {
        /** Creates the app-UID session and resolves Context/UID at each preparation. */
        fun forApp(contextProvider: () -> Context?): RunHostSession =
            createAppSession(contextProvider, {})

        internal fun createAppSession(
            contextProvider: () -> Context?,
            beforeExecutionIo: (List<ExecutionPreparationInput>) -> Unit,
            closeExecutionWorkspace: (MaterializedRunWorkspace) -> Unit = { it.close() },
        ): RunHostSession = AndroidRunHostSession(
            RunHostRole.APP,
            contextProvider,
            beforeExecutionIo,
            closeExecutionWorkspace,
        )

        /** Creates the Shizuku shell-UID session and resolves Context/UID at each preparation. */
        fun forShizukuShell(contextProvider: () -> Context?): RunHostSession =
            AndroidRunHostSession(RunHostRole.SHIZUKU_SHELL, contextProvider)
    }
}

internal object RunHostSessionTestAccess {
    fun createAppSession(
        contextProvider: () -> Context?,
        beforeExecutionIo: (List<ExecutionPreparationInput>) -> Unit,
    ): RunHostSession = RunHostSession.createAppSession(contextProvider, beforeExecutionIo)

    fun createAppSessionWithCloser(
        contextProvider: () -> Context?,
        beforeExecutionIo: (List<ExecutionPreparationInput>) -> Unit,
        beforeExecutionPublish: (MaterializedRunWorkspace) -> Unit,
        closeExecutionWorkspace: (MaterializedRunWorkspace) -> Unit,
        beforeForcedCleanupSchedule: () -> Unit,
        beforeDelayedForcedClose: () -> Unit,
    ): RunHostSession = AndroidRunHostSession(
        RunHostRole.APP,
        contextProvider,
        beforeExecutionIo,
        closeExecutionWorkspace,
        beforeExecutionPublish,
        beforeForcedCleanupSchedule,
        beforeDelayedForcedClose,
    )
}

/** One internal implementation owns controller and Android preparation adapter together. */
private class AndroidRunHostSession(
    role: RunHostRole,
    private val contextProvider: () -> Context?,
    private val beforeExecutionIo: (List<ExecutionPreparationInput>) -> Unit = {},
    private val closeExecutionWorkspace: (MaterializedRunWorkspace) -> Unit = { it.close() },
    private val beforeExecutionPublish: (MaterializedRunWorkspace) -> Unit = {},
    private val beforeForcedCleanupSchedule: () -> Unit = {},
    private val beforeDelayedForcedClose: () -> Unit = {},
) : RunHostSession {
    private val controller = RunHostController()
    private var loggingOwner: WorkerLoggingOwner? = null
    private var executionOwner: ExecutionWorkspaceOwner? = null
    private var executionIdentity: RunHostIdentity? = null
    private var executionCloseRequestedIdentity: RunHostIdentity? = null
    private var executionStopAccepting = false
    private var executionAttempt: ExecutionPreparationAttempt? = null
    private var executionCleanup: ExecutionWorkspaceCleanup? = null
    private var forcedExitRequested = false
    private var forcedExitAttemptsRemaining = 0
    private var forcedExitRunnerScheduled = false
    private var executionBorrowCount = 0
    private val executionCloseCallbacks = arrayListOf<() -> Unit>()
    private val executionCleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val preparation = AndroidRunHostPreparationAdapter(
        role = role,
        hostEnvironment = {
            contextProvider()?.let { context ->
                AndroidRunHostEnvironment(
                    applicationUid = context.applicationInfo.uid,
                    createWorkspace = { identity, backendKey ->
                        when (role) {
                            RunHostRole.APP -> AndroidRunWorkspace.createApp(context, identity, backendKey)
                            RunHostRole.SHIZUKU_SHELL -> AndroidRunWorkspace.createShizukuShell(
                                context.packageName,
                                identity,
                                backendKey,
                            )
                        }
                    },
                )
            }
        },
    )

    override fun setCallback(identity: RunHostIdentity, events: RunHostEvents): RunHostCode =
        controller.setCallback(identity, object : RunHostEventSink {
            override fun publishLog(
                identity: RunHostIdentity,
                draft: LogDraft,
            ): Boolean = synchronized(this@AndroidRunHostSession) {
                loggingOwner?.takeIf { it.identity == identity }?.log(draft) == true
            }

            override fun publishTerminal(snapshot: RunHostSnapshotModel): Boolean =
                events.onTerminal(snapshot)
        })

    @Synchronized
    override fun openLogging(identity: RunHostIdentity, peer: AndroidKrpcPeer): RunHostCode {
        if (loggingOwner != null) return RunHostCode.BAD_STATE
        loggingOwner = WorkerLoggingOwner(identity, peer)
        return RunHostCode.OK
    }

    override fun prepare(
        model: RunHostRequestModel,
        duplicateDescriptors: () -> OwnedRunHostRequestDescriptors,
    ): RunHostCode = controller.prepare(model) { normalized, identity ->
        preparation.materialize(normalized, identity, duplicateDescriptors)
    }

    override fun prepareExecution(
        identity: RunHostIdentity,
        descriptor: ByteArray,
        inputs: List<ExecutionPreparationInput>,
    ): RunHostCode {
        val attempt = synchronized(this) {
            executionBorrowCount += 1
            if (executionStopAccepting || executionAttempt != null || executionOwner != null || executionIdentity != null) {
                return RunHostCode.BAD_STATE
            }
            ExecutionPreparationAttempt(identity).also {
                executionAttempt = it
            }
        }
        try {
            beforeExecutionIo(inputs)
        } catch (failure: Throwable) {
            finishExecutionAttempt(attempt)
            throw failure
        }
        if (synchronized(this) { executionStopAccepting || attempt.stopRequested }) {
            finishExecutionAttempt(attempt)
            return RunHostCode.BAD_STATE
        }
        val context = contextProvider() ?: run {
            finishExecutionAttempt(attempt)
            return RunHostCode.NOT_READY
        }
        val temporary = try {
            Files.createTempDirectory(context.noBackupFilesDir.toPath(), "run-v2-inputs-")
        } catch (_: Throwable) {
            finishExecutionAttempt(attempt)
            return RunHostCode.IO_FAILURE
        }
        val sources = linkedMapOf<String, Path>()
        val sourcesClosed = AtomicBoolean(false)
        val sourceOwner = AutoCloseable {
            if (sourcesClosed.compareAndSet(false, true)) {
                temporary.toFile().deleteRecursively()
            }
        }
        return try {
            require(inputs.map { it.fileId }.toSet().size == inputs.size) { "duplicate input fileId" }
            val decoded = PhysicalRunCarrierCodec.decode(descriptor)
            val facts = decoded.inputFacts()
            require(inputs.map { it.fileId }.toSet() == facts.keys) { "physical input set differs from descriptor" }
            inputs.forEachIndexed { index, input ->
                require(input.byteCount >= 0 && input.sha256.matches(Regex("[0-9a-f]{64}")))
                val expected = facts.getValue(input.fileId)
                require((expected.first < 0 || expected.first == input.byteCount) && expected.second == input.sha256) {
                    "physical input envelope differs from descriptor"
                }
                val target = temporary.resolve(index.toString())
                input.copyTo(target)
                require(Files.size(target) == input.byteCount) { "input size differs from envelope" }
                require(runSha256(target) == input.sha256) { "input digest differs from envelope" }
                sources[input.fileId] = target
            }
            val physical = physicalPreparationFromCarrier(
                identity.runId,
                decoded,
                sources,
                sourceOwner,
            )
            val workspace = LocalRunMaterializer(context.noBackupFilesDir.toPath().resolve("plugin-run-v2"))
                .materialize(physical)
            beforeExecutionPublish(workspace)
            val stoppedCleanup = synchronized(this) {
                if (!executionStopAccepting && !attempt.stopRequested) {
                    executionOwner = ExecutionWorkspaceOwner(identity, workspace, closeExecutionWorkspace)
                    executionIdentity = identity
                    executionAttempt = null
                    null
                } else {
                    executionAttempt = null
                    ExecutionWorkspaceCleanup(
                        ExecutionWorkspaceOwner(identity, workspace, closeExecutionWorkspace),
                        state = if (forcedExitRequested) ExecutionCleanupState.FAILED else ExecutionCleanupState.CLOSING,
                    ).also { executionCleanup = it }
                }
            }
            if (stoppedCleanup == null) RunHostCode.OK else {
                if (synchronized(this) { forcedExitRequested }) {
                    scheduleForcedCleanupIfNeeded()
                    RunHostCode.BAD_STATE
                } else {
                    val failure = runCatching { stoppedCleanup.owner.close() }.exceptionOrNull()
                    settleExecutionCleanup(stoppedCleanup, failure)
                    if (failure == null) RunHostCode.BAD_STATE else RunHostCode.IO_FAILURE
                }
            }
        } catch (_: IllegalArgumentException) {
            sourceOwner.close()
            finishExecutionAttempt(attempt)
            RunHostCode.INVALID_REQUEST
        } catch (_: Throwable) {
            sourceOwner.close()
            finishExecutionAttempt(attempt)
            RunHostCode.IO_FAILURE
        }
    }

    override fun executionPreparationCallClosed() {
        completeExecutionCloseCallbacks(synchronized(this) {
            check(executionBorrowCount > 0) { "execution preparation call close is unbalanced" }
            executionBorrowCount -= 1
            takeExecutionCloseCallbacksIfQuiescent()
        })
    }

    override fun start(identity: RunHostIdentity): RunHostCode = controller.start(identity)

    override fun snapshot(identity: RunHostIdentity): RunHostSessionSnapshotReply =
        controller.snapshot(identity).let { RunHostSessionSnapshotReply(it.code, it.snapshot) }

    override fun cancel(identity: RunHostIdentity): RunHostCode = controller.cancel(identity)

    override fun requestClose(identity: RunHostIdentity): RunHostCode {
        var cleanupToRun: ExecutionWorkspaceCleanup? = null
        synchronized(this) {
            executionAttempt?.let { attempt ->
                if (attempt.identity != identity) return RunHostCode.RUN_MISMATCH
                executionStopAccepting = true
                attempt.stopRequested = true
                executionCloseRequestedIdentity = identity
                return RunHostCode.OK
            }
            executionOwner?.let { owner ->
                if (owner.identity != identity) return RunHostCode.RUN_MISMATCH
                executionStopAccepting = true
                executionCloseRequestedIdentity = identity
                executionOwner = null
                executionIdentity = null
                cleanupToRun = ExecutionWorkspaceCleanup(owner).also { executionCleanup = it }
            }
            if (cleanupToRun == null) {
                executionCleanup?.let { cleanup ->
                    if (cleanup.owner.identity != identity) return RunHostCode.RUN_MISMATCH
                    if (cleanup.state == ExecutionCleanupState.CLOSING) return RunHostCode.OK
                    if (forcedExitRequested) return RunHostCode.IO_FAILURE
                    cleanup.state = ExecutionCleanupState.CLOSING
                    cleanup.failure = null
                    cleanupToRun = cleanup
                }
            }
            if (cleanupToRun == null) {
                executionIdentity?.let { prepared ->
                    return if (prepared == identity) RunHostCode.BAD_STATE else RunHostCode.RUN_MISMATCH
                }
                executionCloseRequestedIdentity?.let { closed ->
                    if (closed != identity) return RunHostCode.RUN_MISMATCH
                    return if (executionIsCleanlyQuiescent()) RunHostCode.ALREADY_APPLIED else RunHostCode.IO_FAILURE
                }
            }
        }
        cleanupToRun?.let { cleanup ->
            val failure = runCatching { cleanup.owner.close() }.exceptionOrNull()
            settleExecutionCleanup(cleanup, failure)
            return if (failure == null) RunHostCode.OK else RunHostCode.IO_FAILURE
        }
        val code = controller.requestClose(identity)
        if (code == RunHostCode.OK || code == RunHostCode.ALREADY_APPLIED) {
            synchronized(this) {
                loggingOwner?.takeIf { it.identity == identity }?.close()
                loggingOwner = null
            }
        }
        return code
    }

    private class ExecutionWorkspaceOwner(
        val identity: RunHostIdentity,
        private val workspace: MaterializedRunWorkspace,
        private val closeWorkspace: (MaterializedRunWorkspace) -> Unit,
    ) : AutoCloseable {
        override fun close() = closeWorkspace(workspace)
    }

    private enum class ExecutionCleanupState { CLOSING, FAILED }

    private class ExecutionWorkspaceCleanup(
        val owner: ExecutionWorkspaceOwner,
        var state: ExecutionCleanupState = ExecutionCleanupState.CLOSING,
        var failure: Throwable? = null,
    )

    override fun frameworkDestroyAuthorized(): Boolean {
        val executionDecision = synchronized(this) {
            val engaged = executionIdentity != null || executionCloseRequestedIdentity != null ||
                executionAttempt != null || executionOwner != null || executionCleanup != null || executionBorrowCount != 0
            if (engaged) executionCloseRequestedIdentity != null && executionIsCleanlyQuiescent() else null
        }
        return executionDecision ?: controller.frameworkDestroyAuthorized()
    }

    override fun closeOwnedResources(onClosed: () -> Unit) {
        val owner: ExecutionWorkspaceOwner?
        val cleanup: ExecutionWorkspaceCleanup?
        val callbacks: List<() -> Unit>
        synchronized(this) {
            executionStopAccepting = true
            if (!forcedExitRequested) {
                forcedExitRequested = true
                forcedExitAttemptsRemaining = if (executionCleanup != null) 1 else FORCED_EXIT_CLEANUP_ATTEMPTS
            }
            executionAttempt?.let { attempt ->
                attempt.stopRequested = true
                executionCloseRequestedIdentity = attempt.identity
            }
            executionCloseCallbacks += onClosed
            owner = executionOwner
            cleanup = if (owner != null) {
                executionCloseRequestedIdentity = owner.identity
                executionOwner = null
                executionIdentity = null
                ExecutionWorkspaceCleanup(owner, ExecutionCleanupState.FAILED).also { executionCleanup = it }
            } else null
            callbacks = if (cleanup == null) takeExecutionCloseCallbacksIfQuiescent() else emptyList()
        }
        completeExecutionCloseCallbacks(callbacks)
        beforeForcedCleanupSchedule()
        scheduleForcedCleanupIfNeeded()
    }

    private fun scheduleForcedCleanupIfNeeded() {
        val claim = synchronized(this) {
            val cleanup = executionCleanup
            if (!forcedExitRequested || forcedExitRunnerScheduled || forcedExitAttemptsRemaining <= 0 ||
                cleanup == null || cleanup.state != ExecutionCleanupState.FAILED
            ) return@synchronized null
            forcedExitRunnerScheduled = true
            forcedExitAttemptsRemaining -= 1
            cleanup.state = ExecutionCleanupState.CLOSING
            cleanup.failure = null
            ForcedCleanupClaim(cleanup, forcedExitAttemptsRemaining < FORCED_EXIT_CLEANUP_ATTEMPTS - 1)
        }
        if (claim == null) return
        executionCleanupScope.launch {
            if (claim.delayBeforeClose) {
                delay(FORCED_EXIT_CLEANUP_RETRY_DELAY_MILLIS)
                beforeDelayedForcedClose()
            }
            val failure = runCatching { claim.cleanup.owner.close() }.exceptionOrNull()
            settleExecutionCleanup(claim.cleanup, failure, forcedRunner = true)
        }
    }

    private fun settleExecutionCleanup(
        cleanup: ExecutionWorkspaceCleanup,
        failure: Throwable?,
        forcedRunner: Boolean = false,
    ) {
        completeExecutionCloseCallbacks(synchronized(this) {
            if (executionCleanup !== cleanup) return@synchronized emptyList()
            if (forcedRunner) forcedExitRunnerScheduled = false
            if (failure == null) {
                executionCleanup = null
            } else {
                cleanup.failure = failure
                cleanup.state = ExecutionCleanupState.FAILED
            }
            takeExecutionCloseCallbacksIfQuiescent()
        })
        if (failure != null) scheduleForcedCleanupIfNeeded()
    }

    private fun finishExecutionAttempt(attempt: ExecutionPreparationAttempt) {
        completeExecutionCloseCallbacks(synchronized(this) {
            if (executionAttempt === attempt) executionAttempt = null
            takeExecutionCloseCallbacksIfQuiescent()
        })
    }

    private fun takeExecutionCloseCallbacksIfQuiescent(): List<() -> Unit> {
        if (!executionStopAccepting || !executionIsCleanlyQuiescent()) {
            return emptyList()
        }
        return executionCloseCallbacks.toList().also { executionCloseCallbacks.clear() }
    }

    private fun executionIsCleanlyQuiescent(): Boolean =
        executionAttempt == null && executionOwner == null && executionCleanup == null && executionBorrowCount == 0

    private fun completeExecutionCloseCallbacks(callbacks: List<() -> Unit>) =
        callbacks.forEach { callback -> runCatching(callback) }

    private class ExecutionPreparationAttempt(val identity: RunHostIdentity) {
        var stopRequested = false
    }

    private data class ForcedCleanupClaim(
        val cleanup: ExecutionWorkspaceCleanup,
        val delayBeforeClose: Boolean,
    )

    private companion object {
        const val FORCED_EXIT_CLEANUP_ATTEMPTS = 2
        const val FORCED_EXIT_CLEANUP_RETRY_DELAY_MILLIS = 50L
    }

    private class WorkerLoggingOwner(
        val identity: RunHostIdentity,
        peer: AndroidKrpcPeer,
    ) : AutoCloseable {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val transport = AndroidKrpcTransport(
            peer = peer,
            parentContext = scope.coroutineContext,
            maximumParcelBytes = IBinder.getSuggestedMaxIpcSizeBytes(),
        )
        private val logs = RunHostLoggingSession(RunLoggingIdentity(identity.runId, identity.generation))
        private val server = RunLoggingKrpcServer(transport, logs.service)

        fun log(draft: LogDraft): Boolean = runCatching {
            val level = when (draft.level) {
                com.ghostlock.app.domain.run.LogLevel.Verbose -> org.apache.logging.log4j.Level.TRACE
                com.ghostlock.app.domain.run.LogLevel.Debug -> org.apache.logging.log4j.Level.DEBUG
                com.ghostlock.app.domain.run.LogLevel.Info -> org.apache.logging.log4j.Level.INFO
                com.ghostlock.app.domain.run.LogLevel.Warn -> org.apache.logging.log4j.Level.WARN
                com.ghostlock.app.domain.run.LogLevel.Error -> org.apache.logging.log4j.Level.ERROR
            }
            val previous = ThreadContext.getImmutableContext()
            try {
                ThreadContext.put("ghostlock.run.origin", draft.origin.wireValue.toString())
                if (draft.sourceElapsedMs == null) ThreadContext.remove("ghostlock.run.source-elapsed-ms")
                else ThreadContext.put("ghostlock.run.source-elapsed-ms", draft.sourceElapsedMs.toString())
                logs.logger("ghostlock.runhost.${draft.origin.name.lowercase()}").log(level, draft.message)
            } finally {
                ThreadContext.clearMap()
                ThreadContext.putAll(previous)
            }
            true
        }.getOrDefault(false)

        override fun close() {
            val failureNoticeDelivered = runBlocking {
                awaitFinalLogBarrier(
                    timeoutMillis = 5_000L,
                    awaitBarrier = logs::awaitFlushed,
                    markIncomplete = logs::recordLocalLoss,
                )
            }
            if (!failureNoticeDelivered) {
                transport.abort(IllegalStateException("Worker final log barrier was not acknowledged"))
            }
            logs.close()
            transport.close()
            server.close()
            val carrierDrained = runCatching {
                runBlocking {
                    withTimeoutOrNull(5_000L) {
                        server.awaitCompletion()
                        transport.awaitCarrierClosed()
                    } != null
                }
            }.getOrDefault(false)
            if (!carrierDrained) {
                transport.abort(IllegalStateException("RunHost kRPC carrier close did not drain"))
            }
            scope.cancel()
        }
    }
}
