package com.ghostlock.app.data.runhost.client

import android.os.IBinder
import com.ghostlock.app.core.runhost.RunHostIdentity
import com.ghostlock.app.core.log.RunLoggingContext
import com.ghostlock.app.data.runhost.wire.RunHostKrpcBinderEndpoint
import com.ghostlock.app.run.IRunHost
import com.ghostlock.logging.rpc.AndroidKrpcTransport
import com.ghostlock.logging.rpc.AndroidRunHostLoggingClient
import com.ghostlock.logging.rpc.BarrierDrainResult
import com.ghostlock.logging.rpc.BarrierResult
import com.ghostlock.logging.rpc.RunHostLoggingReader
import com.ghostlock.logging.rpc.RunLoggingIdentity
import com.ghostlock.logging.rpc.WorkerLogItem
import com.ghostlock.logging.rpc.replayRemoteLog
import com.ghostlock.logging.runtime.Log4jRuntime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import java.util.concurrent.atomic.AtomicReference

/** Owns the session logging call from bootstrap until worker normal close or peer death. */
internal class RunHostLoggingClientOwner(
    host: IRunHost,
    identity: RunHostIdentity,
    scope: CoroutineScope,
    private val onIncomplete: (String) -> Unit = {},
    private val loggingFlow: (
        AndroidKrpcTransport,
        AndroidRunHostLoggingClient,
        RunLoggingIdentity,
        Flow<BarrierResult>,
    ) -> Flow<WorkerLogItem> =
        { _, rpcClient, identity, barrierReplies -> rpcClient.connect(identity, barrierReplies) },
) : RunHostLoggingOwner {
    private val peer = RunHostKrpcBinderEndpoint()
    private val transport: AndroidKrpcTransport
    private val client: AndroidRunHostLoggingClient
    private val replies = Channel<BarrierResult>(Channel.UNLIMITED)
    private val runIdentity = RunLoggingIdentity(identity.runId, identity.generation)
    private val terminalFailure = AtomicReference<Throwable?>()
    val completion: Job

    internal val failureCause: Throwable?
        get() = terminalFailure.get()

    init {
        val workerEndpoint = requireNotNull(
            host.openKrpcEndpoint(identity.runId, identity.generation, peer.binder),
        ) { "RunHost rejected its session logging endpoint" }
        peer.connect(workerEndpoint)
        transport = AndroidKrpcTransport(
            peer = peer,
            parentContext = scope.coroutineContext,
            maximumParcelBytes = IBinder.getSuggestedMaxIpcSizeBytes(),
        )
        client = AndroidRunHostLoggingClient(transport)
        completion = scope.launch {
            try {
                coroutineScope {
                    val reader = RunHostLoggingReader(
                        identity = runIdentity,
                        replies = replies,
                        readRecord = { run, record ->
                            replayRemoteLog(run, record, Log4jRuntime.getLogger(record.loggerName))
                        },
                        enqueueProductBarrier = { run ->
                            val queued = Log4jRuntime.requestOutputBarrier(
                                mapOf(
                                    RunLoggingContext.RUN_ID to run.runId,
                                    RunLoggingContext.GENERATION to run.generation.toString(),
                                ),
                            )
                            CompletableDeferred<BarrierDrainResult>().also { result ->
                                scope.launch {
                                    val drained = withTimeoutOrNull(4_000L) { queued.await() }
                                    result.complete(
                                        if (drained == null) BarrierDrainResult(false, listOf("app-sink-deadline"))
                                        else BarrierDrainResult(drained.first, drained.second),
                                    )
                                }
                            }
                        },
                        onIncomplete = onIncomplete,
                    )
                    val readerJob = launch {
                        reader.collect(loggingFlow(transport, client, runIdentity, replies.receiveAsFlow()))
                    }
                    val transportCloseJob = launch {
                        val failure = transport.awaitCloseCause()
                        if (failure != null) throw failure
                        transport.awaitInboundDrained()
                        client.close()
                        readerJob.cancelAndJoin()
                    }
                    try {
                        readerJob.join()
                    } finally {
                        transportCloseJob.cancel()
                    }
                }
            } catch (cancelled: CancellationException) {
                if (!currentCoroutineContext().isActive) throw cancelled
                recordFailure(cancelled)
            } catch (failure: Throwable) {
                recordFailure(failure)
            }
        }
    }

    private fun recordFailure(failure: Throwable) {
        terminalFailure.compareAndSet(null, failure)
        onIncomplete("runhost-logging-rpc-${failure::class.java.simpleName}")
    }

    override suspend fun awaitLoggingCallClosed() = completion.join()

    override fun close() {
        replies.close()
        client.close()
    }

}
