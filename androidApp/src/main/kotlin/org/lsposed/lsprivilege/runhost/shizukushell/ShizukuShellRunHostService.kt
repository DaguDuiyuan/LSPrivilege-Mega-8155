package org.lsposed.lsprivilege.runhost.shizukushell

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.Keep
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

/** Shizuku shell-UID execution-domain framework entry for the shared one-shot RunHost implementation. */
class ShizukuShellRunHostService() : IRunHost.Stub() {
    @Volatile
    private var context: Context? = null
    private val exitCommitted = AtomicBoolean(false)

    private val session = RunHostSession.forShizukuShell { context }
    private val endpoint = RunHostBinderEndpoint(session)

    @Keep
    constructor(context: Context) : this() {
        this.context = context
    }

    override fun setCallback(
        runId: String,
        generation: Long,
        callback: IRunHostCallback,
    ): Int = businessCode { endpoint.setCallback(runId, generation, callback) }

    override fun openKrpcEndpoint(
        runId: String,
        generation: Long,
        appEndpoint: IRunHostKrpcEndpoint,
    ): IRunHostKrpcEndpoint? =
        if (exitCommitted.get()) null else endpoint.openKrpcEndpoint(runId, generation, appEndpoint)

    override fun prepare(request: RunHostRequest): Int =
        if (exitCommitted.get()) {
            request.closeDecodedDescriptors()
            RunHostCode.HOST_DIED.wireValue
        } else endpoint.prepare(request)

    override fun prepareExecution(preparation: RunExecutionPreparation): Int = try {
        businessCode { RunHostCode.EXECUTION_DOMAIN_MISMATCH.wireValue }
    } finally {
        preparation.closeDecodedExecutionInputs()
    }

    override fun start(runId: String, generation: Long): Int = businessCode {
        endpoint.start(runId, generation)
    }

    override fun getSnapshot(runId: String, generation: Long): RunHostSnapshotReply =
        if (exitCommitted.get()) hostDiedReply() else endpoint.getSnapshot(runId, generation)

    override fun cancel(runId: String, generation: Long): Int = businessCode {
        endpoint.cancel(runId, generation)
    }

    override fun requestClose(runId: String, generation: Long): Int =
        businessCode { endpoint.requestClose(runId, generation) }

    override fun destroy() {
        if (!session.frameworkDestroyAuthorized() || !exitCommitted.compareAndSet(false, true)) return
        val exit = Runnable { System.exit(0) }
        val looper = Looper.getMainLooper()
        if (looper != null) Handler(looper).post(exit) else Thread(exit, "lsprivilege-runhost-exit").start()
    }

    private fun businessCode(call: () -> Int): Int =
        if (exitCommitted.get()) RunHostCode.HOST_DIED.wireValue else call()

    private fun hostDiedReply(): RunHostSnapshotReply = RunHostSnapshotReply().also { reply ->
        reply.code = RunHostCode.HOST_DIED.wireValue
        reply.snapshot = null
    }
}
