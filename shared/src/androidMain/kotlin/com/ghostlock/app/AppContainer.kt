package com.ghostlock.app

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Process
import android.system.Os
import androidx.lifecycle.ViewModelProvider
import com.ghostlock.shared.R
import com.ghostlock.app.composition.plugin.PluginCatalogCoordinator
import com.ghostlock.app.core.plugin.PluginCatalogState
import com.ghostlock.app.core.run.RunSessionCoordinator
import com.ghostlock.app.core.log.RunSessionProjection
import com.ghostlock.app.data.backend.BackendSelectionAdapter
import com.ghostlock.app.data.backend.BackendSessionStore
import com.ghostlock.app.data.device.AndroidDeviceStatusAdapter
import com.ghostlock.app.data.diagnostics.AndroidDiagnosticReportBuilder
import com.ghostlock.app.data.logging.AndroidLogProducts
import com.ghostlock.app.data.finish.DataStoreFinishRepository
import com.ghostlock.app.data.payload.DataStorePayloadRepository
import com.ghostlock.app.data.plugin.AndroidBuiltinPluginAssets
import com.ghostlock.app.data.plugin.AndroidPluginHostBootstrap
import com.ghostlock.app.data.plugin.PluginHostBootstrapState
import com.ghostlock.app.data.plugin.AndroidPluginCatalogStore
import com.ghostlock.app.data.plugin.BuiltinPluginSeeder
import com.ghostlock.app.data.plugin.PluginObjectSource
import com.ghostlock.app.data.privilege.AndroidPrivilegeAdapter
import com.ghostlock.app.data.rootscript.PreviewRootScriptPublisher
import com.ghostlock.app.data.rootscript.RootScriptArtifactPublisher
import com.ghostlock.app.data.run.AndroidRunInputFreezer
import com.ghostlock.app.data.run.AndroidRunPresentationAdapter
import com.ghostlock.app.data.run.RootManagerArtifactResolver
import com.ghostlock.app.data.settings.DataStoreAppSelectionRepository
import com.ghostlock.app.data.settings.DataStoreOperationalPreferencesRepository
import com.ghostlock.app.data.settings.DataStoreUiPreferencesRepository
import com.ghostlock.app.data.update.DisabledAppUpdateAdapter
import com.ghostlock.app.domain.backend.SelectBackendUseCase
import com.ghostlock.app.domain.backend.BackendAvailability
import com.ghostlock.app.domain.run.RunBackendUseCase
import com.ghostlock.app.domain.device.ReadDeviceStatusUseCase
import com.ghostlock.app.domain.diagnostics.CreateDiagnosticReportUseCase
import com.ghostlock.app.domain.finish.ReadFinishSettingsUseCase
import com.ghostlock.app.domain.finish.SaveFinishSettingsUseCase
import com.ghostlock.app.domain.payload.ReadPayloadEditorUseCase
import com.ghostlock.app.domain.payload.SavePayloadEditorUseCase
import com.ghostlock.app.domain.run.PreviewRootScriptUseCase
import com.ghostlock.logging.runtime.Log4jRuntime
import com.ghostlock.app.core.rootscript.RootScriptRenderer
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
import com.ghostlock.app.ui.backend.BackendUiCatalog
import com.ghostlock.app.ui.backend.BackendPresentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle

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
    private val runDispatchFactory: (AndroidRunInputFreezer) -> com.ghostlock.app.core.run.RunDispatchPort,
) {
    internal val pluginHostState = MutableStateFlow<PluginHostBootstrapState>(PluginHostBootstrapState.Loading)
    private val applicationContext = context.applicationContext
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val logProducts = AndroidLogProducts.forApplication(applicationContext)
    private val robolectricHost = Build.FINGERPRINT == "robolectric"
    init {
        check(Application.getProcessName() == applicationContext.packageName) {
            "AppContainer is restricted to the main application process"
        }
        Log4jRuntime.start(logProducts.appenders())
    }
    private val pluginCatalogStore = AndroidPluginCatalogStore(
        java.io.File(applicationContext.noBackupFilesDir, "plugin-catalog"),
    )
    private val pluginCatalogCoordinator = PluginCatalogCoordinator(
        BuiltinPluginSeeder(
            assets = AndroidBuiltinPluginAssets(applicationContext.assets),
            store = pluginCatalogStore,
            apkVersionCode = buildInfo.versionCode,
        ),
        sdkInt = Build.VERSION.SDK_INT,
        processIs64Bit = if (robolectricHost) true else Process.is64Bit(),
        machine = if (robolectricHost) "aarch64" else requireNotNull(Os.uname()).machine,
    )
    private val pluginObjectSource = PluginObjectSource(pluginCatalogStore)
    private val backendPresentationRegistry = BackendPresentationRegistry.builtin()
    private val appSelectionRepository = DataStoreAppSelectionRepository.create(
        applicationContext,
        applicationScope,
    )
    private val backendSessionStore = BackendSessionStore(appSelectionRepository)
    private val backendAvailability: (String) -> BackendAvailability? = { key ->
        pluginCatalogCoordinator.readyBackendView()?.resolve(key)?.availability
    }
    /** Sole UI-owned projection of the terminal authenticated plugin catalog generation. */
    val backendUiCatalog = BackendUiCatalog(
        entries = {
            pluginCatalogCoordinator.readyBackendView()
                ?.let(backendPresentationRegistry::entries)
                .orEmpty()
        },
        selectedKey = { backendSessionStore.selectedKey },
        catalogFailureReason = {
            (pluginCatalogCoordinator.state.value as? PluginCatalogState.Failed)?.reason
        },
        availability = backendAvailability,
        text = applicationContext::getString,
        catalogFailureText = { reason ->
            applicationContext.getString(R.string.backend_catalog_failed, reason)
        },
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
                SideEffect {
                    onRunController(PluginRunController(PluginRunReadiness.NoAttackSelected, PluginRunPhase.Idle))
                }
                Text("No attack selected")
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
                AndroidPluginHostBootstrap(applicationContext).open()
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
    private val selectBackend = SelectBackendUseCase(
        BackendSelectionAdapter(pluginCatalogCoordinator::readyBackendView, backendSessionStore),
    )
    private val payloadRepository = DataStorePayloadRepository.create(applicationContext, applicationScope)
    private val finishRepository = DataStoreFinishRepository.create(applicationContext, applicationScope)
    private val rootManagerArtifactResolver = RootManagerArtifactResolver(context)
    private val runInputFreezer = AndroidRunInputFreezer(
        context = context,
        rootManagerResolver = rootManagerArtifactResolver,
        openPluginObject = pluginObjectSource::open,
    )
    private val runPresentation = AndroidRunPresentationAdapter(
        context = context,
        fileProviderAuthority = buildInfo.fileProviderAuthority,
        logProducts = logProducts,
    )
    private val runDispatch = runDispatchFactory(runInputFreezer)
    private val runSession = RunSessionCoordinator(
        catalogView = pluginCatalogCoordinator::readyBackendView,
        availability = backendAvailability,
        backendLabel = { key ->
            backendUiCatalog.entry(key)?.let(backendUiCatalog::displayName)
        },
        selectedKey = { backendSessionStore.selectedKey },
        logProjection = logProducts.projection,
        dispatch = runDispatch,
        logSessionFactory = logProducts,
        presentation = runPresentation,
        operationalPreferencesPort = operationalPreferencesAdapter,
        payloadRepository = payloadRepository,
        finishRepository = finishRepository,
        applicationScope = applicationScope,
        observePrivilege = observePrivilege,
    )
    private val runBackend = RunBackendUseCase(
        port = runSession,
        presentation = runPresentation,
    )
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
    private val previewRootScript = PreviewRootScriptUseCase(
        previewPort = PreviewRootScriptPublisher(
            previewRoot = java.io.File(applicationContext.filesDir, "root-script-preview"),
            publisher = RootScriptArtifactPublisher(RootScriptRenderer()),
        ),
    )

    /** Application diagnostic report command used by presentation save/share actions. */
    val createDiagnosticReport = CreateDiagnosticReportUseCase(diagnosticReportAdapter)

    private val initialization = applicationScope.async(start = CoroutineStart.LAZY) {
        val catalogState = pluginCatalogCoordinator.initialize()
        uiPreferencesRepository.awaitInitial()
        operationalPreferencesAdapter.awaitInitial()
        appSelectionRepository.awaitInitial()
        when (catalogState) {
            is PluginCatalogState.Ready -> {
                val view = requireNotNull(pluginCatalogCoordinator.readyBackendView())
                backendSessionStore.restore(
                    specs = view.descriptors,
                    defaultBackendKey = pluginCatalogCoordinator.readyDefaultBackendKey().orEmpty(),
                    compatibleBackendKeys = view.projections
                        .filter { it.availability.isReady }
                        .mapTo(mutableSetOf()) { it.descriptor.key },
                )
            }
            is PluginCatalogState.Failed -> backendSessionStore.clearProcessSelection()
            PluginCatalogState.Initializing -> error("plugin catalog initialization did not terminate")
        }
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
        backendUiCatalog = backendUiCatalog,
        selectBackend = selectBackend,
        checkAppUpdate = checkAppUpdate,
        observePrivilege = observePrivilege,
        refreshPrivilege = refreshPrivilege,
        selectPrivilegeExecutor = selectPrivilegeExecutor,
        readFinishSettings = readFinishSettings,
        saveFinishSettings = saveFinishSettings,
        readPayloadEditor = readPayloadEditor,
        savePayloadEditor = savePayloadEditor,
        previewRootScript = previewRootScript,
        runBackend = runBackend,
        appVersionName = buildInfo.versionName,
        appVersionCode = buildInfo.versionCode,
        isPrBuild = buildInfo.isPrBuild,
    )
}
