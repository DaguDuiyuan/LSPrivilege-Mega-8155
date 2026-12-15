package org.lsposed.lsprivilege.plugin.host.v2

import org.lsposed.lsprivilege.plugin.core.v2.DependencyModel
import org.lsposed.lsprivilege.plugin.core.v2.ModuleLoadingModel
import org.lsposed.lsprivilege.plugin.api.v2.PluginCoordinate
import org.lsposed.lsprivilege.plugin.core.v2.ModuleModel
import java.nio.file.Path
import java.util.Collections
import java.util.PriorityQueue

data class LoadedPluginModule(
    val plugin: InstalledPluginPackage,
    val module: ModuleModel,
    val resolvedDependencies: List<RuntimeModuleId> = emptyList(),
)

class LoadedPlugin(
    val installed: InstalledPluginPackage,
    modules: List<ModuleModel>,
) {
    val modules: List<ModuleModel> = Collections.unmodifiableList(modules.toList())
}

class PluginSet internal constructor(
    plugins: List<LoadedPlugin>,
    moduleOrder: List<LoadedPluginModule>,
    reverseDependents: Map<PluginPackageIdentity, Set<PluginPackageIdentity>>,
    private val retainedDirectories: RetainedInstalledDirectories,
) : AutoCloseable {
    val plugins: List<LoadedPlugin> = Collections.unmodifiableList(plugins.toList())
    val moduleOrder: List<LoadedPluginModule> = Collections.unmodifiableList(moduleOrder.toList())
    val reverseDependents: Map<PluginPackageIdentity, Set<PluginPackageIdentity>> = Collections.unmodifiableMap(
        reverseDependents.mapValues { Collections.unmodifiableSet(it.value.toSet()) },
    )
    val installedDirectories: List<Path> get() = retainedDirectories.directories

    internal fun retainInstalledDirectories(directories: Collection<Path>): RetainedInstalledDirectories =
        retainedDirectories.retainAgain(directories)

    override fun close() = retainedDirectories.close()
}

class PluginSetBuildResult(
    val pluginSet: PluginSet,
    unavailable: Map<PluginCoordinate, String>,
    installedButUnselected: Set<PluginCoordinate>,
    corruptSelections: Set<PluginCoordinate>,
    val minimalHostReason: String?,
) {
    val unavailable: Map<PluginCoordinate, String> = Collections.unmodifiableMap(unavailable.toMap())
    val installedButUnselected: Set<PluginCoordinate> = Collections.unmodifiableSet(installedButUnselected.toSet())
    val corruptSelections: Set<PluginCoordinate> = Collections.unmodifiableSet(corruptSelections.toSet())
}

