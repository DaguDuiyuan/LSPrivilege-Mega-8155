package org.lsposed.lsprivilege.plugin.api.v2

import java.io.ByteArrayInputStream
import java.io.FileInputStream
import java.nio.file.Files
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.apache.logging.log4j.core.LogEvent
import org.apache.logging.log4j.core.LoggerContext
import org.apache.logging.log4j.core.appender.AbstractAppender
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class NativeLoggerBridgeTest {
    @Test
    fun `native callback and caller owned fd lines reach the supplied Logger`() {
        val events = Collections.synchronizedList(mutableListOf<LogEvent>())
        val latch = CountDownLatch(3)
        val appender = object : AbstractAppender("native-bridge-test", null, null, true, emptyArray()) {
            override fun append(event: LogEvent) {
                events += event.toImmutable()
                latch.countDown()
            }
        }
        val context = LoggerContext("native-bridge-test-context")
        context.start()
        val config = context.configuration
        appender.start()
        config.addAppender(appender)
        config.rootLogger.addAppender(appender, org.apache.logging.log4j.Level.ALL, null)
        config.rootLogger.level = org.apache.logging.log4j.Level.ALL
        context.updateLoggers()
        val logger = context.getLogger("plugin.native")
        try {
            NativeLoggerBridge.emit(logger, 3, "/source/diag.c", 27, "callback")
            assertEquals(2, NativeLoggerBridge.readFdLines(
                ByteArrayInputStream("[I/10ms] line\n[W/11ms] warning\n".toByteArray()), logger,
            ))
            assertTrue(latch.await(2, TimeUnit.SECONDS))
            assertEquals(listOf("diag.c:27 callback", "line", "warning"), events.map { it.message.formattedMessage })
            assertEquals(listOf("WARN", "INFO", "WARN"), events.map { it.level.name() })
        } finally {
            context.stop(3, TimeUnit.SECONDS)
        }
    }

    @Test
    fun `caller supplied FileInputStream fd remains open after forwarding`() {
        val file = Files.createTempFile("lsprivilege-native-logs", ".txt")
        Files.writeString(file, "[E/4ms] fd-event\n")
        val context = LoggerContext("native-fd-test")
        context.start()
        val events = Collections.synchronizedList(mutableListOf<String>())
        val appender = object : AbstractAppender("fd-sink", null, null, true, emptyArray()) {
            override fun append(event: LogEvent) { events += event.message.formattedMessage }
        }
        appender.start()
        context.configuration.addAppender(appender)
        context.configuration.rootLogger.addAppender(appender, org.apache.logging.log4j.Level.ALL, null)
        context.configuration.rootLogger.level = org.apache.logging.log4j.Level.ALL
        context.updateLoggers()
        val input = FileInputStream(file.toFile())
        try {
            assertEquals(1, NativeLoggerBridge.readFd(input, context.getLogger("plugin.fd")))
            assertTrue(input.fd.valid())
            assertEquals(listOf("fd-event"), events)
        } finally {
            input.close()
            context.stop(3, TimeUnit.SECONDS)
            Files.deleteIfExists(file)
        }
    }

    @Test
    fun `fd reader drops oversized records without closing caller stream`() {
        val input = TrackingInputStream(("x".repeat(NativeLoggerBridge.MAX_FD_LINE_BYTES + 1) + "\nvalid\n").toByteArray())
        val context = LoggerContext("native-bridge-oversize")
        context.start()
        val events = Collections.synchronizedList(mutableListOf<String>())
        val appender = object : AbstractAppender("oversize-sink", null, null, true, emptyArray()) {
            override fun append(event: LogEvent) { events += event.message.formattedMessage }
        }
        appender.start()
        context.configuration.addAppender(appender)
        context.configuration.rootLogger.addAppender(appender, org.apache.logging.log4j.Level.ALL, null)
        context.configuration.rootLogger.level = org.apache.logging.log4j.Level.ALL
        context.updateLoggers()

        try {
            assertEquals(1, NativeLoggerBridge.readFdLines(input, context.getLogger("plugin.fd")))
            assertTrue(!input.closed)
            assertEquals(listOf("valid"), events)
        } finally {
            context.stop(3, TimeUnit.SECONDS)
        }
    }

    private class TrackingInputStream(bytes: ByteArray) : ByteArrayInputStream(bytes) {
        var closed: Boolean = false
        override fun close() { closed = true }
    }
}
