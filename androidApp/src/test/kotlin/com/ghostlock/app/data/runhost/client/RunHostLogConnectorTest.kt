package com.ghostlock.app.data.runhost.client

import com.ghostlock.app.core.runhost.RunHostCode
import com.ghostlock.app.core.runhost.RunHostIdentity
import com.ghostlock.app.core.runhost.RunHostSnapshotModel
import com.ghostlock.app.core.runhost.RunHostState
import com.ghostlock.app.domain.run.DiagnosticOutcome
import com.ghostlock.app.domain.run.LogConnectorEnd
import com.ghostlock.app.domain.run.RunCapability
import com.ghostlock.app.domain.run.RunTerminal
import com.ghostlock.app.domain.run.StageResult
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** App-side completion state; remote records are projected through App Log4j only. */
class RunHostLogConnectorTest {
    @Test
    fun completionWaitsForRpcDrainWithoutForwardingRecordsAgain() = runBlocking {
        val connector = RunHostLogConnector(IDENTITY)
        var emitted = 0
        val collection = async(start = CoroutineStart.UNDISPATCHED) {
            connector.collect { emitted++ }
        }

        connector.receiveTerminal(snapshot(IDENTITY))
        connector.finishDrained()

        assertEquals(LogConnectorEnd.Drained, collection.await())
        assertEquals(0, emitted)
    }

    @Test
    fun mismatchedTerminalIdentityMarksProjectionIncomplete() = runBlocking {
        val connector = RunHostLogConnector(IDENTITY)
        val collection = async(start = CoroutineStart.UNDISPATCHED) { connector.collect {} }
        connector.receiveTerminal(snapshot(RunHostIdentity("2".repeat(32), 1L)))
        connector.finishDrained()

        assertEquals(LogConnectorEnd.Incomplete("runhost-log-terminal-identity"), collection.await())
    }

    private fun snapshot(identity: RunHostIdentity) = RunHostSnapshotModel(
        identity = identity,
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
    )

    private companion object {
        val IDENTITY = RunHostIdentity("1".repeat(32), 1L)
    }
}
