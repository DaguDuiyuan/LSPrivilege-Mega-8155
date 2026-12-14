package com.ghostlock.app

import android.app.Application
import com.ghostlock.app.core.run.RunDispatchPort
import com.ghostlock.app.data.run.AndroidRunInputFreezer
import com.ghostlock.app.data.runhost.client.AndroidRunHostDispatchAdapter
import com.ghostlock.app.data.runhost.client.AppRunHostClient
import com.ghostlock.app.data.runhost.client.ShizukuRunHostClient
import com.ghostlock.app.ui.backend.BackendUiCatalog
import androidx.lifecycle.ViewModelProvider
import com.ghostlock.app.domain.diagnostics.CreateDiagnosticReportUseCase
import androidx.compose.runtime.Composable

/** Android process entry that creates the sole UI composition root only in the package main process. */
class GhostLockApp : Application(), UiCompositionOwner {
    private var mainContainer: AppContainer? = null

    /** Main-process application composition root; secondary-process access fails closed. */
    val container: AppContainer
        get() = checkNotNull(mainContainer) { "UI container is unavailable in this process" }

    val buildInfo = AppBuildInfo(
        applicationId = BuildConfig.APPLICATION_ID,
        versionName = BuildConfig.VERSION_NAME,
        versionCode = BuildConfig.VERSION_CODE.toLong(),
        isPrBuild = BuildConfig.IS_PR_BUILD,
        fileProviderAuthority = "${BuildConfig.APPLICATION_ID}.ghostlock.fileprovider",
    )

    override val viewModelFactory: ViewModelProvider.Factory get() = container.viewModelFactory
    override val backendUiCatalog: BackendUiCatalog get() = container.backendUiCatalog
    override val createDiagnosticReport: CreateDiagnosticReportUseCase get() = container.createDiagnosticReport
    @Composable override fun PluginRunPanel(onRunController: (PluginRunController) -> Unit) =
        container.PluginRunPanel(onRunController)

    /** True only when this process owns the UI DataStores and composition root. */
    val hasUiContainer: Boolean
        get() = mainContainer != null

    override fun onCreate() {
        super.onCreate()
        if (isMainApplicationProcess(Application.getProcessName(), packageName)) {
            mainContainer = AppContainer(
                context = this,
                buildInfo = buildInfo,
                runDispatchFactory = { freezer: AndroidRunInputFreezer ->
                    AndroidRunHostDispatchAdapter(
                        freezer = freezer,
                        appClient = AppRunHostClient(this),
                        shizukuClient = ShizukuRunHostClient(this, buildInfo.versionCode),
                    )
                },
            )
        }
    }

    companion object {
        /** @return True only for the exact package process, never `:flowhost` or another suffix. */
        fun isMainApplicationProcess(processName: String?, packageName: String): Boolean =
            processName == packageName
    }
}
