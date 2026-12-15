package com.ghostlock.app

import android.app.Application
import android.content.Context
import androidx.lifecycle.ViewModelProvider
import com.ghostlock.app.data.device.AndroidDeviceStatusAdapter
import com.ghostlock.app.data.diagnostics.AndroidDiagnosticReportBuilder
import com.ghostlock.app.data.logging.AndroidLogProducts
import com.ghostlock.app.data.finish.DataStoreFinishRepository
import com.ghostlock.app.data.payload.DataStorePayloadRepository
import com.ghostlock.app.data.plugin.AndroidPluginHostBootstrap
import com.ghostlock.app.data.plugin.PluginHostBootstrapState
import com.ghostlock.app.data.plugin.PluginAttackSelectionUiState
import com.ghostlock.app.data.privilege.AndroidPrivilegeAdapter
import com.ghostlock.app.data.rootscript.PreviewRootScriptPublisher
import com.ghostlock.app.data.rootscript.RootScriptArtifactPublisher
import com.ghostlock.app.data.settings.DataStoreAppSelectionRepository
import com.ghostlock.app.data.settings.DataStoreOperationalPreferencesRepository
import com.ghostlock.app.data.settings.DataStoreUiPreferencesRepository
import com.ghostlock.app.data.update.DisabledAppUpdateAdapter
import com.ghostlock.app.domain.device.ReadDeviceStatusUseCase
import com.ghostlock.app.domain.diagnostics.CreateDiagnosticReportUseCase
import com.ghostlock.app.domain.finish.ReadFinishSettingsUseCase
import com.ghostlock.app.domain.finish.SaveFinishSettingsUseCase
import com.ghostlock.app.domain.payload.ReadPayloadEditorUseCase
import com.ghostlock.app.domain.payload.SavePayloadEditorUseCase
import com.ghostlock.app.domain.run.PreviewRootScriptUseCase
import com.ghostlock.logging.runtime.Log4jRuntime
import com.ghostlock.app.domain.privilege.ObservePrivilegeUseCase
import com.ghostlock.app.domain.privilege.RefreshPrivilegeUseCase
import com.ghostlock.app.domain.privilege.SelectPrivilegeExecutorUseCase
import com.ghostlock.app.domain.settings.ObserveUiPreferencesUseCase
import com.ghostlock.app.domain.settings.ImportTerminalFontUseCase
import com.ghostlock.app.domain.settings.ObserveOperationalPreferencesUseCase
import com.ghostlock.app.domain.settings.SaveUiPreferencesUseCase
import com.ghostlock.app.domain.settings.SaveOperationalPreferencesUseCase
import com.ghostlock.app.domain.settings.SelectLogExportDirectoryUseCase
import com.ghostlock.app.domain.settings.SetNavigationRailExpandedUseCase
import com.ghostlock.app.domain.update.CheckAppUpdateUseCase
import com.ghostlock.plugin.api.v2.ExactExtensionRef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.res.stringResource
import com.ghostlock.shared.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Application-scoped composition root for Clean Architecture adapters and use cases.
 *
 * @param context Application context used to construct Android data adapters once.
 * @property viewModelFactory Factory that injects the settings and device-domain use cases.
 * @note Physical adapter lifetime equals the application process; presentation never constructs it directly.
 * The configured Log4j2 runtime owns Host log processing; execution and source owners retain their own facts.
 */
