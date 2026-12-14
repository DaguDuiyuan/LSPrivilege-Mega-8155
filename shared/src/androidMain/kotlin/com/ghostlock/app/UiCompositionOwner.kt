package com.ghostlock.app

import androidx.lifecycle.ViewModelProvider
import com.ghostlock.app.domain.diagnostics.CreateDiagnosticReportUseCase
import com.ghostlock.app.ui.backend.BackendUiCatalog
import androidx.compose.runtime.Composable

/** Narrow application-owned UI composition seam consumed by shared Android screens. */
interface UiCompositionOwner {
    val viewModelFactory: ViewModelProvider.Factory
    val backendUiCatalog: BackendUiCatalog
    val createDiagnosticReport: CreateDiagnosticReportUseCase
    @Composable fun DiagnoseV2RunPanel(onRunController: (DiagnoseV2RunController?) -> Unit)
}

/** Host-owned Attack v2 action and phase projected into the shared RunPage button. */
data class DiagnoseV2RunController(
    val phase: DiagnoseV2RunPhase,
    val requestRun: () -> Unit,
)

enum class DiagnoseV2RunPhase { Idle, Running, Outcome, InfrastructureFailure }
