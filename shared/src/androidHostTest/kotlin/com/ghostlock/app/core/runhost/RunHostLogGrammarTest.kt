package com.ghostlock.app.core.runhost

import com.ghostlock.app.domain.run.LogDraft
import com.ghostlock.app.domain.run.LogLevel
import com.ghostlock.app.domain.run.LogOrigin
import java.util.concurrent.atomic.AtomicLong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Shared log grammar and per-source sequence behavior under their implementation owner. */
class RunHostLogGrammarTest {
    @Test
    fun draftGrammarUsesTheSharedMessageRule() {
        assertTrue(isValidRunHostLogMessage("probe:\u001B[32mPASS\u001B[0m"))
        assertFalse(isValidRunHostLogMessage("line-one\nline-two"))
        assertFalse(isValidRunHostLogMessage("unsupported:\u001B[1mstyle"))
        assertFalse(isValidRunHostLogMessage("诊断"))
        assertTrue(
            LogDraft(LogOrigin.Kotlin, LogLevel.Info, "probe: PASS").isValidRunHostLogDraft(),
        )
    }

    @Test
    fun sourceSequenceHasNoCumulativeCapAndRejectsOverflow() {
        val counter = AtomicLong(0L)
        repeat(16_384) { index ->
            assertEquals(index.toLong() + 1L, reserveRunHostLogSequence(counter))
        }
        assertEquals(16_385L, reserveRunHostLogSequence(counter))
        counter.set(Long.MAX_VALUE - 1L)
        assertEquals(Long.MAX_VALUE, reserveRunHostLogSequence(counter))
        assertNull(reserveRunHostLogSequence(counter))
    }
}