class AppContainer(
    context: Context,
    private val buildInfo: AppBuildInfo,
) {
    internal val pluginHostState = MutableStateFlow<PluginHostBootstrapState>(PluginHostBootstrapState.Loading)
    private val applicationContext = context.applicationContext
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pluginHostBootstrap = AndroidPluginHostBootstrap(applicationContext)
    private val logProducts = AndroidLogProducts.forApplication(applicationContext)
    init {
        check(Application.getProcessName() == applicationContext.packageName) {
            "AppContainer is restricted to the main application process"
        }
        Log4jRuntime.start(logProducts.appenders())
    }
    private val appSelectionRepository = DataStoreAppSelectionRepository.create(
        applicationContext,
        applicationScope,
    )

    @Composable
    fun PluginRunPanel(onRunController: (PluginRunController) -> Unit) {
        val state by pluginHostState.collectAsStateWithLifecycle()
        when (val current = state) {
            PluginHostBootstrapState.Loading -> {
                SideEffect { onRunController(PluginRunController(PluginRunReadiness.Loading, PluginRunPhase.Idle)) }
                Text("Loading plugins…")
            }
            is PluginHostBootstrapState.Unavailable -> {
                SideEffect {
                    onRunController(PluginRunController(PluginRunReadiness.Unavailable, PluginRunPhase.Idle, current.reason))
                }
                Text("Plugin host unavailable: ${current.reason}")
            }
            is PluginHostBootstrapState.NoAttackSelected -> {
                val selection = PluginAttackSelectionUiState(current.runtime.attacks.entries())
                SideEffect {
                    onRunController(PluginRunController(PluginRunReadiness.NoAttackSelected, PluginRunPhase.Idle))
                }
                Column {
                    Text(stringResource(R.string.run_attack_select))
                    if (selection.isEmpty) {
                        Text(stringResource(R.string.run_attack_none_available))
                    } else {
                        selection.entries.forEach { entry ->
                            TextButton(onClick = {
                                selectAttack(current.runtime, selection.requireCandidate(entry.exactRef).exactRef)
                            }) {
                                Text(selection.label(entry))
                            }
                        }
                    }
                }
            }
            is PluginHostBootstrapState.Ready -> {
                var generation by remember(current.runtime) { mutableIntStateOf(0) }
                val handle = remember(current.runtime, generation) {
                    current.runtime.attacks.open(requireNotNull(current.runtime.activation).attack)
                }
                DisposableEffect(handle) { onDispose(handle::close) }
                var phase by remember(handle) {
                    mutableStateOf(PluginRunPhase.Idle)
                }
                val outcome = handle.outcomeState.value
                val infrastructureFailure = handle.infrastructureFailureState.value
                val inputFailure = handle.inputFailureState.value
                androidx.compose.runtime.LaunchedEffect(handle, outcome, infrastructureFailure, inputFailure) {
                    when {
                        outcome != null -> phase = PluginRunPhase.Outcome
                        infrastructureFailure != null || inputFailure != null ->
                            phase = PluginRunPhase.InfrastructureFailure
                    }
                }
                val requestRun = remember(handle) {
                    {
                        phase = PluginRunPhase.Running
                        handle.requestRun()
                    }
                }
                SideEffect {
                    onRunController(PluginRunController(PluginRunReadiness.Ready, phase, requestRun = requestRun))
                }
                Column {
                    Text("Plugin attack · APP UID")
                    handle.Preparation()
                }
                if (phase == PluginRunPhase.Running ||
                    phase == PluginRunPhase.Outcome ||
                    phase == PluginRunPhase.InfrastructureFailure
                ) {
                    val canReturn = phase != PluginRunPhase.Running
                    AlertDialog(
                        onDismissRequest = {
                            if (canReturn) generation++
                        },
                        title = { Text("Plugin attack") },
                        text = {
                            Column {
                                handle.Runtime()
                                if (infrastructureFailure != null) {
                                    Text("Infrastructure failure: ${infrastructureFailure.message}")
                                }
                                if (inputFailure != null) Text("Input failure: ${inputFailure.message}")
                            }
                        },
                        confirmButton = {
                            if (canReturn) TextButton(onClick = { generation++ }) {
                                Text("Return to preparation")
                            }
                        },
                    )
                }
            }
        }
    }
    init {
        applicationScope.launch {
            pluginHostState.value = try {
                pluginHostBootstrap.open()
            } catch (failure: Throwable) {
                PluginHostBootstrapState.Unavailable(failure.message ?: failure.javaClass.simpleName)
            }
        }
    }

    private fun selectAttack(runtime: com.ghostlock.app.data.plugin.PluginHostRuntime, exactRef: ExactExtensionRef) {
        val current = pluginHostState.value as? PluginHostBootstrapState.NoAttackSelected ?: return
        if (current.runtime !== runtime) return
        val candidate = PluginAttackSelectionUiState(runtime.attacks.entries()).requireCandidate(exactRef)
        pluginHostState.value = PluginHostBootstrapState.Loading
        applicationScope.launch {
            pluginHostState.value = try {
                pluginHostBootstrap.selectAttack(runtime, candidate.exactRef)
            } catch (failure: Throwable) {
                PluginHostBootstrapState.Unavailable(failure.message ?: failure.javaClass.simpleName)
            }
        }
    }
    private val uiPreferencesRepository = DataStoreUiPreferencesRepository.create(
        applicationContext,
        applicationScope,
    )
    private val operationalPreferencesAdapter = DataStoreOperationalPreferencesRepository.create(
        applicationContext,
        applicationScope,
    )
    private val observeUiPreferences = ObserveUiPreferencesUseCase(uiPreferencesRepository)
    private val observeOperationalPreferences = ObserveOperationalPreferencesUseCase(
        operationalPreferencesAdapter,
    )
    private val saveUiPreferences = SaveUiPreferencesUseCase(uiPreferencesRepository)
    private val saveOperationalPreferences = SaveOperationalPreferencesUseCase(
        operationalPreferencesAdapter,
    )
    private val importTerminalFont = ImportTerminalFontUseCase(operationalPreferencesAdapter)
    private val selectLogExportDirectory = SelectLogExportDirectoryUseCase(
        operationalPreferencesAdapter,
    )
    private val setNavigationRailExpanded = SetNavigationRailExpandedUseCase(uiPreferencesRepository)
    private val privilegeAdapter = AndroidPrivilegeAdapter(applicationContext, appSelectionRepository)
    private val observePrivilege = ObservePrivilegeUseCase(privilegeAdapter)
    private val refreshPrivilege = RefreshPrivilegeUseCase(privilegeAdapter)
    private val selectPrivilegeExecutor = SelectPrivilegeExecutorUseCase(privilegeAdapter)
    private val deviceStatusAdapter = AndroidDeviceStatusAdapter()
    private val readDeviceStatus = ReadDeviceStatusUseCase(deviceStatusAdapter)
    private val checkAppUpdate = CheckAppUpdateUseCase(DisabledAppUpdateAdapter())
    private val payloadRepository = DataStorePayloadRepository.create(applicationContext, applicationScope)
    private val finishRepository = DataStoreFinishRepository.create(applicationContext, applicationScope)
    private val diagnosticReportAdapter = AndroidDiagnosticReportBuilder(
        context = context,
        buildInfo = buildInfo,
        runState = { logProducts.projection.state.value },
        runLog = logProducts::latestPrivatePrefix,
    )
    private val readFinishSettings = ReadFinishSettingsUseCase(finishRepository)
    private val saveFinishSettings = SaveFinishSettingsUseCase(finishRepository)
    private val readPayloadEditor = ReadPayloadEditorUseCase(payloadRepository)
    private val savePayloadEditor = SavePayloadEditorUseCase(payloadRepository)

    /** Application diagnostic report command used by presentation save/share actions. */
    val createDiagnosticReport = CreateDiagnosticReportUseCase(diagnosticReportAdapter)

    private val initialization = applicationScope.async(start = CoroutineStart.LAZY) {
        uiPreferencesRepository.awaitInitial()
        operationalPreferencesAdapter.awaitInitial()
        appSelectionRepository.awaitInitial()
        privilegeAdapter.refresh()
    }

    /** Waits the sole application-scoped initialization task without duplicating it across Activities. */
    suspend fun initialize() = initialization.await()

    val viewModelFactory: ViewModelProvider.Factory = AppViewModelFactory(
        observeUiPreferences = observeUiPreferences,
        observeOperationalPreferences = observeOperationalPreferences,
        saveUiPreferences = saveUiPreferences,
        saveOperationalPreferences = saveOperationalPreferences,
        importTerminalFont = importTerminalFont,
        selectLogExportDirectory = selectLogExportDirectory,
        setNavigationRailExpanded = setNavigationRailExpanded,
        readDeviceStatus = readDeviceStatus,
        checkAppUpdate = checkAppUpdate,
        observePrivilege = observePrivilege,
        refreshPrivilege = refreshPrivilege,
        selectPrivilegeExecutor = selectPrivilegeExecutor,
        readFinishSettings = readFinishSettings,
        saveFinishSettings = saveFinishSettings,
        readPayloadEditor = readPayloadEditor,
        savePayloadEditor = savePayloadEditor,
        previewRootScript = PreviewRootScriptUseCase(
            previewPort = PreviewRootScriptPublisher(
                previewRoot = java.io.File(applicationContext.filesDir, "root-script-preview"),
                publisher = RootScriptArtifactPublisher(com.ghostlock.app.core.rootscript.RootScriptRenderer()),
            ),
        ),
        appVersionName = buildInfo.versionName,
        appVersionCode = buildInfo.versionCode,
        isPrBuild = buildInfo.isPrBuild,
    )
}
