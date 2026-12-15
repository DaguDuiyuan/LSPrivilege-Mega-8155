package org.lsposed.lsprivilege.plugin.host

import org.lsposed.lsprivilege.plugin.api.ExtensionArea
import org.lsposed.lsprivilege.plugin.api.ModuleIdentity
import org.lsposed.lsprivilege.plugin.api.PluginContext
import org.lsposed.lsprivilege.plugin.api.PluginFailure
import org.lsposed.lsprivilege.plugin.api.PluginFailurePhase
import org.lsposed.lsprivilege.plugin.api.PluginIdentity
import org.lsposed.lsprivilege.plugin.api.PluginMessages
import org.lsposed.lsprivilege.plugin.api.PluginArchitecture
import org.lsposed.lsprivilege.plugin.api.PluginPlatform
import org.lsposed.lsprivilege.plugin.api.PluginRuntimeTarget
import org.lsposed.lsprivilege.plugin.api.ExactExtensionRef
import org.lsposed.lsprivilege.plugin.api.GeneratedOperationContract
import org.lsposed.lsprivilege.plugin.api.GeneratedOperationRoute
import org.lsposed.lsprivilege.plugin.api.Operations
import org.lsposed.lsprivilege.plugin.api.ResourceLibrary
import org.lsposed.lsprivilege.plugin.api.ResourceRef
import org.lsposed.lsprivilege.plugin.api.ResourceRevision
import org.lsposed.lsprivilege.plugin.api.ResourceType
import java.nio.file.Path
import org.apache.logging.log4j.Logger

data class PluginRuntimeEnvironment(
    val messages: PluginMessages,
    val loggerProvider: (String) -> Logger,
    val resourceLibraryFactory: (PluginIdentity, ModuleIdentity) -> ResourceLibrary = { _, _ ->
        throw IllegalStateException("ResourceLibrary factory is unavailable")
    },
)

internal class PluginRuntimeContextFactory(
    private val modules: Map<RuntimeModuleId, LoadedPluginModule>,
    private val environment: PluginRuntimeEnvironment,
    runIdentity: Pair<String, Long>? = null,
) : AutoCloseable {
    private val loggerScope = HostLoggerScope(runIdentity)
    lateinit var extensions: (RuntimeModuleId, OperationActivationScope) -> ExtensionArea

    fun context(
        moduleId: RuntimeModuleId,
        activation: OperationActivationScope,
    ): PluginContext {
        val loaded = requireNotNull(modules[moduleId]) { "unknown runtime module $moduleId" }
        val plugin = loaded.plugin.toApiIdentity()
        val operations = ScopedOperations(
            activation.caller,
            activation.domain,
            activation.contracts,
            activation.route,
        )
        return PluginContextImpl(
            plugin = plugin,
            module = ModuleIdentity(plugin, loaded.module.id),
            operations = operations,
            extensions = extensions(moduleId, activation),
            messages = environment.messages,
            resourceLibraryProvider = {
                environment.resourceLibraryFactory(plugin, ModuleIdentity(plugin, loaded.module.id))
            },
            loggerProvider = { name ->
                loggerScope.logger(
                    pluginId = plugin.coordinate.pluginId,
                    moduleId = loaded.module.id,
                    name = name,
                    delegate = environment.loggerProvider(name),
                )
            },
        )
    }

    override fun close() = loggerScope.close()

    internal fun logCleanupFailure(owner: String, error: Throwable) {
        runCatching {
            environment.loggerProvider("lsprivilege.plugin.host.runtime").warn(
                "runtime cleanup failed for $owner: ${error.message ?: error::class.java.name}",
            )
        }
    }

    fun failure(
        moduleId: RuntimeModuleId,
        subject: String,
        phase: PluginFailurePhase,
        error: Throwable,
    ): PluginFailure {
        val loaded = requireNotNull(modules[moduleId])
        val plugin = loaded.plugin.toApiIdentity()
        return PluginFailure(
            plugin = plugin,
            module = ModuleIdentity(plugin, loaded.module.id),
            subject = subject,
            phase = phase,
            detail = error.message ?: error::class.java.name,
            cause = error,
        )
    }
}

private data class PluginContextImpl(
    override val plugin: PluginIdentity,
    override val module: ModuleIdentity,
    override val operations: Operations,
    override val extensions: ExtensionArea,
    override val messages: PluginMessages,
    private val resourceLibraryProvider: () -> ResourceLibrary,
    private val loggerProvider: (String) -> Logger,
) : PluginContext {
    override val resourceLibrary: ResourceLibrary by lazy(resourceLibraryProvider)

    override fun logger(name: String): Logger {
        require(name.isNotBlank()) { "logger name must not be blank" }
        return loggerProvider(name)
    }
}

internal data class OperationActivationScope(
    val caller: ExactExtensionRef,
    val domain: OperationActivationDomain,
    val contracts: Collection<GeneratedOperationContract<*>>,
    val route: GeneratedOperationRoute,
    val bindingPlan: OperationBindingPlan = OperationBindingPlan.EMPTY,
)

internal fun InstalledPluginPackage.toApiIdentity(): PluginIdentity = identity.toApiIdentity()

internal fun PluginPackageIdentity.toApiIdentity(): PluginIdentity = PluginIdentity(
    coordinate = coordinate,
    versionCode = versionCode,
    target = PluginRuntimeTarget(
        platform = PluginPlatform.valueOf(target.platform.name),
        architecture = PluginArchitecture.valueOf(target.architecture.name),
        minimumPlatformVersion = target.minimumPlatformVersion,
    ),
)
