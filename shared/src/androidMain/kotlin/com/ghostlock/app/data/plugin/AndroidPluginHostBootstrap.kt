package com.ghostlock.app.data.plugin

import android.content.Context
import android.os.Build
import com.ghostlock.app.data.runhost.frozenAndroidPluginMessages
import com.ghostlock.plugin.api.v2.ExecutionDomain
import com.ghostlock.plugin.api.v2.ExactExtensionRef
import com.ghostlock.plugin.api.v2.PluginApi
import com.ghostlock.plugin.host.v2.AndroidModuleClassLoaderFactory
import com.ghostlock.plugin.host.v2.AttackRuntimeHost
import com.ghostlock.plugin.host.v2.HostCompatibility
import com.ghostlock.plugin.host.v2.PluginActivationRecord
import com.ghostlock.plugin.host.v2.PluginActivationStore
import com.ghostlock.plugin.host.v2.PluginDataExportRequest
import com.ghostlock.plugin.host.v2.PluginDataImportRequest
import com.ghostlock.plugin.host.v2.PluginDataIo
import com.ghostlock.plugin.host.v2.PluginDataRuntime
import com.ghostlock.plugin.host.v2.PluginManager
import com.ghostlock.plugin.host.v2.PluginRunCoordinator
import com.ghostlock.plugin.host.v2.PluginRuntimeEnvironment
import com.ghostlock.plugin.host.v2.PluginRuntimeSet
import com.ghostlock.plugin.host.v2.OperationBindingPlan
import com.ghostlock.plugin.host.v2.BundledPluginArchiveIndex
import com.ghostlock.plugin.host.v2.requireAvailableAttack
import com.ghostlock.plugin.core.v2.ArchitectureModel
import com.ghostlock.plugin.core.v2.PlatformModel
import java.nio.file.Files
import java.nio.file.Path
import org.apache.logging.log4j.LogManager

internal sealed interface PluginHostBootstrapState {
    data object Loading : PluginHostBootstrapState
    data class NoAttackSelected(val runtime: PluginHostRuntime) : PluginHostBootstrapState
    data class Ready(val runtime: PluginHostRuntime) : PluginHostBootstrapState
    data class Unavailable(val reason: String) : PluginHostBootstrapState
}

internal data class PluginHostRuntime(
    val runtime: PluginRuntimeSet,
    val dataRuntime: PluginDataRuntime,
    val coordinator: PluginRunCoordinator,
    val attacks: AttackRuntimeHost,
    val activation: PluginActivationRecord?,
) : AutoCloseable {
    override fun close() {
        attacks.close()
        dataRuntime.close()
        runtime.close()
    }
}

internal class AndroidPluginHostBootstrap(
    private val context: Context,
) {
    private val activationStore = PluginActivationStore(runtimeRoot())

    fun selectAttack(runtime: PluginHostRuntime, exactRef: ExactExtensionRef): PluginHostBootstrapState {
        val hostDomainId = "default-app-uid"
        val executionDomain = ExecutionDomain.APP_UID
        try {
            val activation = runtime.attacks.defaultActivationRecord(exactRef, hostDomainId, executionDomain)
            activationStore.write(activation)
        } catch (failure: Throwable) {
            runCatching { runtime.close() }.onFailure(failure::addSuppressed)
            throw failure
        }
        runtime.close()
        return open()
    }

    fun open(): PluginHostBootstrapState {
        val root = runtimeRoot()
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
        val archivePaths = BundledPluginArchiveIndex.parse(
            context.assets.open("ghostlock-plugins/index.json").bufferedReader().use { it.readText() },
        )
        val archiveDirectory = context.cacheDir.toPath().resolve("plugin-bundle-imports")
        Files.createDirectories(archiveDirectory)
        val archives = mutableListOf<Path>()
        try {
            archivePaths.forEachIndexed { index, assetPath ->
                val destination = Files.createTempFile(archiveDirectory, "bundle-$index-", ".glplugin.zip")
                try {
                    context.assets.open(assetPath).use { input ->
                        Files.newOutputStream(destination).use(input::copyTo)
                    }
                    archives.add(destination)
                } catch (failure: Throwable) {
                    Files.deleteIfExists(destination)
                    throw failure
                }
            }
            manager.installBundled(archives)
            val environment = PluginRuntimeEnvironment(
                frozenAndroidPluginMessages("en-US"),
                { name -> LogManager.getLogger(name) },
            )
            val build = manager.buildRuntime(
                AndroidModuleClassLoaderFactory(context.codeCacheDir.toPath().resolve("plugin-v2-dex")),
                environment,
            )
            val runtime = requireNotNull(build.runtime) {
                build.minimalHostReason ?: "No compatible enabled plugin runtime is available"
            }
            var dataRuntime: PluginDataRuntime? = null
            var attacks: AttackRuntimeHost? = null
            try {
                dataRuntime = runtime.openDataRuntime(object : PluginDataIo {
                    override suspend fun openImport(request: PluginDataImportRequest) = null
                    override suspend fun openExport(request: PluginDataExportRequest) = null
                })
                val coordinator = runtime.runCoordinator(dataRuntime, context.cacheDir.toPath().resolve("plugin-runs-v2"))
                val hostDomainId = "default-app-uid"
                val executionDomain = ExecutionDomain.APP_UID
                val enabled = runtime.pluginSet.plugins.mapTo(linkedSetOf()) { it.installed.identity }
                val discoveryPlan = OperationBindingPlan(domainEnabledInstallations = enabled)
                attacks = runtime.openAttackHost(
                    dataRuntime,
                    coordinator,
                    hostDomainId,
                    executionDomain,
                    discoveryPlan,
                )
                val activation = activationStore.read(hostDomainId)
                if (activation == null) {
                    manager.markReady(runtime.pluginSet)
                    val opened = PluginHostRuntime(runtime, dataRuntime, coordinator, attacks, null)
                    dataRuntime = null
                    attacks = null
                    return PluginHostBootstrapState.NoAttackSelected(opened)
                }
                require(activation.hostDomainId == hostDomainId && activation.executionDomain == executionDomain) {
                    "saved activation belongs to another Host execution domain"
                }
                require(activation.domainEnabledInstallations.all { identity -> enabled.contains(identity) }) {
                    "saved activation references a missing or inactive exact plugin installation"
                }
                activation.requireAvailableAttack(attacks.entries().map { it.exactRef })
                attacks.close()
                attacks = runtime.openAttackHost(
                    dataRuntime,
                    coordinator,
                    hostDomainId,
                    executionDomain,
                    activation.bindingPlan(),
                )
                attacks.open(activation.attack).close()
                manager.markReady(runtime.pluginSet)
                val opened = PluginHostRuntime(runtime, dataRuntime, coordinator, attacks, activation)
                dataRuntime = null
                attacks = null
                return PluginHostBootstrapState.Ready(opened)
            } catch (failure: Throwable) {
                runCatching { attacks?.close() }.onFailure(failure::addSuppressed)
                runCatching { dataRuntime?.close() }.onFailure(failure::addSuppressed)
                runtime.close()
                throw failure
            }
        } finally {
            archives.forEach(Files::deleteIfExists)
        }
    }

    private fun runtimeRoot(): Path = context.noBackupFilesDir.toPath().resolve("plugin-runtime-v2")
}
