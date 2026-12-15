package org.lsposed.lsprivilege.logging.rpc

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.apache.logging.log4j.Level
import org.apache.logging.log4j.core.impl.Log4jLogEvent
import org.apache.logging.log4j.core.LogEvent
import org.apache.logging.log4j.core.appender.AbstractAppender
import org.apache.logging.log4j.message.SimpleMessage
import org.apache.logging.log4j.ThreadContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.rpc.krpc.KrpcTransportMessage

class RunHostLoggingRpcTest {
    @Test
    fun `final barrier success permits normal close without incomplete notice`() = runBlocking {
        var calls = 0
        var markedIncomplete = false

        val acknowledged = awaitFinalLogBarrier(
            timeoutMillis = 100,
            awaitBarrier = {
                calls += 1
                BarrierResult(id = calls.toLong(), complete = true)
            },
            markIncomplete = { markedIncomplete = true },
        )

        assertTrue(acknowledged)
        assertEquals(1, calls)
        assertFalse(markedIncomplete)
    }

    @Test
    fun `final barrier timeout sends stable incomplete notice before close`() = runBlocking {
        var calls = 0
        var markedIncomplete = false

        val acknowledged = awaitFinalLogBarrier(
            timeoutMillis = 30,
            awaitBarrier = {
                calls += 1
                if (calls == 1) CompletableDeferred<BarrierResult>().await()
                BarrierResult(calls.toLong(), complete = false, failedSinks = listOf("worker-log-loss"))
            },
            markIncomplete = { markedIncomplete = true },
        )

        assertTrue(acknowledged)
        assertEquals(2, calls)
        assertTrue(markedIncomplete)
    }

    @Test
    fun `final barrier exception sends stable incomplete notice before close`() = runBlocking {
        var calls = 0
        var markedIncomplete = false

        val acknowledged = awaitFinalLogBarrier(
            timeoutMillis = 100,
            awaitBarrier = {
                calls += 1
                if (calls == 1) throw IllegalStateException("injected barrier failure")
                BarrierResult(calls.toLong(), complete = false, failedSinks = listOf("worker-log-loss"))
            },
            markIncomplete = { markedIncomplete = true },
        )

        assertTrue(acknowledged)
        assertEquals(2, calls)
        assertTrue(markedIncomplete)
    }

    @Test
    fun `incomplete final barrier sends stable incomplete notice before close`() = runBlocking {
        var calls = 0
        var markedIncomplete = false

        val acknowledged = awaitFinalLogBarrier(
            timeoutMillis = 100,
            awaitBarrier = {
                calls += 1
                if (calls == 1) BarrierResult(calls.toLong(), complete = false)
                else BarrierResult(calls.toLong(), complete = false, failedSinks = listOf("worker-log-loss"))
            },
            markIncomplete = { markedIncomplete = true },
        )

        assertTrue(acknowledged)
        assertEquals(2, calls)
        assertTrue(markedIncomplete)
    }

    @Test
    fun `run logging call carries records and ordered barrier replies over kRPC`() = runBlocking {
        val appToWorker = Channel<KrpcTransportMessage>(Channel.UNLIMITED)
        val workerToApp = Channel<KrpcTransportMessage>(Channel.UNLIMITED)
        val hostTransport = ChannelKrpcTransport(workerToApp, appToWorker, coroutineContext)
        val workerTransport = ChannelKrpcTransport(appToWorker, workerToApp, coroutineContext)
        val identity = RunLoggingIdentity("run-rpc-test", 7)
        val sink = RecordingSink()
        org.lsposed.lsprivilege.logging.runtime.Log4jRuntimeTestSupport.startWithSinks(listOf(sink))
        val worker = RunHostLoggingSession(identity)
        val server = RunLoggingKrpcServer(workerTransport, worker.service)
        val client = RunLoggingKrpcClient(hostTransport)
        val replies = Channel<BarrierResult>(Channel.UNLIMITED)
        val reader = RunHostLoggingReader(
            identity = identity,
            replies = replies,
            onIncomplete = {},
            readRecord = { run, record ->
                assertEquals(identity, run)
                replayRemoteLog(run, record, org.lsposed.lsprivilege.logging.runtime.Log4jRuntime.getLogger(record.loggerName))
            },
            enqueueProductBarrier = { run ->
                org.lsposed.lsprivilege.logging.runtime.Log4jRuntime.requestOutputBarrier(
                    mapOf(
                        "lsprivilege.run.id" to run.runId,
                        "lsprivilege.run.generation" to run.generation.toString(),
                    ),
                )
                    .let { pending -> kotlinx.coroutines.CompletableDeferred<BarrierDrainResult>().also { result ->
                        kotlinx.coroutines.CoroutineScope(coroutineContext).launch {
                            val (complete, failed) = pending.await()
                            result.complete(BarrierDrainResult(complete, failed))
                        }
                    } }
            },
        )
        val readJob = launch {
            reader.collect(client.logging.connect(identity, replies.receiveAsFlow()))
        }
        ThreadContext.put("lsprivilege.run.origin", "3")
        worker.logger("lsprivilege.test.worker").info("rpc-record")
        ThreadContext.clearMap()

        assertTrue(worker.awaitFlushed().complete)
        assertEquals(listOf("rpc-record"), sink.messages)
        assertEquals(listOf("3"), sink.origins)

        worker.close()
        readJob.join()
        client.close()
        server.close()
        hostTransport.close()
        workerTransport.close()
        assertTrue(org.lsposed.lsprivilege.logging.runtime.Log4jRuntime.stop(3, java.util.concurrent.TimeUnit.SECONDS))
        org.lsposed.lsprivilege.logging.runtime.Log4jRuntimeTestSupport.reset()
    }

