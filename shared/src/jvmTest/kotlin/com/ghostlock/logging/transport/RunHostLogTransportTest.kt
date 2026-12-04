package com.ghostlock.logging.transport

import java.util.Collections
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.apache.logging.log4j.core.LogEvent
import org.apache.logging.log4j.core.appender.AbstractAppender
import com.ghostlock.logging.runtime.IsolatedLog4jContext

class RunHostLogTransportTest {
    @Test
    fun `receiver accepts contiguous sequence deduplicates replay and requests missing prefix`() {
        val delivered = Collections.synchronizedList(mutableListOf<String>())
        val receiver = AppLogEventReceiver({ delivered += it.formattedMessage }, InMemoryLogStreamCursorStore())
        val stream = RunHostLogStream(RunHostProcessRole.FLOWHOST, "stream-a")
        stream.emit(event("one"))
        stream.emit(event("two"))
        val opened = stream.reconnect(receiver)
        assertEquals(0L, opened)

        val all = batch(stream.streamId, 1, "one", "two")
        assertEquals(2L, receiver.append(all).acceptedThroughSequence)
        assertEquals(2L, receiver.append(all).acceptedThroughSequence)
        assertEquals(listOf("one", "two"), delivered)

        val gap = batch(stream.streamId, 4, "four")
        assertEquals(2L, receiver.append(gap).acceptedThroughSequence)
    }

    @Test
    fun `sender preserves sequence through lost acknowledgement reconnect and drains before close`() {
        val delivered = mutableListOf<String>()
        val receiver = AppLogEventReceiver({ delivered += it.formattedMessage }, InMemoryLogStreamCursorStore())
        val stream = RunHostLogStream(RunHostProcessRole.SHIZUKU_RUNHOST, "stream-b")
        stream.emit(event("one"))
        stream.emit(event("two"))
        stream.reconnect(object : LogBatchEndpoint by receiver {
            private var loseAck = true
            override fun append(batch: LogBatch): LogBatchAck {
                val ack = receiver.append(batch)
                if (loseAck) {
                    loseAck = false
                    error("ack was lost after receiver commit")
                }
                return ack
            }
        })
        assertNull(runCatching { stream.flushOnce() }.getOrNull())
        assertEquals(2, stream.pendingCount())
        stream.reconnect(receiver)
        assertEquals(2L, stream.flushOnce()?.acceptedThroughSequence)
        assertEquals(listOf("one", "two"), delivered)
        stream.requestClose()
        assertTrue(stream.closeOnce()?.closed == true)
        assertEquals(0, stream.pendingCount())
    }

    @Test
    fun `missing stream end remains incomplete and close waits for final sequence`() {
        val store = com.ghostlock.logging.transport.InMemoryLogStreamCursorStore()
        val receiver = AppLogEventReceiver({ }, store)
        receiver.open(RunHostProcessRole.FLOWHOST, "stream-c")
        receiver.markProcessDeath("stream-c")
        assertEquals(LogStreamState.INCOMPLETE, receiver.state("stream-c"))
        assertFalse(receiver.close(LogStreamEnd("stream-c", 1, 0)).closed)
        val restarted = AppLogEventReceiver({ }, store)
        assertEquals(0L, restarted.open(RunHostProcessRole.FLOWHOST, "stream-c").acceptedThroughSequence)
        assertEquals(LogStreamState.INCOMPLETE, restarted.state("stream-c"))
    }

