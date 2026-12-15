package org.lsposed.lsprivilege.core.runhost

import org.lsposed.lsprivilege.domain.run.DiagnosticOutcome
import org.lsposed.lsprivilege.domain.run.ExitKind
import org.lsposed.lsprivilege.domain.run.ResultReason
import org.lsposed.lsprivilege.domain.run.RunCapability
import org.lsposed.lsprivilege.domain.run.RunTerminal
import org.lsposed.lsprivilege.domain.run.StageResult
import org.lsposed.lsprivilege.domain.run.StageState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure contract cases for the immutable six-layer RunHost snapshot. */
class RunHostSnapshotContractTest {
    /** A completed diagnostic fixture never upgrades to product success. */
    @Test
    fun diagnosticTerminalIsNotProductSuccess() {
        val snapshot = diagnosticSnapshot()
        assertFalse(snapshot.toRunReport().isProductSuccess)
    }

    /** Capability, outcome, and terminal combinations outside the wire table fail closed. */
    @Test
    fun diagnosticCapabilityRejectsProductSuccessTerminal() {
        assertThrows(IllegalArgumentException::class.java) {
            diagnosticSnapshot().copy(terminal = RunTerminal.SUCCESS)
        }
    }

    /** Illegal state/reason/exit conjunctions fail at snapshot construction. */
    @Test
    fun stageConjunctionRejectsExitMismatch() {
        assertThrows(IllegalArgumentException::class.java) {
            diagnosticSnapshot().copy(
                backendPrimitive = StageResult(
                    state = StageState.SUCCESS,
                    reason = ResultReason.NONE,
                    exitKind = ExitKind.PROCESS_EXIT,
                    exitValue = 1,
                ),
            )
        }
    }

    /** Workspace retention is limited to the exact four recovery or evidence terminals. */
    @Test
    fun workspaceRetentionMatchesExactTerminalSet() {
        val retaining = setOf(
            RunTerminal.UNKNOWN,
            RunTerminal.NEEDS_ATTENTION,
            RunTerminal.REBOOT_REQUIRED,
            RunTerminal.REBOOT_REQUESTED,
        )
        RunTerminal.entries.forEach { terminal ->
            if (terminal in retaining) {
                assertTrue(terminal.requiresWorkspaceRetention())
            } else {
                assertFalse(terminal.requiresWorkspaceRetention())
            }
        }
    }

    /** Returns one legal completed diagnostic fixture snapshot. */
    private fun diagnosticSnapshot(): RunHostSnapshotModel = RunHostSnapshotModel(
        identity = RunHostIdentity("0".repeat(32), 1L),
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
}
