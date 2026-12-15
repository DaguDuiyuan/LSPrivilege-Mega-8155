package org.lsposed.lsprivilege.data.runhost

import android.content.Context
import org.lsposed.lsprivilege.core.runhost.RunHostCode
import org.lsposed.lsprivilege.core.runhost.RunHostEventSink
import org.lsposed.lsprivilege.core.runhost.RunHostIdentity
import org.lsposed.lsprivilege.core.runhost.RunHostRequestModel
import org.lsposed.lsprivilege.core.runhost.RunHostSnapshotModel
import org.lsposed.lsprivilege.core.runhost.RunHostController
import org.lsposed.lsprivilege.data.run.AndroidRunWorkspace
import org.lsposed.lsprivilege.data.runhost.host.AndroidRunHostEnvironment
import org.lsposed.lsprivilege.data.runhost.host.AndroidRunHostPreparationAdapter
import org.lsposed.lsprivilege.data.runhost.host.RunHostRole
import org.lsposed.lsprivilege.domain.run.LogDraft
import org.lsposed.lsprivilege.logging.rpc.AndroidKrpcPeer
import org.lsposed.lsprivilege.logging.rpc.awaitFinalLogBarrier
import org.lsposed.lsprivilege.logging.rpc.RunHostLoggingSession
import org.lsposed.lsprivilege.logging.rpc.RunLoggingIdentity
import org.lsposed.lsprivilege.plugin.host.v2.rpc.RunHostKrpcServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import android.os.IBinder
import org.lsposed.lsprivilege.logging.rpc.AndroidKrpcTransport
import org.lsposed.lsprivilege.plugin.host.v2.LocalRunMaterializer
import org.lsposed.lsprivilege.plugin.host.v2.MaterializedRunWorkspace
import org.lsposed.lsprivilege.plugin.host.v2.AndroidModuleClassLoaderFactory
import org.lsposed.lsprivilege.plugin.host.v2.PluginRuntimeEnvironment
import org.lsposed.lsprivilege.plugin.host.v2.rpc.RunExecutionRpc
import org.lsposed.lsprivilege.plugin.host.v2.rpc.RunExecutionSessionService
import org.lsposed.lsprivilege.plugin.host.v2.rpc.RunExecuteRequest
import org.lsposed.lsprivilege.plugin.host.v2.rpc.RunHostCommand
import org.lsposed.lsprivilege.plugin.host.v2.rpc.WorkerEvent
import org.lsposed.lsprivilege.plugin.api.v2.PluginMessages
import org.lsposed.lsprivilege.plugin.api.v2.PluginValue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.lsposed.lsprivilege.plugin.host.v2.PhysicalRunCarrierCodec
import org.lsposed.lsprivilege.plugin.host.v2.physicalPreparationFromCarrier
import org.lsposed.lsprivilege.plugin.host.v2.inputFacts
import org.lsposed.lsprivilege.plugin.host.v2.runSha256
import org.lsposed.lsprivilege.plugin.host.v2.requireCanonicalFrozenLocale
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.CompletableFuture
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

