package org.lsposed.lsprivilege.core.runhost

import org.lsposed.lsprivilege.domain.run.LogDraft
import org.lsposed.lsprivilege.domain.run.LogLevel
import org.lsposed.lsprivilege.domain.run.LogOrigin
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Shared log grammar checks before records enter the logging RPC. */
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

}
