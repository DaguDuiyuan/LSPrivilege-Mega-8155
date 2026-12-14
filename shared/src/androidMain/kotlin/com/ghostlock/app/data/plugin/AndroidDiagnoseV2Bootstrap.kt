package com.ghostlock.app.data.plugin

import android.content.Context
import android.os.Build
import com.ghostlock.app.data.runhost.frozenAndroidPluginMessages
import com.ghostlock.plugin.api.v2.ExecutionDomain
import com.ghostlock.plugin.api.v2.PluginApi
import com.ghostlock.plugin.host.v2.AndroidModuleClassLoaderFactory
import com.ghostlock.plugin.host.v2.AttackRuntimeHost
import com.ghostlock.plugin.host.v2.HostCompatibility
import com.ghostlock.plugin.host.v2.PluginDataExportRequest
import com.ghostlock.plugin.host.v2.PluginDataImportRequest
import com.ghostlock.plugin.host.v2.PluginDataIo
import com.ghostlock.plugin.host.v2.PluginManager
import com.ghostlock.plugin.host.v2.PluginRuntimeBuildResult
import com.ghostlock.plugin.host.v2.PluginRuntimeEnvironment
import com.ghostlock.plugin.host.v2.PluginRuntimeSet
import com.ghostlock.plugin.host.v2.OperationBindingPlan
import com.ghostlock.plugin.host.v2.toPackageIdentity
import com.ghostlock.plugin.core.v2.ArchitectureModel
import com.ghostlock.plugin.core.v2.PlatformModel
import java.nio.file.Files
import java.nio.file.Path
import org.apache.logging.log4j.LogManager

internal sealed interface DiagnoseV2BootstrapState {
    data object Loading : DiagnoseV2BootstrapState
    data class Ready(val runtime: DiagnoseV2Runtime) : DiagnoseV2BootstrapState
    data class Failed(val reason: String) : DiagnoseV2BootstrapState
}

internal data class DiagnoseV2Runtime(
    val runtime: PluginRuntimeSet,
    val dataRuntime: com.ghostlock.plugin.host.v2.PluginDataRuntime,
    val coordinator: com.ghostlock.plugin.host.v2.PluginRunCoordinator,
    val attacks: AttackRuntimeHost,
    val binding: DiagnoseAttackBindingStore.Binding,
) : AutoCloseable {
    override fun close() {
        attacks.close()
        dataRuntime.close()
        runtime.close()
    }
}

internal class AndroidDiagnoseV2Bootstrap(
    private val context: Context,
) {
    fun open(): DiagnoseV2Runtime {
        val root = context.noBackupFilesDir.toPath().resolve("plugin-runtime-v2")
        val compatibility = HostCompatibility(
            PlatformModel.ANDROID,
            when {
                Build.SUPPORTED_ABIS.any { it == "arm64-v8a" } -> ArchitectureModel.ARM64
                Build.SUPPORTED_ABIS.any { it == "x86_64" } -> ArchitectureModel.X86_64
                Build.SUPPORTED_ABIS.any { it == "armeabi-v7a" } -> ArchitectureModel.ARMV7
                Build.SUPPORTED_ABIS.any { it == "x86" } -> ArchitectureModel.X86
                else -> error("Android runtime exposes no supported plugin architecture")
            },
            Build.VERSION.SDK_INT,
            PluginApi.MAJOR,
            PluginApi.MINOR,
        )
        val manager = PluginManager(root, compatibility)
        val archive = Files.createTempFile(context.cacheDir.toPath(), "diagnose-v2-", ".glplugin.zip")
        try {
            context.assets.open("ghostlock-plugins/diagnose.glplugin.zip").use { input ->
                Files.newOutputStream(archive).use { output -> input.copyTo(output) }
            }
            val installed = manager.installBundled(listOf(archive)).single()
            val bindingStore = DiagnoseAttackBindingStore(root.resolve("attack-bindings/default-app-uid.binding"))
            val binding = bindingStore.initializeIfAbsent(installed.identity)
            require(binding.executionDomain == ExecutionDomain.APP_UID.name &&
                binding.globallyEnabled && binding.domainEnabled) {
                "persisted Diagnose binding is disabled or outside the APP_UID domain"
            }
            val environment = PluginRuntimeEnvironment(
                frozenAndroidPluginMessages("en-US"),
                { name -> LogManager.getLogger(name) },
            )
            val build = manager.buildRuntime(
                AndroidModuleClassLoaderFactory(context.codeCacheDir.toPath().resolve("plugin-v2-dex")),
                environment,
            )
            val runtime = requireNotNull(build.runtime) {
                build.minimalHostReason ?: "Diagnose package did not activate"
            }
            try {
                require(runtime.pluginSet.plugins.any { it.installed.identity == binding.installation }) {
                    "active PluginSet differs from the persisted exact Diagnose binding"
                }
                val dataRuntime = runtime.openDataRuntime(object : PluginDataIo {
                    override suspend fun openImport(request: PluginDataImportRequest) = null
                    override suspend fun openExport(request: PluginDataExportRequest) = null
                })
                val coordinator = runtime.runCoordinator(dataRuntime, context.cacheDir.toPath().resolve("plugin-runs-v2"))
                val bindings = OperationBindingPlan(domainEnabledInstallations = setOf(binding.installation))
                val attacks = runtime.openAttackHost(
                    dataRuntime,
                    coordinator,
                    "default-app-uid",
                    ExecutionDomain.APP_UID,
                    bindings,
                )
                val exactRoot = attacks.entries().singleOrNull { it.id == binding.attackId }?.root
                    ?: error("persisted Attack root was not discovered from the loaded package")
                require(exactRoot.plugin.toPackageIdentity() == binding.installation &&
                    exactRoot.moduleId == binding.moduleId && exactRoot.extensionPointId == binding.pointId) {
                    "loaded Attack contribution differs from the persisted exact binding"
                }
                manager.markReady(runtime.pluginSet)
                return DiagnoseV2Runtime(runtime, dataRuntime, coordinator, attacks, binding)
            } catch (failure: Throwable) {
                runtime.close()
                throw failure
            }
        } finally {
            Files.deleteIfExists(archive)
        }
    }
}