    @Test
    fun `truncated multibyte record and context loss survive ordered barrier`() = runBlocking {
        val appToWorker = Channel<KrpcTransportMessage>(Channel.UNLIMITED)
        val workerToApp = Channel<KrpcTransportMessage>(Channel.UNLIMITED)
        val hostTransport = ChannelKrpcTransport(workerToApp, appToWorker, coroutineContext)
        val workerTransport = ChannelKrpcTransport(appToWorker, workerToApp, coroutineContext)
        val identity = RunLoggingIdentity("run-rpc-loss", 8)
        val sink = RecordingSink()
        org.lsposed.lsprivilege.logging.runtime.Log4jRuntimeTestSupport.startWithSinks(listOf(sink))
        val worker = RunHostLoggingSession(identity)
        val server = RunLoggingKrpcServer(workerTransport, worker.service)
        val client = RunLoggingKrpcClient(hostTransport)
        val replies = Channel<BarrierResult>(Channel.UNLIMITED)
        val incomplete = mutableListOf<String>()
        val capturedRecords = mutableListOf<LogRecord>()
        val reader = RunHostLoggingReader(
            identity = identity,
            replies = replies,
            readRecord = { run, record ->
                capturedRecords += record
                replayRemoteLog(run, record, org.lsposed.lsprivilege.logging.runtime.Log4jRuntime.getLogger(record.loggerName))
            },
            enqueueProductBarrier = { run ->
                org.lsposed.lsprivilege.logging.runtime.Log4jRuntime.requestOutputBarrier(
                    mapOf("lsprivilege.run.id" to run.runId, "lsprivilege.run.generation" to run.generation.toString()),
                ).let { pending -> kotlinx.coroutines.CompletableDeferred<BarrierDrainResult>().also { result ->
                    launch {
                        val (complete, failed) = pending.await()
                        result.complete(BarrierDrainResult(complete, failed))
                    }
                } }
            },
            onIncomplete = incomplete::add,
        )
        val readJob = launch { reader.collect(client.logging.connect(identity, replies.receiveAsFlow())) }
        val message = "é😀".repeat(3_000)
        val error = IllegalStateException("栈帧😀".repeat(1_000))
        ThreadContext.put("lsprivilege.run.origin", "3")
        repeat(30) { ThreadContext.put("long-context-key-$it", "值😀".repeat(100)) }
        worker.logger("lsprivilege.test.shell").error(message, error)
        ThreadContext.clearMap()

        val barrier = worker.awaitFlushed()
        assertFalse(barrier.complete)
        assertTrue(barrier.failedSinks.contains("worker-log-loss"))
        val captured = capturedRecords.single()
        assertTrue(captured.truncated)
        assertEquals("SHELL", captured.sourceCategory)
        assertTrue(captured.context.size in 3..24)
        assertTrue(captured.message.encodeToByteArray().size <= 4_096)
        assertTrue(requireNotNull(captured.throwable).encodeToByteArray().size <= 2_048)
        assertEquals(1, sink.messages.size)
        assertTrue(sink.messages.single().startsWith("é😀"))
        assertTrue(incomplete.any { it.contains("worker-log-loss") })

        worker.close()
        readJob.join()
        client.close()
        server.close()
        hostTransport.close()
        workerTransport.close()
        assertTrue(org.lsposed.lsprivilege.logging.runtime.Log4jRuntime.stop(3, java.util.concurrent.TimeUnit.SECONDS))
        org.lsposed.lsprivilege.logging.runtime.Log4jRuntimeTestSupport.reset()
    }

    @Test
    fun `closed output send is latched as local logging loss`() {
        val output = Channel<WorkerLogItem>(Channel.UNLIMITED).apply { close() }
        var losses = 0
        val appender = RunHostLogAppender(RunLoggingIdentity("closed-send", 1), output) { losses++ }
        appender.start()
        appender.append(
            Log4jLogEvent.newBuilder()
                .setLoggerName("lsprivilege.test.worker")
                .setLevel(Level.INFO)
                .setMessage(SimpleMessage("closed"))
                .build(),
        )
        assertEquals(1, losses)
        appender.stop()
    }

    private class RecordingSink : AbstractAppender("RPC_TEST_SINK", null, null, true, emptyArray()) {
        val messages = mutableListOf<String>()
        val origins = mutableListOf<String?>()
        override fun append(event: LogEvent) {
            messages += event.message.formattedMessage
            origins.add(event.contextData.toMap()["lsprivilege.run.origin"]?.toString())
        }
    }
}
