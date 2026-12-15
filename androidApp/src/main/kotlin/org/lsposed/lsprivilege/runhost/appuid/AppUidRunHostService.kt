package org.lsposed.lsprivilege.runhost.appuid

import android.app.Service
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process
import org.lsposed.lsprivilege.core.runhost.RunHostCode
import org.lsposed.lsprivilege.data.runhost.RunHostSession
import org.lsposed.lsprivilege.data.runhost.wire.RunHostBinderEndpoint
import org.lsposed.lsprivilege.data.runhost.wire.closeDecodedDescriptors
import org.lsposed.lsprivilege.data.runhost.wire.closeDecodedExecutionInputs
import org.lsposed.lsprivilege.run.IRunHost
import org.lsposed.lsprivilege.run.IRunHostCallback
import org.lsposed.lsprivilege.run.IRunHostKrpcEndpoint
import org.lsposed.lsprivilege.run.RunHostRequest
import org.lsposed.lsprivilege.run.RunHostSnapshotReply
import org.lsposed.lsprivilege.run.RunExecutionPreparation
import java.util.concurrent.atomic.AtomicBoolean

/** App-UID execution-domain framework entry for the shared one-shot RunHost implementation. */
class AppUidRunHostService : Service() {
    private val exitCommitted = AtomicBoolean(false)
    private val callbackLock = Any()
    private var callbackBinder: IBinder? = null
    private var callbackDeathRecipient: IBinder.DeathRecipient? = null
    private var exitAction: () -> Unit = {
        Handler(Looper.getMainLooper()).post {
            stopSelf()
            Process.killProcess(Process.myPid())
        }
    }
    private val session = RunHostSession.forApp({ this }) { commitExit() }
    private val endpoint = RunHostBinderEndpoint(session)

    internal fun replaceExitActionForTest(action: () -> Unit) {
        check(!exitCommitted.get())
        exitAction = action
    }

    /** Typed binder exported only through the non-exported service binding. */
    private val binder = object : IRunHost.Stub() {
        override fun openKrpcEndpoint(
            runId: String,
            generation: Long,
            appEndpoint: IRunHostKrpcEndpoint,
        ): IRunHostKrpcEndpoint? =
            if (exitCommitted.get()) null else endpoint.openKrpcEndpoint(runId, generation, appEndpoint)

        override fun setCallback(
            runId: String,
            generation: Long,
            callback: IRunHostCallback,
        ): Int {
            if (exitCommitted.get()) return RunHostCode.HOST_DIED.wireValue
            val code = endpoint.setCallback(runId, generation, callback)
            if (code == RunHostCode.OK.wireValue) registerCallbackDeath(callback.asBinder())
            return code
        }

        override fun prepare(request: RunHostRequest): Int =
            committedInputBusiness(
                committed = exitCommitted.get(),
                closeDecoded = request::closeDecodedDescriptors,
            ) { endpoint.prepare(request) }

        override fun prepareExecution(preparation: RunExecutionPreparation): Int =
            committedInputBusiness(
                committed = exitCommitted.get(),
                closeDecoded = preparation::closeDecodedExecutionInputs,
            ) { endpoint.prepareExecution(preparation) }

        override fun start(runId: String, generation: Long): Int =
            businessCode { endpoint.start(runId, generation) }

        override fun getSnapshot(runId: String, generation: Long): RunHostSnapshotReply =
            if (exitCommitted.get()) hostDiedReply() else endpoint.getSnapshot(runId, generation)

        override fun cancel(runId: String, generation: Long): Int =
            businessCode { endpoint.cancel(runId, generation) }

        override fun requestClose(runId: String, generation: Long): Int =
            businessCode { endpoint.requestClose(runId, generation) }

        override fun destroy() {
            if (session.frameworkDestroyAuthorized()) commitExit()
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onUnbind(intent: Intent?): Boolean {
        commitExit()
        return false
    }

    override fun onDestroy() {
        commitExit()
        super.onDestroy()
    }

    private fun businessCode(call: () -> Int): Int =
        if (exitCommitted.get()) RunHostCode.HOST_DIED.wireValue else call()

    private fun hostDiedReply(): RunHostSnapshotReply = RunHostSnapshotReply().also { reply ->
        reply.code = RunHostCode.HOST_DIED.wireValue
        reply.snapshot = null
    }

    private fun registerCallbackDeath(binder: IBinder) {
        synchronized(callbackLock) {
            callbackDeathRecipient?.let { old ->
                callbackBinder?.let { previous -> runCatching { previous.unlinkToDeath(old, 0) } }
            }
            val recipient = IBinder.DeathRecipient(::commitExit)
            runCatching { binder.linkToDeath(recipient, 0) }
                .onSuccess {
                    callbackBinder = binder
                    callbackDeathRecipient = recipient
                }
                .onFailure { commitExit() }
        }
    }

    /** Commits one physical exit and schedules it after the current framework callback can return. */
    private fun commitExit() {
        if (!exitCommitted.compareAndSet(false, true)) return
        synchronized(callbackLock) {
            callbackDeathRecipient?.let { recipient ->
                callbackBinder?.let { source -> runCatching { source.unlinkToDeath(recipient, 0) } }
            }
            callbackBinder = null
            callbackDeathRecipient = null
        }
        session.closeOwnedResources {
            exitAction()
        }
    }
}

internal inline fun committedInputBusiness(
    committed: Boolean,
    closeDecoded: () -> Unit,
    call: () -> Int,
): Int {
    if (!committed) return call()
    runCatching(closeDecoded)
    return RunHostCode.HOST_DIED.wireValue
}