internal fun frozenAndroidPluginMessages(locale: String): PluginMessages = object : PluginMessages {
    override val locale = MutableStateFlow(requireCanonicalFrozenLocale(locale))
    override fun message(key: String, arguments: Map<String, PluginValue>): String =
        error("Android execution message resolution is unsupported in H6 3B-2")
}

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
        fun forApp(
            contextProvider: () -> Context?,
            onPeerAbnormalDeath: () -> Unit = {},
        ): RunHostSession = createAppSession(contextProvider, {}, onPeerAbnormalDeath = onPeerAbnormalDeath)

        internal fun createAppSession(
            contextProvider: () -> Context?,
            beforeExecutionIo: (List<ExecutionPreparationInput>) -> Unit,
            closeExecutionWorkspace: (MaterializedRunWorkspace) -> Unit = { it.close() },
            onPeerAbnormalDeath: () -> Unit = {},
        ): RunHostSession = AndroidRunHostSession(
            RunHostRole.APP,
            contextProvider,
            beforeExecutionIo,
            closeExecutionWorkspace,
            onPeerAbnormalDeath = onPeerAbnormalDeath,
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

    fun createAppSessionWithBindingGate(
        contextProvider: () -> Context?,
        beforeExecutionBindConstruct: () -> Unit,
        closeExecutionWorkspace: (MaterializedRunWorkspace) -> Unit,
    ): RunHostSession = AndroidRunHostSession(
        role = RunHostRole.APP,
        contextProvider = contextProvider,
        closeExecutionWorkspace = closeExecutionWorkspace,
        beforeExecutionBindConstruct = beforeExecutionBindConstruct,
    )

    fun createAppSessionWithConcurrentBindingGates(
        contextProvider: () -> Context?,
        afterExecutionOwnerPublish: () -> Unit,
        beforeExecutionBindConstruct: () -> Unit,
    ): RunHostSession = AndroidRunHostSession(
        role = RunHostRole.APP,
        contextProvider = contextProvider,
        afterExecutionOwnerPublish = afterExecutionOwnerPublish,
        beforeExecutionBindConstruct = beforeExecutionBindConstruct,
    )

    fun createAppSessionWithIdentityReservationGates(
        contextProvider: () -> Context?,
        beforeExecutionIo: (List<ExecutionPreparationInput>) -> Unit,
        beforeLoggingOwnerConstruct: () -> Unit,
    ): RunHostSession = AndroidRunHostSession(
        role = RunHostRole.APP,
        contextProvider = contextProvider,
        beforeExecutionIo = beforeExecutionIo,
        beforeLoggingOwnerConstruct = beforeLoggingOwnerConstruct,
    )
}

internal class StableAndroidRunExecutionEndpoint : RunExecutionRpc, AutoCloseable {
    private data class Target(
        val rpc: RunExecutionRpc,
        val requestStop: () -> Unit,
        val close: () -> Unit,
    )

    private var target: Target? = null
    private var closed = false
    private var stopRequested = false
    private var closeCompletion: CompletableFuture<Throwable?>? = null

    fun attach(
        rpc: RunExecutionRpc,
        requestStop: () -> Unit,
        close: () -> Unit,
    ) {
        val attached = Target(rpc, requestStop, close)
        val deliverStop = synchronized(this) {
            check(!closed && closeCompletion == null && target == null) {
                "Android execution endpoint is already attached or closed"
            }
            target = attached
            stopRequested
        }
        if (deliverStop) attached.requestStop()
    }

    fun attach(opened: RunExecutionSessionService) = attach(opened.rpc, opened::requestStop, opened::close)

    override fun execute(request: RunExecuteRequest, hostCommands: Flow<RunHostCommand>): Flow<WorkerEvent> {
        val attached = synchronized(this) { checkNotNull(target) { "Android execution endpoint is unprepared" } }
        return attached.rpc.execute(request, hostCommands)
    }

    fun requestStop() {
        val attached = synchronized(this) {
            if (closed || stopRequested) return
            stopRequested = true
            target
        }
        attached?.requestStop?.invoke()
    }

