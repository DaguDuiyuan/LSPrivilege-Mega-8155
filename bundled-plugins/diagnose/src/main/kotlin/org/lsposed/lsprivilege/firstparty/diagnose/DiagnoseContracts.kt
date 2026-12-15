package org.lsposed.lsprivilege.firstparty.diagnose

import org.lsposed.lsprivilege.plugin.api.ConfigurationDocument
import org.lsposed.lsprivilege.plugin.api.ResourceRef
import kotlinx.serialization.Serializable

@Serializable
data class DiagnosePlanDocument(
    val schemaRevision: Int,
    val displayName: String,
    val checkIds: List<String>,
    val notes: String,
) : ConfigurationDocument {
    companion object {
        fun defaultPlan() = DiagnosePlanDocument(1, "Default checks", listOf("app-uid", "runtime"), "")
    }
}

@Serializable
data class DiagnoseRequest(
    val plan: ResourceRef<DiagnosePlanDocument>,
    @org.lsposed.lsprivilege.plugin.api.RunDocument(fromRef = "plan") val planDocument: DiagnosePlanDocument?,
    val label: String,
    val nonce: String,
)

@Serializable
data class DiagnoseCheckResult(val id: String, val passed: Boolean, val detail: String)

@Serializable
data class DiagnoseReport(
    val label: String,
    val planRevision: Long,
    val checks: List<DiagnoseCheckResult>,
)
