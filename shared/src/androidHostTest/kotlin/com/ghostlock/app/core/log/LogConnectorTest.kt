package com.ghostlock.app.core.log

import com.ghostlock.app.core.runhost.RunHostLogSource

import com.ghostlock.app.data.log.FdLogConnector
import com.ghostlock.app.domain.run.LogConnectorEnd
import com.ghostlock.app.domain.run.LogDraft
import com.ghostlock.app.domain.run.LogLevel
import com.ghostlock.app.domain.run.LogOrigin
import java.io.ByteArrayInputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Source-contract tests for complete FIFO drain, accepted-prefix failure, and terminal ownership. */
class LogConnectorTest {
    /** A Kotlin producer has no cumulative count gate and drains every accepted draft before normal completion. */
    @Test
    fun kotlinSourceDrainsUnlimitedFifoBeforeDrained() = runBlocking {
        val connector = RunHostLogSource()
        val records = mutableListOf<LogDraft>()
        val collection = async(start = CoroutineStart.UNDISPATCHED) {
            connector.collect(records::add)
        }

        repeat(20_000) { index ->
            connector.emit(LogDraft(LogOrigin.Kotlin, LogLevel.Debug, "kotlin-$index"))
        }
        connector.finishInput()

        assertEquals(LogConnectorEnd.Drained, collection.await())
        assertEquals(20_000, records.size)
        assertEquals("kotlin-0", records.first().message)
        assertEquals("kotlin-19999", records.last().message)
    }

    /** Producer failure closes only the write side and preserves the complete already-accepted prefix. */
    @Test
    fun kotlinSourceFailureDrainsAcceptedPrefixAsIncomplete() = runBlocking {
        val connector = RunHostLogSource()
        val records = mutableListOf<LogDraft>()
        val collection = async(start = CoroutineStart.UNDISPATCHED) {
            connector.collect(records::add)
        }

        connector.emit(LogDraft(LogOrigin.Kotlin, LogLevel.Info, "accepted-one"))
        connector.emit(LogDraft(LogOrigin.Kotlin, LogLevel.Info, "accepted-two"))
        connector.finishInputIncomplete("producer-failed")

        assertEquals(LogConnectorEnd.Incomplete("producer-failed"), collection.await())
        assertEquals(listOf("accepted-one", "accepted-two"), records.map(LogDraft::message))
    }

    /** FD parsing is chunk-independent, retains physical FIFO, and never reorders decreasing source clocks. */
    @Test
    fun fdSourceStreamsChunkedRecordsThroughEofWithoutTimestampSorting() = runBlocking {
        val bytes = "[I/200ms] native-first\n[W/100ms] native-second\n".toByteArray(Charsets.US_ASCII)
        val input = PipedInputStream()
        val output = PipedOutputStream(input)
        val connector = FdLogConnector(input, LogOrigin.Native, true)
        val records = mutableListOf<LogDraft>()
        val collection = async(Dispatchers.IO) { connector.collect(records::add) }

        bytes.asList().chunked(3).forEach { chunk ->
            output.write(chunk.toByteArray())
            output.flush()
        }
        assertFalse(collection.isCompleted)
        output.close()

        assertEquals(LogConnectorEnd.Drained, collection.await())
        connector.close()

        assertEquals(listOf("native-first", "native-second"), records.map(LogDraft::message))
        assertEquals(listOf(200L, 100L), records.map(LogDraft::sourceElapsedMs))
        assertEquals(listOf(LogLevel.Info, LogLevel.Warn), records.map(LogDraft::level))
    }

    /** Malformed, partial, and oversized FD tails stop acceptance while keeping each valid prefix. */
    @Test
    fun fdSourceReturnsIncompleteForEveryUnprovableTail() = runBlocking {
        val cases = listOf(
            "[I/1ms] accepted\nbroken\n[I/2ms] ignored\n" to listOf("accepted"),
            "[I/1ms] partial" to emptyList(),
            "[I/1ms] " + "x".repeat(9_000) + "\n" to emptyList(),
        )

        cases.forEach { (text, expected) ->
            val connector = FdLogConnector(
                ByteArrayInputStream(text.toByteArray(Charsets.US_ASCII)),
                LogOrigin.Native,
                true,
            )
            val records = mutableListOf<LogDraft>()
            val end = connector.collect(records::add)
            connector.close()
            assertTrue(end is LogConnectorEnd.Incomplete)
            assertEquals(expected, records.map(LogDraft::message))
        }
    }

}
