package com.ghostlock.plugin.host.v2

import com.ghostlock.plugin.api.v2.ExtensionArea
import com.ghostlock.plugin.api.v2.ModuleIdentity
import com.ghostlock.plugin.api.v2.PluginContext
import com.ghostlock.plugin.api.v2.PluginFailure
import com.ghostlock.plugin.api.v2.PluginFailurePhase
import com.ghostlock.plugin.api.v2.PluginIdentity
import com.ghostlock.plugin.api.v2.PluginMessages
import com.ghostlock.plugin.api.v2.PluginArchitecture
import com.ghostlock.plugin.api.v2.PluginPlatform
import com.ghostlock.plugin.api.v2.PluginRuntimeTarget
import com.ghostlock.plugin.api.v2.ExactExtensionRef
import com.ghostlock.plugin.api.v2.GeneratedOperationContract
import com.ghostlock.plugin.api.v2.GeneratedOperationRoute
import com.ghostlock.plugin.api.v2.Operations
import org.apache.logging.log4j.Logger

data class PluginRuntimeEnvironment(
    val messages: PluginMessages,
    val loggerProvider: (String) -> Logger,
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
            loggerProvider = { name ->
                loggerScope.logger(
                    pluginId = plugin.id,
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
            environment.loggerProvider("ghostlock.plugin.host.runtime").warn(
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
    private val loggerProvider: (String) -> Logger,
) : PluginContext {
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
    id = pluginId,
    versionCode = versionCode,
    target = PluginRuntimeTarget(
        platform = PluginPlatform.valueOf(target.platform.name),
        architecture = PluginArchitecture.valueOf(target.architecture.name),
        minimumPlatformVersion = target.minimumPlatformVersion,
    ),
)