    @Test
    fun `private file cursor survives receiver restart and prevents duplicate App redelivery`() {
        val directory = kotlin.io.path.createTempDirectory("runhost-log-cursor").toFile()
        try {
            val delivered = mutableListOf<String>()
            val first = AppLogEventReceiver(
                { delivered += it.formattedMessage },
                FileLogStreamCursorStore(directory),
            )
            first.open(RunHostProcessRole.SHIZUKU_RUNHOST, "durable-stream")
            assertEquals(1L, first.append(batch("durable-stream", 1, "one", role = RunHostProcessRole.SHIZUKU_RUNHOST)).acceptedThroughSequence)
            first.markProcessDeath("durable-stream")

            val restarted = AppLogEventReceiver(
                { delivered += it.formattedMessage },
                FileLogStreamCursorStore(directory),
            )
            assertEquals(1L, restarted.open(RunHostProcessRole.SHIZUKU_RUNHOST, "durable-stream").acceptedThroughSequence)
            assertEquals(LogStreamState.INCOMPLETE, restarted.state("durable-stream"))
            assertEquals(1L, restarted.append(batch("durable-stream", 1, "one", role = RunHostProcessRole.SHIZUKU_RUNHOST)).acceptedThroughSequence)
            assertEquals(2L, restarted.append(batch("durable-stream", 2, "two", role = RunHostProcessRole.SHIZUKU_RUNHOST)).acceptedThroughSequence)
            assertEquals(listOf("one", "two"), delivered)
            assertTrue(restarted.close(LogStreamEnd("durable-stream", 2, 0)).closed)
            val afterClose = FileLogStreamCursorStore(directory).read("durable-stream")
            assertEquals(2L, afterClose?.acceptedThroughSequence)
            assertEquals(2L, afterClose?.end?.lastSequence)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun `RunHost appender captures event at emission and App receiver delivers only to product context`() {
        val received = CountDownLatch(1)
        val productEvents = Collections.synchronizedList(mutableListOf<LogEvent>())
        val productSink = object : AbstractAppender("product", null, null, true, emptyArray()) {
            override fun append(event: LogEvent) {
                productEvents += event.toImmutable()
                received.countDown()
            }
        }
        val product = IsolatedLog4jContext.start("app-product", listOf(productSink))
        val redeliver = AppLoggerContextRedeliverer(product::logger)
        val receiver = AppLogEventReceiver(redeliver::deliver, InMemoryLogStreamCursorStore())
        val stream = RunHostLogStream(RunHostProcessRole.FLOWHOST, "stream-d")
        receiver.open(RunHostProcessRole.FLOWHOST, stream.streamId)
        val transportAppender = RunHostTransportAppender("runhost-transport", stream)
        val runhost = IsolatedLog4jContext.start("worker-context", listOf(transportAppender))
        val marker = org.apache.logging.log4j.MarkerManager.getMarker("NATIVE")
        org.apache.logging.log4j.ThreadContext.put("request", "captured-at-emission")
        runhost.logger("same.name").warn(marker, "remote-event", IllegalArgumentException("native-failure"))
        org.apache.logging.log4j.ThreadContext.clearMap()

        stream.reconnect(receiver)
        stream.flushOnce()
        assertTrue(received.await(2, TimeUnit.SECONDS))
        assertEquals(1, productEvents.size)
        val event = productEvents.single()
        assertEquals("same.name", event.loggerName)
        assertEquals("WARN", event.level.name())
        assertEquals("remote-event", event.message.formattedMessage)
        assertEquals("NATIVE", event.marker?.name)
        assertEquals("captured-at-emission", event.contextMap["request"])
        assertEquals("java.lang.IllegalArgumentException: native-failure", event.thrown?.message)

        assertTrue(runhost.close(3, TimeUnit.SECONDS))
        stream.requestClose()
        assertTrue(stream.closeOnce()?.closed == true)
        assertTrue(product.close(3, TimeUnit.SECONDS))
    }

    @Test
    fun `App UID and Shizuku bootstraps use independent contexts and converge once in App product context`() {
        val received = CountDownLatch(2)
        val productEvents = Collections.synchronizedList(mutableListOf<LogEvent>())
        val productSink = object : AbstractAppender("combined-product", null, null, true, emptyArray()) {
            override fun append(event: LogEvent) {
                productEvents += event.toImmutable()
                received.countDown()
            }
        }
        val product = IsolatedLog4jContext.start("app-main-product", listOf(productSink))
        val receiver = AppLogEventReceiver(
            AppLoggerContextRedeliverer(product::logger)::deliver,
            InMemoryLogStreamCursorStore(),
        )
        val appUid = RunHostLoggingRuntime.start("flowhost-private", RunHostProcessRole.FLOWHOST) { receiver }
        val shizuku = RunHostLoggingRuntime.start("shizuku-private", RunHostProcessRole.SHIZUKU_RUNHOST) { receiver }

        assertFalse(appUid.logger("same.plugin.logger") === shizuku.logger("same.plugin.logger"))
        appUid.logger("same.plugin.logger").info("from-flowhost")
        shizuku.logger("same.plugin.logger").warn("from-shizuku")
        assertTrue(received.await(3, TimeUnit.SECONDS))
        assertEquals(setOf("from-flowhost", "from-shizuku"), productEvents.map { it.message.formattedMessage }.toSet())
        assertEquals(2, productEvents.size)

        assertTrue(appUid.closeAndDrain(3, TimeUnit.SECONDS) == LogSenderDrainResult.Drained)
        assertTrue(shizuku.closeAndDrain(3, TimeUnit.SECONDS) == LogSenderDrainResult.Drained)
        assertTrue(product.close(3, TimeUnit.SECONDS))
    }

    private fun event(message: String) = TransportLogEvent("plugin.logger", "INFO", message, null, emptyMap(), null)

    private fun batch(streamId: String, first: Long, vararg messages: String, role: RunHostProcessRole = RunHostProcessRole.FLOWHOST) = LogBatch(
        role,
        streamId,
        first,
        messages.mapIndexed { index, message -> SequencedLogEvent(first + index, event(message)) },
    )
}
