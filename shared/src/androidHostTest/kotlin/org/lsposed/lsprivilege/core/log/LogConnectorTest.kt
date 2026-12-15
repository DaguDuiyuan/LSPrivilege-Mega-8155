package org.lsposed.lsprivilege.core.log

import org.lsposed.lsprivilege.core.runhost.RunHostLogSource

import org.lsposed.lsprivilege.domain.run.LogConnectorEnd
import org.lsposed.lsprivilege.domain.run.LogDraft
import org.lsposed.lsprivilege.domain.run.LogLevel
import org.lsposed.lsprivilege.domain.run.LogOrigin
import kotlinx.coroutines.CoroutineStart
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

}
