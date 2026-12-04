package com.ghostlock.app.data.logging

import com.ghostlock.logging.runtime.IsolatedLog4jContext
import com.ghostlock.logging.transport.AppLogEventReceiver
import com.ghostlock.logging.transport.AppLoggerContextRedeliverer
import com.ghostlock.logging.transport.LogBatch
import com.ghostlock.logging.transport.RunHostLogStream
import com.ghostlock.logging.transport.RunHostProcessRole
import com.ghostlock.logging.transport.TransportLogEvent
import com.ghostlock.logging.transport.SequencedLogEvent
import java.util.Collections
import org.apache.logging.log4j.core.LogEvent
import org.apache.logging.log4j.core.appender.AbstractAppender
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class RunHostLoggingHostTest {
    @Test
    fun receiverDeduplicatesAndRedeliversOriginalIdentityOnlyOnce() {
        val events = Collections.synchronizedList(mutableListOf<LogEvent>())
        val sink = object : AbstractAppender("host-product", null, null, true, emptyArray()) {
            override fun append(event: LogEvent) { events += event.toImmutable() }
        }
        val context = IsolatedLog4jContext.start("host-app-product", listOf(sink))
        val receiver = AppLogEventReceiver(
            AppLoggerContextRedeliverer(context::logger)::deliver,
            InMemoryLogStreamCursorStore(),
        )
        val stream = RunHostLogStream(RunHostProcessRole.FLOWHOST, "host-stream")
        receiver.open(RunHostProcessRole.FLOWHOST, stream.streamId)
        val record = SequencedLogEvent(
            1,
            TransportLogEvent(
                "plugin.same-name",
                "WARN",
                "host-event",
                null,
                mapOf("ghostlock.plugin.id" to "owner.plugin", "ghostlock.module.id" to "native"),
                null,
            ),
        )
        val batch = LogBatch(RunHostProcessRole.FLOWHOST, stream.streamId, 1, listOf(record))
        assertEquals(1L, receiver.append(batch).acceptedThroughSequence)
        assertEquals(1L, receiver.append(batch).acceptedThroughSequence)
        assertTrue(context.close(3, java.util.concurrent.TimeUnit.SECONDS))
        assertEquals(1, events.size)
        assertEquals("owner.plugin", events.single().contextMap["ghostlock.plugin.id"])
        assertEquals("native", events.single().contextMap["ghostlock.module.id"])
    }
}
