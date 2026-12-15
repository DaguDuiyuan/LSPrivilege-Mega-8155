package org.lsposed.lsprivilege.firstparty.diagnose

import org.lsposed.lsprivilege.plugin.api.v2.Contribution
import org.lsposed.lsprivilege.plugin.api.v2.ExecutionDomain
import org.lsposed.lsprivilege.plugin.api.v2.Operation
import org.lsposed.lsprivilege.plugin.api.v2.OperationOutcome
import org.lsposed.lsprivilege.plugin.api.v2.ExternalEffectState

@Operation(id = "diagnose.run.v1", domains = [ExecutionDomain.APP_UID])
interface DiagnoseOperation {
    suspend fun run(request: DiagnoseRequestV1): OperationOutcome<DiagnoseReportV1>
}

@Contribution
class DiagnoseOperationImpl : DiagnoseOperation {
    override suspend fun run(request: DiagnoseRequestV1): OperationOutcome<DiagnoseReportV1> =
        OperationOutcome.Completed(
            DiagnoseReportV1(
                label = request.label,
                planRevision = request.plan.revision,
                checks = listOf(
                    DiagnoseCheckResult("app-uid", true, "Executed by the unprivileged app process"),
                    DiagnoseCheckResult("request", request.nonce.isNotBlank(), "Request transport completed"),
                    DiagnoseCheckResult("plan", request.planDocument?.checkIds?.isNotEmpty() == true,
                        request.planDocument?.displayName ?: "Plan snapshot was unavailable"),
                ),
            ),
            ExternalEffectState.NONE,
        )
}
