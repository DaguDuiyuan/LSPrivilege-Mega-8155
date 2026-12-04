package com.ghostlock.app.data.runhost.client

import com.ghostlock.app.core.runhost.RunHostCode
import com.ghostlock.app.core.runhost.RunHostIdentity
import com.ghostlock.app.core.runhost.RunHostSnapshotModel
import com.ghostlock.app.core.runhost.RunHostState
import com.ghostlock.app.domain.run.DiagnosticOutcome
import com.ghostlock.app.domain.run.LogConnectorEnd
import com.ghostlock.app.domain.run.LogDraft
import com.ghostlock.app.domain.run.LogLevel
import com.ghostlock.app.domain.run.LogOrigin
import com.ghostlock.app.domain.run.RunCapability
import com.ghostlock.app.domain.run.RunTerminal
import com.ghostlock.app.domain.run.StageResult
import com.ghostlock.app.run.RunHostLogRecord
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** App-side AIDL callback stream adapter tests; shared source connectors are tested in shared. */
class RunHostLogConnectorTest {
    @Test
    fun incompleteSourceMapsToOrdinaryWarning() {
        assertEquals(null, LogConnectorEnd.Drained.asIncompleteWarning())
        assertEquals(
            LogDraft(LogOrigin.Kotlin, LogLevel.Warn, "log source incomplete: marker-missing"),
            LogConnectorEnd.Incomplete("marker-missing").asIncompleteWarning(),
        )
    }

    @Test
    fun contiguousSequenceDrainsThroughTerminalMarker() = runBlocking {
        val connector = connector()
        val records = mutableListOf<LogDraft>()
        val collection = async(start = CoroutineStart.UNDISPATCHED) { connector.collect(records::add) }

        connector.receive(record(1L, 200L, "first"))
        connector.receive(record(2L, 100L, "second"))
        connector.receiveTerminal(snapshot(finalSequence = 2L))

        withTimeout(1_000L) { connector.terminalMarker.await() }
        assertEquals(LogConnectorEnd.Drained, collection.await())
        assertEquals(LogConnectorEnd.Drained, connector.end.await())
        assertEquals(listOf("first", "second"), records.map(LogDraft::message))
        assertEquals(listOf(200L, 100L), records.map(LogDraft::sourceElapsedMs))
    }

    @Test
    fun sequenceGapRetainsOnlyAcceptedPrefix() = runBlocking {
        val connector = connector()
        val records = mutableListOf<LogDraft>()
        val collection = async(start = CoroutineStart.UNDISPATCHED) { connector.collect(records::add) }
        connector.receive(record(1L, 1L, "accepted"))
        connector.receive(record(3L, 3L, "gap"))
        connector.receiveTerminal(snapshot(finalSequence = 3L))

        assertTrue(collection.await() is LogConnectorEnd.Incomplete)
        assertEquals(listOf("accepted"), records.map(LogDraft::message))
    }

    private fun connector(): RunHostLogConnector = RunHostLogConnector(IDENTITY) { 0 }

    private fun record(sequence: Long, elapsed: Long, message: String): RunHostLogRecord =
        RunHostLogRecord().also { row ->
            row.runId = IDENTITY.runId
            row.generation = IDENTITY.generation
            row.sequence = sequence
            row.elapsedRealtimeMs = elapsed
            row.origin = LogOrigin.Native.wireValue
            row.level = LogLevel.Info.wireValue
            row.message = message
        }

    private fun snapshot(finalSequence: Long): RunHostSnapshotModel = RunHostSnapshotModel(
        identity = IDENTITY,
        state = RunHostState.TERMINAL,
        lastCode = RunHostCode.OK,
        runCapability = RunCapability.DIAGNOSTIC_ONLY,
        diagnosticOutcome = DiagnosticOutcome.PASS,
        backendPrimitive = StageResult.SUCCESS,
        scriptDispatch = StageResult.SKIPPED,
        payloadItems = emptyList(),
        payloadOverall = StageResult.SKIPPED,
        finishItems = emptyList(),
        finishOverall = StageResult.SKIPPED,
        backendCleanup = StageResult.SUCCESS,
        terminal = RunTerminal.DIAGNOSTIC_COMPLETE,
        logSequence = finalSequence,
        droppedLogs = 0L,
    )

    private companion object {
        val IDENTITY = RunHostIdentity("1".repeat(32), 1L)
    }
}