class PluginSetResolver(
    private val compatibility: HostCompatibility,
    private val retention: InstalledDirectoryRetention,
) {
    fun build(
        inventory: InstalledInventory,
        selections: SelectionSnapshot,
        disabled: DisabledPluginsSnapshot,
        forceMinimalHostReason: String? = null,
    ): PluginSetBuildResult = retention.withExclusive {
        buildLocked(inventory, selections, disabled, forceMinimalHostReason)
    }

    private fun buildLocked(
        inventory: InstalledInventory,
        selections: SelectionSnapshot,
        disabled: DisabledPluginsSnapshot,
        forceMinimalHostReason: String?,
    ): PluginSetBuildResult {
        val disabledFailure = (disabled as? DisabledPluginsSnapshot.FailSafe)?.reason
        val minimalReason = listOfNotNull(forceMinimalHostReason, disabledFailure).takeIf { it.isNotEmpty() }?.joinToString("; ")
        if (minimalReason != null) {
            return PluginSetBuildResult(
                pluginSet = emptyPluginSet(),
                unavailable = emptyMap(),
                installedButUnselected = inventory.packages.mapTo(linkedSetOf()) { it.identity.coordinate },
                corruptSelections = selections.corruptCoordinates,
                minimalHostReason = minimalReason,
            )
        }
        val disabledCoordinates = (disabled as DisabledPluginsSnapshot.Available).coordinates
        val unavailable = LinkedHashMap<PluginCoordinate, String>()
        val selectedCoordinates = selections.globallyEnabledInstallations.mapTo(linkedSetOf()) { it.coordinate }
        val selected = LinkedHashMap<PluginPackageIdentity, InstalledPluginPackage>()
        selections.globallyEnabledInstallations.sortedWith(compareBy<PluginPackageIdentity> { it.coordinate.groupId }.thenBy { it.coordinate.pluginId }
            .thenBy { it.versionCode }
            .thenBy { it.target.platform.name }
            .thenBy { it.target.architecture.name }
            .thenBy { it.target.minimumPlatformVersion ?: -1 }).forEach { identity ->
            when {
                identity.coordinate in disabledCoordinates -> unavailable[identity.coordinate] = "plugin is disabled"
                inventory.find(identity) == null -> unavailable[identity.coordinate] = "selected payload is missing or invalid"
                !compatibility.accepts(inventory.find(identity)!!.admitted) ->
                    unavailable[identity.coordinate] = "selected payload is incompatible"
                else -> selected[identity] = inventory.find(identity)!!
            }
        }

        val resolver = RequiredClosureResolver(selected, compatibility)
        val closures = LinkedHashMap<PluginPackageIdentity, Set<ModuleKey>>()
        selected.keys.sortedWith(compareBy<PluginPackageIdentity> { it.coordinate.groupId }.thenBy { it.coordinate.pluginId }
            .thenBy { it.versionCode }
            .thenBy { it.target.platform.name }
            .thenBy { it.target.architecture.name }
            .thenBy { it.target.minimumPlatformVersion ?: -1 }).forEach { identity ->
            try {
                closures[identity] = resolver.resolvePlugin(identity)
            } catch (error: ResolutionFailure) {
                unavailable[identity.coordinate] = error.message ?: "required closure failed"
            }
        }
        var changed: Boolean
        do {
            changed = false
            closures.toMap().forEach { (identity, closure) ->
                val failedDependency = closure.firstOrNull { it.identity !in closures }
                if (failedDependency != null) {
                    closures.remove(identity)
                    unavailable[identity.coordinate] = "required dependency ${failedDependency.identity} is unavailable"
                    changed = true
                }
            }
        } while (changed)

        val loadedKeys = closures.values.flatten().toMutableSet()
        val optionalCandidates = closures.keys.flatMap { identity ->
            selected.getValue(identity).admitted.manifest.modules
                .filter { it.loading == ModuleLoadingModel.OPTIONAL }
                .map { ModuleKey(identity, it.id) }
        }.filterNot(loadedKeys::contains).toMutableSet()
        do {
            changed = false
            optionalCandidates.sorted().toList().forEach { key ->
                val module = selected.getValue(key.identity).module(key.moduleId)
                val targetCompatible = module.target?.let(compatibility::accepts) ?: true
                val dependenciesAvailable = try {
                    module.dependencies.all { dependency ->
                        dependency.resolveAgainst(selected, loadedKeys, key.identity) != null
                    }
                } catch (error: ResolutionFailure) {
                    unavailable[key.identity.coordinate] = error.message ?: "optional dependency is ambiguous"
                    false
                }
                if (targetCompatible && dependenciesAvailable) {
                    loadedKeys += key
                    optionalCandidates -= key
                    changed = true
                } else if (!targetCompatible || !dependenciesAvailable) {
                    optionalCandidates -= key
                }
            }
        } while (changed)

        val moduleOrder = topologicalOrder(selected, loadedKeys)
        val pluginOrder = moduleOrder.map { it.plugin.identity }.distinct()
        val loadedPlugins = pluginOrder.map { identity ->
            val installed = selected.getValue(identity)
            LoadedPlugin(
                installed = installed,
                modules = moduleOrder.filter { it.plugin.identity == identity }.map(LoadedPluginModule::module),
            )
        }
        val reverse = linkedMapOf<PluginPackageIdentity, MutableSet<PluginPackageIdentity>>()
        moduleOrder.forEach { loaded ->
            loaded.resolvedDependencies.forEach { dependency ->
                if (dependency.plugin != loaded.plugin.identity) {
                    reverse.getOrPut(dependency.plugin, ::linkedSetOf) += loaded.plugin.identity
                }
            }
        }
        val retained = retention.retain(loadedPlugins.map { it.installed.directory })
        val installedIds = inventory.packages.map { it.identity.coordinate }.toSet()
        val activelySelectedIds = selectedCoordinates
        return PluginSetBuildResult(
            pluginSet = PluginSet(loadedPlugins, moduleOrder, reverse.mapValues { it.value.toSet() }, retained),
            unavailable = unavailable,
            installedButUnselected = installedIds - activelySelectedIds,
            corruptSelections = selections.corruptCoordinates,
            minimalHostReason = null,
        )
    }

    private fun emptyPluginSet(): PluginSet = PluginSet(
        plugins = emptyList(),
        moduleOrder = emptyList(),
        reverseDependents = emptyMap(),
        retainedDirectories = retention.retain(emptyList()),
    )
}

private data class ModuleKey(val identity: PluginPackageIdentity, val moduleId: String) : Comparable<ModuleKey> {
    override fun compareTo(other: ModuleKey): Int =
        compareValuesBy(this, other,
            { it.identity.coordinate.groupId },
            { it.identity.coordinate.pluginId },
            { it.identity.versionCode },
            { it.identity.target.platform.name },
            { it.identity.target.architecture.name },
            { it.identity.target.minimumPlatformVersion ?: -1 },
            ModuleKey::moduleId,
        )
}

