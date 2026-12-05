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
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import android.os.IBinder
import com.ghostlock.logging.rpc.AndroidKrpcTransport
import org.apache.logging.log4j.ThreadContext

/** Narrow callback contract for one host session. */
interface RunHostEvents {
    fun onTerminal(snapshot: RunHostSnapshotModel): Boolean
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

    fun start(identity: RunHostIdentity): RunHostCode

    fun snapshot(identity: RunHostIdentity): RunHostSessionSnapshotReply

    fun cancel(identity: RunHostIdentity): RunHostCode

    fun requestClose(identity: RunHostIdentity): RunHostCode

    fun frameworkDestroyAuthorized(): Boolean

    companion object {
        /** Creates the app-UID session and resolves Context/UID at each preparation. */
        fun forApp(contextProvider: () -> Context?): RunHostSession =
            AndroidRunHostSession(RunHostRole.APP, contextProvider)

        /** Creates the Shizuku shell-UID session and resolves Context/UID at each preparation. */
        fun forShizukuShell(contextProvider: () -> Context?): RunHostSession =
            AndroidRunHostSession(RunHostRole.SHIZUKU_SHELL, contextProvider)
    }
}

/** One internal implementation owns controller and Android preparation adapter together. */
private class AndroidRunHostSession(
    role: RunHostRole,
    contextProvider: () -> Context?,
) : RunHostSession {
    private val controller = RunHostController()
    private var loggingOwner: WorkerLoggingOwner? = null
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

    override fun start(identity: RunHostIdentity): RunHostCode = controller.start(identity)

    override fun snapshot(identity: RunHostIdentity): RunHostSessionSnapshotReply =
        controller.snapshot(identity).let { RunHostSessionSnapshotReply(it.code, it.snapshot) }

    override fun cancel(identity: RunHostIdentity): RunHostCode = controller.cancel(identity)

    override fun requestClose(identity: RunHostIdentity): RunHostCode {
        val code = controller.requestClose(identity)
        if (code == RunHostCode.OK || code == RunHostCode.ALREADY_APPLIED) {
            synchronized(this) {
                loggingOwner?.takeIf { it.identity == identity }?.close()
                loggingOwner = null
            }
        }
        return code
    }

    override fun frameworkDestroyAuthorized(): Boolean = controller.frameworkDestroyAuthorized()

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
