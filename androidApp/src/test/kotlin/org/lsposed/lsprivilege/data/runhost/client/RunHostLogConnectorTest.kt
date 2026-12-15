package org.lsposed.lsprivilege.data.runhost.client

import org.lsposed.lsprivilege.core.runhost.RunHostCode
import org.lsposed.lsprivilege.core.runhost.RunHostIdentity
import org.lsposed.lsprivilege.core.runhost.RunHostSnapshotModel
import org.lsposed.lsprivilege.core.runhost.RunHostState
import org.lsposed.lsprivilege.domain.run.DiagnosticOutcome
import org.lsposed.lsprivilege.domain.run.LogConnectorEnd
import org.lsposed.lsprivilege.domain.run.RunCapability
import org.lsposed.lsprivilege.domain.run.RunTerminal
import org.lsposed.lsprivilege.domain.run.StageResult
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
