package com.ghostlock.firstparty.diagnose

import com.ghostlock.plugin.api.v2.Contribution
import com.ghostlock.plugin.api.v2.ExecutionDomain
import com.ghostlock.plugin.api.v2.Operation
import com.ghostlock.plugin.api.v2.OperationOutcome
import com.ghostlock.plugin.api.v2.ExternalEffectState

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