    override fun close() {
        val (attached, completion, ownsClose) = synchronized(this) {
            if (closed) return
            closeCompletion?.let { return@synchronized Triple(target, it, false) }
            val created = CompletableFuture<Throwable?>()
            closeCompletion = created
            Triple(target, created, true)
        }
        if (!ownsClose) {
            completion.join()?.let { throw it }
            return
        }
        val failure = runCatching { attached?.close?.invoke() }.exceptionOrNull()
        synchronized(this) {
            if (failure == null && target === attached) closed = true
            closeCompletion = null
        }
        completion.complete(failure)
        if (failure != null) throw failure
    }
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
    private val onPeerAbnormalDeath: () -> Unit = {},
    private val beforeExecutionBindConstruct: () -> Unit = {},
    private val afterExecutionOwnerPublish: () -> Unit = {},
    private val beforeLoggingOwnerConstruct: () -> Unit = {},
) : RunHostSession {
    private val controller = RunHostController()
    private var loggingOwner: WorkerCompositeOwner? = null
    private var loggingOpeningIdentity: RunHostIdentity? = null
    private var loggingCloseCompletion: CompletableFuture<Throwable?>? = null
    private var identityReservation: RunHostIdentity? = null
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

    override fun openLogging(identity: RunHostIdentity, peer: AndroidKrpcPeer): RunHostCode {
        synchronized(this) {
            identityReservation?.let { reserved -> if (reserved != identity) return RunHostCode.RUN_MISMATCH }
            executionAttempt?.let { attempt -> if (attempt.identity != identity) return RunHostCode.RUN_MISMATCH }
            executionOwner?.let { owner -> if (owner.identity != identity) return RunHostCode.RUN_MISMATCH }
            if (loggingOwner != null || loggingOpeningIdentity != null || executionStopAccepting) {
                return RunHostCode.BAD_STATE
            }
            identityReservation = identity
            loggingOpeningIdentity = identity
        }
        val opened = try {
            beforeLoggingOwnerConstruct()
            WorkerCompositeOwner(identity, peer, onPeerAbnormalDeath)
        } catch (_: Throwable) {
            val callbacks = synchronized(this) {
                loggingOpeningIdentity = null
                clearIdentityReservationIfQuiescent()
                takeExecutionCloseCallbacksIfQuiescent()
            }
            completeExecutionCloseCallbacks(callbacks)
            return RunHostCode.IO_FAILURE
        }
        var callbacks: List<() -> Unit> = emptyList()
        val publish = synchronized(this) {
            loggingOpeningIdentity = null
            if (executionStopAccepting || loggingOwner != null) {
                false
            } else true.also { loggingOwner = opened }
        }
        if (!publish) {
            runCatching { opened.close() }
            callbacks = synchronized(this) {
                clearIdentityReservationIfQuiescent()
                takeExecutionCloseCallbacksIfQuiescent()
            }
            completeExecutionCloseCallbacks(callbacks)
            return RunHostCode.BAD_STATE
        }
        return if (bindExecutionIfReady()) RunHostCode.OK else RunHostCode.IO_FAILURE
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
            identityReservation?.let { reserved ->
                if (reserved != identity) return RunHostCode.RUN_MISMATCH
            }
            loggingOpeningIdentity?.let { opening ->
                if (opening != identity) return RunHostCode.RUN_MISMATCH
            }
            loggingOwner?.let { owner ->
                if (owner.identity != identity) return RunHostCode.RUN_MISMATCH
            }
            if (executionStopAccepting || executionAttempt != null || executionOwner != null || executionIdentity != null) {
                return RunHostCode.BAD_STATE
            }
            identityReservation = identity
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
            if (stoppedCleanup == null) {
                afterExecutionOwnerPublish()
                if (bindExecutionIfReady()) RunHostCode.OK else RunHostCode.IO_FAILURE
            } else {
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
            clearIdentityReservationIfQuiescent()
            takeExecutionCloseCallbacksIfQuiescent()
        })
    }

    override fun start(identity: RunHostIdentity): RunHostCode = controller.start(identity)

    override fun snapshot(identity: RunHostIdentity): RunHostSessionSnapshotReply =
        controller.snapshot(identity).let { RunHostSessionSnapshotReply(it.code, it.snapshot) }

    override fun cancel(identity: RunHostIdentity): RunHostCode = controller.cancel(identity)

    private fun bindExecutionIfReady(): Boolean {
        var existingBinding: CompletableFuture<Boolean>? = null
        val claim = synchronized(this) {
            val owner = executionOwner ?: return true
            val connector = loggingOwner ?: return true
            if (owner.identity != connector.identity || owner.bindFailed) return false
            if (owner.binding) {
                existingBinding = checkNotNull(owner.bindingCompletion)
                return@synchronized null
            }
            owner.binding = true
            val completion = CompletableFuture<Boolean>()
            owner.bindingCompletion = completion
            ExecutionBindingClaim(owner, connector, completion)
        }
        if (claim == null) return checkNotNull(existingBinding).join()
        val opened = try {
            beforeExecutionBindConstruct()
            require(claim.owner.workspace.modules.all { it.model.i18n.isEmpty() }) {
                "Android execution i18n is not implemented"
            }
            val messages = frozenAndroidPluginMessages(claim.owner.workspace.locale)
            RunExecutionSessionService(
                claim.owner.workspace,
                AndroidModuleClassLoaderFactory(claim.owner.workspace.root.resolve(".dex-cache")),
                PluginRuntimeEnvironment(messages, claim.connector::logger),
            )
        } catch (_: Throwable) {
            var stoppedCleanup: ExecutionWorkspaceCleanup? = null
            synchronized(this) {
                if (executionOwner === claim.owner && executionStopAccepting) {
                    executionOwner = null
                    executionIdentity = null
                    executionCloseRequestedIdentity = claim.owner.identity
                    claim.owner.binding = false
                    claim.owner.bindingCompletion = null
                    stoppedCleanup = ExecutionWorkspaceCleanup(
                        claim.owner,
                        if (forcedExitRequested) ExecutionCleanupState.FAILED else ExecutionCleanupState.CLOSING,
                    ).also { executionCleanup = it }
                } else if (executionOwner === claim.owner) {
                    claim.owner.binding = false
                    claim.owner.bindFailed = true
                    claim.owner.bindingCompletion = null
                }
            }
            claim.completion.complete(false)
            stoppedCleanup?.let { cleanup ->
                if (synchronized(this) { forcedExitRequested }) {
                    scheduleForcedCleanupIfNeeded()
                } else {
                    val failure = runCatching { cleanup.owner.close() }.exceptionOrNull()
                    settleExecutionCleanup(cleanup, failure)
                    if (failure == null) closeCompositeOwner()
                }
            }
            return false
        }
        var cleanup: ExecutionWorkspaceCleanup? = null
        val published = synchronized(this) {
            if (executionOwner === claim.owner && loggingOwner === claim.connector && !executionStopAccepting) {
                claim.owner.attach(opened)
                claim.connector.attachExecution(opened)
                true
            } else {
                claim.owner.attach(opened)
                if (executionOwner === claim.owner) {
                    executionOwner = null
                    executionIdentity = null
                    cleanup = ExecutionWorkspaceCleanup(
                        claim.owner,
                        if (forcedExitRequested) ExecutionCleanupState.FAILED else ExecutionCleanupState.CLOSING,
                    ).also { executionCleanup = it }
                }
                false
            }
        }
        claim.completion.complete(published)
        if (published) return true
        cleanup?.let { stopped ->
            if (synchronized(this) { forcedExitRequested }) scheduleForcedCleanupIfNeeded()
            else {
                val failure = runCatching { stopped.owner.close() }.exceptionOrNull()
                settleExecutionCleanup(stopped, failure)
                if (failure == null) closeCompositeOwner()
            }
        } ?: runCatching { opened.close() }
        return false
    }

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
                if (owner.binding) return RunHostCode.OK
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
            if (failure == null) closeCompositeOwner()
            return if (failure == null) RunHostCode.OK else RunHostCode.IO_FAILURE
        }
        val code = controller.requestClose(identity)
        if (code == RunHostCode.OK || code == RunHostCode.ALREADY_APPLIED) {
            val owner = synchronized(this) {
                loggingOwner?.takeIf { it.identity == identity }?.also { loggingOwner = null }
            }
            owner?.close()
        }
        return code
    }

    private class ExecutionWorkspaceOwner(
        val identity: RunHostIdentity,
        val workspace: MaterializedRunWorkspace,
        private val closeWorkspace: (MaterializedRunWorkspace) -> Unit,
    ) : AutoCloseable {
        var binding = false
        var bindFailed = false
        var bindingCompletion: CompletableFuture<Boolean>? = null
        private var service: RunExecutionSessionService? = null

        fun attach(opened: RunExecutionSessionService) {
            check(service == null && !bindFailed)
            service = opened
            binding = false
            bindingCompletion = null
        }

        override fun close() {
            val bound = service
            if (bound != null) bound.close() else closeWorkspace(workspace)
        }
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
            if (engaged) executionCloseRequestedIdentity != null && executionIsCleanlyQuiescent() &&
                loggingOwner == null && loggingOpeningIdentity == null && loggingCloseCompletion == null else null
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
            owner = executionOwner?.takeUnless { it.binding }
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
            clearIdentityReservationIfQuiescent()
            takeExecutionCloseCallbacksIfQuiescent()
        })
        if (failure != null) scheduleForcedCleanupIfNeeded()
    }

    private fun finishExecutionAttempt(attempt: ExecutionPreparationAttempt) {
        completeExecutionCloseCallbacks(synchronized(this) {
            if (executionAttempt === attempt) executionAttempt = null
            clearIdentityReservationIfQuiescent()
            takeExecutionCloseCallbacksIfQuiescent()
        })
    }

    private fun takeExecutionCloseCallbacksIfQuiescent(): List<() -> Unit> {
        if (!executionStopAccepting || loggingOpeningIdentity != null || !executionIsCleanlyQuiescent()) {
            return emptyList()
        }
        return executionCloseCallbacks.toList().also { executionCloseCallbacks.clear() }
    }

    private fun executionIsCleanlyQuiescent(): Boolean =
        executionAttempt == null && executionOwner == null && executionCleanup == null && executionBorrowCount == 0

    private fun clearIdentityReservationIfQuiescent() {
        if (loggingOpeningIdentity == null && loggingOwner == null && loggingCloseCompletion == null &&
            executionIsCleanlyQuiescent()
        ) {
            identityReservation = null
        }
    }

    private fun completeExecutionCloseCallbacks(callbacks: List<() -> Unit>) =
        if (callbacks.isNotEmpty()) {
            executionCleanupScope.launch {
                if (runCatching { closeCompositeOwner() }.isSuccess) {
                    callbacks.forEach { callback -> runCatching(callback) }
                }
            }
        } else Unit

    private fun closeCompositeOwner() {
        val (owner, completion, ownsAttempt) = synchronized(this) {
            val current = loggingOwner ?: return
            loggingCloseCompletion?.let { return@synchronized Triple(current, it, false) }
            val created = CompletableFuture<Throwable?>()
            loggingCloseCompletion = created
            Triple(current, created, true)
        }
        if (!ownsAttempt) {
            completion.join()?.let { throw it }
            return
        }
        val failure = runCatching { owner.close() }.exceptionOrNull()
        synchronized(this) {
            if (failure == null && loggingOwner === owner) loggingOwner = null
            loggingCloseCompletion = null
            clearIdentityReservationIfQuiescent()
        }
        completion.complete(failure)
        if (failure != null) throw failure
    }

    private class ExecutionPreparationAttempt(val identity: RunHostIdentity) {
        var stopRequested = false
    }

    private data class ForcedCleanupClaim(
        val cleanup: ExecutionWorkspaceCleanup,
        val delayBeforeClose: Boolean,
    )

    private data class ExecutionBindingClaim(
        val owner: ExecutionWorkspaceOwner,
        val connector: WorkerCompositeOwner,
        val completion: CompletableFuture<Boolean>,
    )

    private companion object {
        const val FORCED_EXIT_CLEANUP_ATTEMPTS = 2
        const val FORCED_EXIT_CLEANUP_RETRY_DELAY_MILLIS = 50L
    }

    private class WorkerCompositeOwner(
        val identity: RunHostIdentity,
        peer: AndroidKrpcPeer,
        onPeerAbnormalDeath: () -> Unit,
    ) : AutoCloseable {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val transport = AndroidKrpcTransport(
            peer = peer,
            parentContext = scope.coroutineContext,
            maximumParcelBytes = IBinder.getSuggestedMaxIpcSizeBytes(),
            onAbnormalClose = { onPeerAbnormalDeath() },
        )
        private val logs = RunHostLoggingSession(RunLoggingIdentity(identity.runId, identity.generation))
        private val execution = StableAndroidRunExecutionEndpoint()
        private val server = RunHostKrpcServer(transport, logs.service, execution)

        fun attachExecution(service: RunExecutionSessionService) = execution.attach(service)

        fun logger(name: String) = logs.logger(name)

        fun log(draft: LogDraft): Boolean = runCatching {
            val level = when (draft.level) {
                org.lsposed.lsprivilege.domain.run.LogLevel.Verbose -> org.apache.logging.log4j.Level.TRACE
                org.lsposed.lsprivilege.domain.run.LogLevel.Debug -> org.apache.logging.log4j.Level.DEBUG
                org.lsposed.lsprivilege.domain.run.LogLevel.Info -> org.apache.logging.log4j.Level.INFO
                org.lsposed.lsprivilege.domain.run.LogLevel.Warn -> org.apache.logging.log4j.Level.WARN
                org.lsposed.lsprivilege.domain.run.LogLevel.Error -> org.apache.logging.log4j.Level.ERROR
            }
            val previous = ThreadContext.getImmutableContext()
            try {
                ThreadContext.put("lsprivilege.run.origin", draft.origin.wireValue.toString())
                if (draft.sourceElapsedMs == null) ThreadContext.remove("lsprivilege.run.source-elapsed-ms")
                else ThreadContext.put("lsprivilege.run.source-elapsed-ms", draft.sourceElapsedMs.toString())
                logs.logger("lsprivilege.runhost.${draft.origin.name.lowercase()}").log(level, draft.message)
            } finally {
                ThreadContext.clearMap()
                ThreadContext.putAll(previous)
            }
            true
        }.getOrDefault(false)

        override fun close() {
            execution.close()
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
