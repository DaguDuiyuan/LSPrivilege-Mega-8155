package org.lsposed.lsprivilege.plugin.host.v2

import org.lsposed.lsprivilege.plugin.ui.v2.PluginNavigation
import java.nio.file.Path

class PluginRuntimeSet private constructor(
    val pluginSet: PluginSet,
    val modules: PluginModuleRuntime,
    val extensions: PluginExtensionRuntime,
    val operations: OperationRuntimeAdmission,
    private val contexts: PluginRuntimeContextFactory,
    private val dataRoot: Path,
    private val classLoaders: ModuleClassLoaderFactory,
    private val environment: PluginRuntimeEnvironment,
    private val hostApiMajor: Int,
    private val hostApiMinor: Int,
) : AutoCloseable {
    private val uiHosts = ArrayList<PluginUiHost>()
    private var activeUiHostOpenCalls = 0
    private var dataRuntime: PluginDataRuntime? = null
    private var activeDataRuntimeOpenCalls = 0
    private var state = RuntimeSetState.OPEN

    fun runCoordinator(
        dataRuntime: PluginDataRuntime,
        workspaceRoot: Path,
        runLauncher: PluginRunLauncher,
    ): PluginRunCoordinator {
        synchronized(this) {
            requireOpen("open a run coordinator")
            require(this.dataRuntime === dataRuntime && dataRuntime.owner === this) {
                "run coordinator data runtime is not owned by this plugin runtime"
            }
        }
        return PluginRunCoordinator(
            source = this,
            dataRuntime = dataRuntime,
            workspaceRoot = workspaceRoot,
            classLoaders = classLoaders,
            environment = environment,
            hostApiMajor = hostApiMajor,
            hostApiMinor = hostApiMinor,
            runLauncher = runLauncher,
        ).also(dataRuntime::bindRunCoordinator)
    }

    /** Returns a local launcher for callers that explicitly select in-process execution. */
    fun localRunLauncher(workspaceRoot: Path): LocalPluginRunLauncher {
        synchronized(this) { requireOpen("create a local run launcher") }
        return LocalPluginRunLauncher(workspaceRoot, classLoaders, environment)
    }

    fun openDataRuntime(io: PluginDataIo): PluginDataRuntime {
        synchronized(this) {
            requireOpen("open a data runtime")
            check(dataRuntime == null && activeDataRuntimeOpenCalls == 0) {
                "plugin runtime already owns a data runtime"
            }
            activeDataRuntimeOpenCalls++
        }
        try {
            createNoFollowDirectories(requireNotNull(dataRoot.parent), Path.of(dataRoot.fileName.toString()))
            val opened = PluginDataRuntime.open(
                owner = this,
                root = dataRoot,
                extensions = extensions,
                modules = modules,
                contexts = contexts,
                io = io,
            )
            synchronized(this) {
                check(state == RuntimeSetState.OPEN) { "plugin runtime closed while opening a data runtime" }
                check(dataRuntime == null)
                dataRuntime = opened
            }
            return opened
        } finally {
            synchronized(this) { activeDataRuntimeOpenCalls-- }
        }
    }

    @Synchronized
    internal fun dataRuntimeClosed(runtime: PluginDataRuntime) {
        check(dataRuntime === runtime) { "data runtime is not owned by this plugin runtime" }
        dataRuntime = null
    }

    fun openUiHost(
        dataRuntime: PluginDataRuntime,
        navigation: PluginNavigation,
    ): PluginUiHost {
        synchronized(this) {
            requireOpen("open a UI Host")
            require(this.dataRuntime === dataRuntime && dataRuntime.owner === this) {
                "UI Host data runtime is not owned by this plugin runtime"
            }
            activeUiHostOpenCalls++
        }
        var leaseAcquired = false
        var registered = false
        try {
            dataRuntime.acquireUiLease()
            leaseAcquired = true
            synchronized(this) {
                requireOpen("open a UI Host")
                check(this.dataRuntime === dataRuntime) { "data runtime closed while opening a UI Host" }
            }
            val host = PluginUiHost.open(
                owner = this,
                modules = modules,
                extensions = extensions,
                contexts = contexts,
                dataRuntime = dataRuntime,
                navigation = navigation,
            )
            synchronized(this) {
                check(state == RuntimeSetState.OPEN) { "plugin runtime closed while opening a UI Host" }
                uiHosts += host
                registered = true
            }
            return host
        } finally {
            synchronized(this) { activeUiHostOpenCalls-- }
            if (leaseAcquired && !registered) dataRuntime.releaseUiLease()
        }
    }

    internal fun contextForAttack(
        module: RuntimeModuleId,
        activation: OperationActivationScope,
    ): org.lsposed.lsprivilege.plugin.api.v2.PluginContext = contexts.context(module, activation)

    internal fun openAttackHost(
        dataRuntime: PluginDataRuntime,
        coordinator: PluginRunCoordinator,
        hostDomainId: String,
        executionDomain: org.lsposed.lsprivilege.plugin.api.v2.ExecutionDomain,
        bindings: OperationBindingPlan,
    ): AttackRuntimeHost {
        synchronized(this) {
            requireOpen("open Attack contributions")
            require(this.dataRuntime === dataRuntime && dataRuntime.owner === this) {
                "Attack Host data runtime is not owned by this plugin runtime"
            }
        }
        return AttackRuntimeHost(this, dataRuntime, coordinator, hostDomainId, executionDomain, bindings)
    }

    internal fun uiHostClosed(host: PluginUiHost) {
        synchronized(this) {
            check(host in uiHosts) { "UI Host is not owned by this runtime" }
            check(uiHosts.remove(host))
        }
        host.runtimeUnregistered()
    }

    override fun close() {
        synchronized(this) {
            when (state) {
                RuntimeSetState.CLOSED -> return
                RuntimeSetState.CLOSING -> throw PluginUiBusyException("plugin runtime close is already in progress")
                RuntimeSetState.OPEN -> Unit
            }
            if (activeUiHostOpenCalls != 0 || uiHosts.isNotEmpty() ||
                activeDataRuntimeOpenCalls != 0 || dataRuntime != null
            ) {
                throw PluginUiBusyException(
                    "plugin runtime still has $activeUiHostOpenCalls UI Host open call(s) and " +
                        "${uiHosts.size} open UI Host(s), plus $activeDataRuntimeOpenCalls data runtime open call(s) " +
                        "and ${if (dataRuntime == null) 0 else 1} open data runtime",
                )
            }
            state = RuntimeSetState.CLOSING
        }
        val failures = ArrayList<Throwable>()
        closeInto(extensions, failures)
        closeInto(modules, failures)
        closeInto(pluginSet, failures)
        closeInto(contexts, failures)
        synchronized(this) { state = RuntimeSetState.CLOSED }
        if (failures.isNotEmpty()) {
            throw PluginRuntimeCloseException("one or more PluginSet runtime owners failed to close", failures)
        }
    }

    private fun requireOpen(action: String) {
        check(state == RuntimeSetState.OPEN) { "cannot $action after plugin runtime close begins" }
    }

    companion object {
        fun open(
            pluginSet: PluginSet,
            stateRoot: Path,
            classLoaders: ModuleClassLoaderFactory,
            environment: PluginRuntimeEnvironment,
            compatibility: HostCompatibility,
        ): PluginRuntimeSet {
            val opened = ArrayList<AutoCloseable>()
            try {
                val scopedEnvironment = environment.copy(
                    resourceLibraryFactory = { plugin, module ->
                        FileResourceLibrary(
                            stateRoot.toAbsolutePath().normalize().resolve("plugin-resources-v2")
                                .resolve(plugin.coordinate.groupId)
                                .resolve("${plugin.coordinate.pluginId}-${plugin.versionCode}")
                                .resolve(module.id),
                        )
                    },
                )
                val modules = PluginModuleRuntime.open(pluginSet, classLoaders).also(opened::add)
                val loadedModules = pluginSet.moduleOrder.associateBy {
                    it.runtimeId()
                }
                val contexts = PluginRuntimeContextFactory(loadedModules, scopedEnvironment).also(opened::add)
                val extensions = PluginExtensionRuntime(pluginSet, modules, contexts).also(opened::add)
                contexts.extensions = extensions::view
                val operations = OperationRuntimeAdmission(modules, extensions, contexts)
                return PluginRuntimeSet(
                    pluginSet,
                    modules,
                    extensions,
                    operations,
                    contexts,
                    stateRoot.toAbsolutePath().normalize().resolve("plugin-data-v2"),
                    classLoaders,
                    scopedEnvironment,
                    compatibility.hostApiMajor,
                    compatibility.hostApiMinor,
                )
            } catch (error: Throwable) {
                val failures = arrayListOf(error)
                opened.asReversed().forEach { closeInto(it, failures) }
                closeInto(pluginSet, failures)
                failures.drop(1).forEach(error::addSuppressed)
                throw error
            }
        }
    }
}

private enum class RuntimeSetState {
    OPEN,
    CLOSING,
    CLOSED,
}

class PluginRuntimeBuildResult internal constructor(
    val runtime: PluginRuntimeSet?,
    val unavailable: Map<org.lsposed.lsprivilege.plugin.api.v2.PluginCoordinate, String>,
    val installedButUnselected: Set<org.lsposed.lsprivilege.plugin.api.v2.PluginCoordinate>,
    val corruptSelections: Set<org.lsposed.lsprivilege.plugin.api.v2.PluginCoordinate>,
    val minimalHostReason: String?,
) {
    init {
        require((runtime == null) == (minimalHostReason != null)) {
            "minimal Host must not expose a plugin runtime"
        }
    }
}

private fun closeInto(closeable: AutoCloseable, failures: MutableList<Throwable>) {
    try {
        closeable.close()
    } catch (error: Throwable) {
        failures += error
    }
}
