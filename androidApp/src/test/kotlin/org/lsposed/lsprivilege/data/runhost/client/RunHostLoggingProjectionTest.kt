package org.lsposed.lsprivilege.data.runhost.client

import org.lsposed.lsprivilege.core.log.RunIdentity
import org.lsposed.lsprivilege.core.log.RunLoggingContext
import org.lsposed.lsprivilege.core.log.RunSessionProjection
import org.lsposed.lsprivilege.domain.run.LogOrigin
import org.lsposed.lsprivilege.domain.run.RunSessionState
import org.lsposed.lsprivilege.logging.rpc.BarrierDrainResult
import org.lsposed.lsprivilege.logging.rpc.BarrierRequest
import org.lsposed.lsprivilege.logging.rpc.LogRecord
import org.lsposed.lsprivilege.logging.rpc.RunHostLoggingReader
import org.lsposed.lsprivilege.logging.rpc.RunLoggingIdentity
import org.lsposed.lsprivilege.logging.rpc.WorkerLogItem
import org.lsposed.lsprivilege.logging.runtime.Log4jRuntime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.apache.logging.log4j.core.LogEvent
import org.apache.logging.log4j.core.appender.AbstractAppender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

/** Exercises the App reader through the same Log4j product entry used by UI and file appenders. */
class RunHostLoggingProjectionTest {
    @Test
    fun eachWorkerRecordReachesProductAndUiProjectionExactlyOnceWithItsSource() = runBlocking {
        val identity = RunLoggingIdentity("rpc-projection-run", 3)
        val projection = RunSessionProjection()
        projection.beginRun(RunSessionState(), RunIdentity(identity.runId, identity.generation))
        val sink = ProductProjectionSink(projection)
        Log4jRuntime.start(listOf(sink))
        try {
            val replies = Channel<org.lsposed.lsprivilege.logging.rpc.BarrierResult>(Channel.UNLIMITED)
            val workerRecords = listOf("KOTLIN", "NATIVE", "SHELL").mapIndexed { index, source ->
                WorkerLogItem.Record(
                    LogRecord(
                        loggerName = "lsprivilege.worker.source$index",
                        level = "INFO",
                        message = "worker-$source",
                        sourceCategory = source,
                        marker = null,
                        context = mapOf(RunLoggingContext.ORIGIN to (index + 1).toString()),
                        throwable = null,
                    ),
                )
            }
            val reader = RunHostLoggingReader(
                identity = identity,
                replies = replies,
                readRecord = { run, record ->
                    org.lsposed.lsprivilege.logging.rpc.replayRemoteLog(
                        run,
                        record,
                        Log4jRuntime.getLogger(record.loggerName),
                    )
                },
                enqueueProductBarrier = { run ->
                    val queued = Log4jRuntime.requestOutputBarrier(
                        mapOf(
                            RunLoggingContext.RUN_ID to run.runId,
                            RunLoggingContext.GENERATION to run.generation.toString(),
                        ),
                    )
                    CompletableDeferred<BarrierDrainResult>().also { result ->
                        launch {
                            val drained = queued.await()
                            result.complete(BarrierDrainResult(drained.first, drained.second))
                        }
                    }
                },
            )

            reader.collect((workerRecords + WorkerLogItem.Barrier(BarrierRequest(1))).asFlow())
            assertTrue(replies.receive().complete)
            assertEquals(listOf("worker-KOTLIN", "worker-NATIVE", "worker-SHELL"), sink.messages)
            val rows = projection.state.value.entries.toList()
            assertEquals(listOf(LogOrigin.Kotlin, LogOrigin.Native, LogOrigin.Shell), rows.map { it.origin })
            assertEquals(sink.messages, rows.map { it.message })
        } finally {
            assertTrue(Log4jRuntime.stop(3, TimeUnit.SECONDS))
        }
    }

    private class ProductProjectionSink(
        private val projection: RunSessionProjection,
    ) : AbstractAppender("RPC_PROJECTION_PRODUCT_SINK", null, null, true, emptyArray()) {
        val messages = mutableListOf<String>()

        override fun append(event: LogEvent) {
            messages += event.message.formattedMessage
            projection.accept(event)
        }
    }
}
