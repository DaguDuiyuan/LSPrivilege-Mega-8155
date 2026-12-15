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
import org.lsposed.lsprivilege.data.runhost.wire.closeDecodedExecutionInputs
import org.lsposed.lsprivilege.run.IRunHost
import org.lsposed.lsprivilege.run.IRunHostKrpcEndpoint
import org.lsposed.lsprivilege.run.RunExecutionPreparation
import java.util.concurrent.atomic.AtomicBoolean

/** App-UID execution-domain framework entry for the shared one-shot RunHost implementation. */
class AppUidRunHostService : Service() {
    private val exitCommitted = AtomicBoolean(false)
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

        override fun prepareExecution(preparation: RunExecutionPreparation): Int =
            committedInputBusiness(
                committed = exitCommitted.get(),
                closeDecoded = preparation::closeDecodedExecutionInputs,
            ) { endpoint.prepareExecution(preparation) }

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

    /** Commits one physical exit and schedules it after the current framework callback can return. */
    private fun commitExit() {
        if (!exitCommitted.compareAndSet(false, true)) return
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
