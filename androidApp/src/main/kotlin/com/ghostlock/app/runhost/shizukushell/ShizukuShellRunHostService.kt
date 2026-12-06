package com.ghostlock.app.runhost.shizukushell

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.Keep
import com.ghostlock.app.core.runhost.RunHostCode
import com.ghostlock.app.data.runhost.RunHostSession
import com.ghostlock.app.data.runhost.wire.RunHostBinderEndpoint
import com.ghostlock.app.data.runhost.wire.closeDecodedDescriptors
import com.ghostlock.app.data.runhost.wire.closeDecodedExecutionInputs
import com.ghostlock.app.run.IRunHost
import com.ghostlock.app.run.IRunHostCallback
import com.ghostlock.app.run.IRunHostKrpcEndpoint
import com.ghostlock.app.run.RunHostRequest
import com.ghostlock.app.run.RunHostSnapshotReply
import com.ghostlock.app.run.RunExecutionPreparation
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
        if (looper != null) Handler(looper).post(exit) else Thread(exit, "ghostlock-runhost-exit").start()
    }

    private fun businessCode(call: () -> Int): Int =
        if (exitCommitted.get()) RunHostCode.HOST_DIED.wireValue else call()

    private fun hostDiedReply(): RunHostSnapshotReply = RunHostSnapshotReply().also { reply ->
        reply.code = RunHostCode.HOST_DIED.wireValue
        reply.snapshot = null
    }
}
