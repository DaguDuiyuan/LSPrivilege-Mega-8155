package com.ghostlock.app.data.runhost.client

import com.ghostlock.app.core.runhost.RunHostIdentity
import com.ghostlock.app.domain.run.LogDraft
import com.ghostlock.app.domain.run.LogLevel
import com.ghostlock.app.domain.run.LogOrigin
import com.ghostlock.app.run.RunHostLogRecord
import java.util.concurrent.atomic.AtomicLong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Source-local log validation and sequence cases for the RunHost callback adapter. */
class RunHostLogCursorTest {
    /** Callback sequence validates one RunHost source and leaves source time as unordered metadata. */
    @Test
    fun cursorKeepsSourceSequencePrivateToDeliveryValidation() {
        val identity = RunHostIdentity("0".repeat(32), 1L)
        val cursor = RunHostLogCursor(identity) { 0 }
        val first = cursor.accept(logRecord(identity, 1L, 900L))
        assertTrue(first is RunHostLogCursorResult.Accepted)
        first as RunHostLogCursorResult.Accepted
        assertEquals(900L, first.draft.sourceElapsedMs)
        assertTrue(cursor.accept(logRecord(identity, 1L, 100L)) is RunHostLogCursorResult.Rejected)
        assertEquals("runhost-log-terminal-gap", cursor.terminalFailure(2L, 0L))
    }

    /** @return One bounded typed callback record for cursor-only host tests. */
    private fun logRecord(
        identity: RunHostIdentity,
        sequence: Long,
        elapsedMs: Long,
    ): RunHostLogRecord = RunHostLogRecord().also { record ->
        record.runId = identity.runId
        record.generation = identity.generation
        record.sequence = sequence
        record.elapsedRealtimeMs = elapsedMs
        record.origin = LogOrigin.Native.wireValue
        record.level = LogLevel.Info.wireValue
        record.message = "cursor-$sequence"
    }
}
