package org.lsposed.lsprivilege

import androidx.lifecycle.ViewModelProvider
import org.lsposed.lsprivilege.domain.diagnostics.CreateDiagnosticReportUseCase
import androidx.compose.runtime.Composable

/** Narrow application-owned UI composition seam consumed by shared Android screens. */
interface UiCompositionOwner {
    val viewModelFactory: ViewModelProvider.Factory
    val createDiagnosticReport: CreateDiagnosticReportUseCase
    @Composable fun PluginRunPanel(onRunController: (PluginRunController) -> Unit)
}