private class RequiredClosureResolver(
    private val selected: Map<PluginPackageIdentity, InstalledPluginPackage>,
    private val compatibility: HostCompatibility,
) {
    fun resolvePlugin(identity: PluginPackageIdentity): Set<ModuleKey> {
        val resolved = linkedSetOf<ModuleKey>()
        val visiting = linkedSetOf<ModuleKey>()
        val packageBases = hashSetOf<PluginPackageIdentity>()

        fun resolve(key: ModuleKey) {
            if (key in resolved) return
            if (!visiting.add(key)) throw ResolutionFailure("required dependency cycle includes $key")
            val installed = selected[key.identity]
                ?: throw ResolutionFailure("required plugin ${key.identity} is not selected")
            if (packageBases.add(key.identity)) {
                installed.admitted.manifest.modules
                    .filter { it.loading == ModuleLoadingModel.REQUIRED && it.id != key.moduleId }
                    .forEach { resolve(ModuleKey(key.identity, it.id)) }
            }
            val module = installed.admitted.manifest.modules.singleOrNull { it.id == key.moduleId }
                ?: throw ResolutionFailure("required module ${key.identity}/${key.moduleId} is missing")
            if (module.target?.let(compatibility::accepts) == false) {
                throw ResolutionFailure("required module ${key.identity}/${key.moduleId} is incompatible")
            }
            module.dependencies.forEach { dependency ->
                val target = dependency.resolveAgainst(selected, null, key.identity)
                    ?: throw ResolutionFailure("dependency ${dependency.coordinate}/${dependency.moduleId ?: "main"} is missing or out of range")
                resolve(target)
            }
            visiting.remove(key)
            resolved += key
        }

        val installed = selected.getValue(identity)
        installed.admitted.manifest.modules
            .filter { it.loading == ModuleLoadingModel.REQUIRED }
            .forEach { resolve(ModuleKey(identity, it.id)) }
        return resolved
    }
}

private fun DependencyModel.resolveAgainst(
    selected: Map<PluginPackageIdentity, InstalledPluginPackage>,
    loaded: Set<ModuleKey>?,
    requester: PluginPackageIdentity,
): ModuleKey? {
    val maximumVersion = version.maxVersionCode
    val candidates = selected.values.asSequence()
        .filter { it.identity.coordinate == coordinate }
        .filter { it.identity.versionCode >= version.minVersionCode }
        .filter { maximumVersion == null || it.identity.versionCode <= maximumVersion }
        .filter { installed -> moduleId == null || installed.admitted.manifest.modules.any { it.id == moduleId } }
        .map { installed ->
            ModuleKey(installed.identity, moduleId ?: installed.admitted.manifest.main.id)
        }
        .filter { key -> loaded == null || key in loaded }
        .toList()
    if (candidates.isEmpty()) return null
    val exactSelf = candidates.singleOrNull { it.identity == requester }
    if (exactSelf != null) return exactSelf
    if (candidates.size != 1) {
        throw ResolutionFailure(
            "dependency $coordinate/${moduleId ?: "main"} is ambiguous across ${candidates.map { it.identity }}",
        )
    }
    return candidates.single()
}

private fun topologicalOrder(
    selected: Map<PluginPackageIdentity, InstalledPluginPackage>,
    loaded: Set<ModuleKey>,
): List<LoadedPluginModule> {
    val outgoing = loaded.associateWith { linkedSetOf<ModuleKey>() }.toMutableMap()
    val indegree = loaded.associateWith { 0 }.toMutableMap()
    loaded.forEach { consumer ->
        val module = selected.getValue(consumer.identity).module(consumer.moduleId)
        module.dependencies.forEach { dependency ->
            val provider = dependency.resolveAgainst(selected, loaded, consumer.identity) ?: return@forEach
            if (outgoing.getValue(provider).add(consumer)) {
                indegree[consumer] = indegree.getValue(consumer) + 1
            }
        }
    }
    val ready = PriorityQueue<ModuleKey>().apply {
        addAll(indegree.filterValues { it == 0 }.keys)
    }
    val result = ArrayList<LoadedPluginModule>(loaded.size)
    while (ready.isNotEmpty()) {
        val key = ready.remove()
        val plugin = selected.getValue(key.identity)
        val model = plugin.module(key.moduleId)
        val dependencies = model.dependencies.mapNotNull { it.resolveAgainst(selected, loaded, key.identity) }
        result += LoadedPluginModule(plugin, model, dependencies.map { RuntimeModuleId(it.identity, it.moduleId) })
        outgoing.getValue(key).sorted().forEach { consumer ->
            val next = indegree.getValue(consumer) - 1
            indegree[consumer] = next
            if (next == 0) ready += consumer
        }
    }
    check(result.size == loaded.size) { "loaded module graph unexpectedly contains a cycle" }
    return result
}

private fun InstalledPluginPackage.module(moduleId: String): ModuleModel =
    admitted.manifest.modules.single { it.id == moduleId }

private class ResolutionFailure(message: String) : IllegalArgumentException(message)
