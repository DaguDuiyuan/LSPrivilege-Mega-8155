package org.lsposed.lsprivilege.data.runhost.host

import org.lsposed.lsprivilege.core.flow.BackendRunFacts
import org.lsposed.lsprivilege.core.flow.RootScriptDecodeOutcome
import org.lsposed.lsprivilege.core.flow.RunReportComposer
import org.lsposed.lsprivilege.core.runhost.RunHostArtifactKind
import org.lsposed.lsprivilege.core.runhost.RunHostArtifactRequest
import org.lsposed.lsprivilege.core.runhost.RunHostIdentity
import org.lsposed.lsprivilege.core.runhost.RunHostPayloadAcceptance
import org.lsposed.lsprivilege.core.runhost.RunHostPayloadItemRequest
import org.lsposed.lsprivilege.core.runhost.RunHostPayloadKind
import org.lsposed.lsprivilege.core.runhost.RunHostRequestModel
import org.lsposed.lsprivilege.core.rootscript.PublishedArtifactIdentity
import org.lsposed.lsprivilege.data.rootscript.PublishedArtifactAccess
import org.lsposed.lsprivilege.data.run.AndroidRunWorkspace
import org.lsposed.lsprivilege.data.run.RootArtifactStagingAdapter
import org.lsposed.lsprivilege.data.run.StagedRunInputArtifact
import org.lsposed.lsprivilege.domain.run.BackendTerminalHint
import org.lsposed.lsprivilege.domain.run.DiagnosticOutcome
import org.lsposed.lsprivilege.domain.run.ExitKind
import org.lsposed.lsprivilege.domain.run.ItemState
import org.lsposed.lsprivilege.domain.run.ResultReason
import org.lsposed.lsprivilege.domain.run.RunTerminal
import org.lsposed.lsprivilege.domain.run.StageResult
import org.lsposed.lsprivilege.domain.run.StageState
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Shared product publication, direct same-plan decode, and six-layer composition checks. */
@RunWith(RobolectricTestRunner::class)
class ProductRunPreparerTest {
    @Test
    fun preparesOnePlanAndComposesCompleteGlr1WithoutLogInference() {
        val root = Files.createTempDirectory("product-pipeline").toFile()
        val workspace = AndroidRunWorkspace(
            root = root,
            stagedInputs = root.resolve("input").apply { mkdir() },
            executables = root.resolve("executable").apply { mkdir() },
            rootScript = root.resolve("root-script").apply { mkdir() },
            pluginPackages = root.resolve("plugin").apply { mkdir() },
            persistentStateDirectory = root.resolve("state").apply { mkdir() },
            rootDevice = 1L,
            rootInode = 1L,
            rootUid = android.os.Process.myUid(),
        )
        val profile = staged(workspace.stagedInputs.resolve("profile.bin"), "profile", RunHostArtifactKind.PROFILE, "{}")
        val manager = staged(
            workspace.executables.resolve("manager.exec"),
            "root-manager-executable",
            RunHostArtifactKind.EXECUTABLE,
            "manager",
        )
        val identity = RunHostIdentity("0123456789abcdef0123456789abcdef", 1L)
        val request = RunHostRequestModel(
            runId = identity.runId,
            generation = identity.generation,
            backendKey = "fixture",
            profileArtifactId = "profile",
            payloadItems = listOf(
                RunHostPayloadItemRequest(
                    itemId = "payload-root",
                    kind = RunHostPayloadKind.ROOT_MANAGER,
                    required = true,
                    artifactId = "root-manager-executable",
                    args = listOf("late-load", "--kmi", "android13-5.15"),
                    acceptance = RunHostPayloadAcceptance.DAEMON_ACK,
                ),
            ),
            finishItems = emptyList(),
            artifacts = listOf(profile.metadata, manager.metadata),
        )
        val pipeline = ProductRunPreparer(RootArtifactStagingAdapter())
        val prepared = pipeline.prepare(workspace, identity, request, listOf(profile, manager))
        workspace.rootScript.resolve("root-result.glr1").writeText(
            "GLR1\n" +
                "run=${identity.runId}\n" +
                "generation=1\n" +
                "payload.payload-root.state=2\n" +
                "payload.payload-root.reason=0\n" +
                "payload.payload-root.exit_kind=1\n" +
                "payload.payload-root.exit_value=0\n" +
                "handoff=0\n" +
                "complete=1\n",
        )
        val decoded = prepared.resultReader.read()
        val report = RunReportComposer().compose(
            prepared.plan,
            successfulBackendFacts(),
            decoded,
        )
        assertEquals(ItemState.SUCCESS, report.payloadItems.single().state)
        assertEquals(RunTerminal.SUCCESS, report.terminal)
        assertEquals(listOf("late-load", "--kmi", "android13-5.15"), prepared.plan.payload.single().args)
    }

    @Test
    fun failedDispatchSynthesizesNotStartedAndDoesNotDecodeResult() {
        val plan = org.lsposed.lsprivilege.core.rootscript.RootScriptExecutionPlan(
            runId = "0123456789abcdef0123456789abcdef",
            generation = 1L,
            payload = listOf(
                org.lsposed.lsprivilege.core.rootscript.RootScriptPayloadExecution(
                    "payload-command",
                    org.lsposed.lsprivilege.core.rootscript.RootScriptPayloadKind.COMMAND,
                    true,
                    null,
                    listOf("id"),
                    org.lsposed.lsprivilege.core.rootscript.RootScriptPayloadAcceptance.EXIT_ZERO,
                ),
            ),
            finish = emptyList(),
        )
        val report = RunReportComposer().compose(
            plan = plan,
            backend = successfulBackendFacts().copy(
                scriptDispatch = StageResult(
                    StageState.FAILED,
                    ResultReason.PROCESS_EXIT_NONZERO,
                    ExitKind.PROCESS_EXIT,
                    22,
                ),
            ),
            decode = RootScriptDecodeOutcome.NotAttempted,
        )
        assertEquals(ItemState.NOT_RUN, report.payloadItems.single().state)
        assertEquals(RunTerminal.FAILED, report.terminal)
    }

    private fun staged(
        file: java.io.File,
        logicalId: String,
        kind: RunHostArtifactKind,
        text: String,
    ): StagedRunInputArtifact {
        file.writeText(text)
        val identity = PublishedArtifactAccess.capture(file)
        return StagedRunInputArtifact(
            metadata = RunHostArtifactRequest(logicalId, kind, identity.byteCount, identity.sha256),
            file = file,
            identity = identity,
        )
    }

    private fun successfulBackendFacts(): BackendRunFacts = BackendRunFacts(
        primitive = StageResult.SUCCESS,
        scriptDispatch = StageResult.SUCCESS,
        cleanup = StageResult.SUCCESS,
        terminalHint = BackendTerminalHint.NONE,
        diagnosticOutcome = DiagnosticOutcome.NOT_APPLICABLE,
    )
}
