package org.lsposed.lsprivilege.plugin.host.v2

import org.lsposed.lsprivilege.plugin.api.v2.PluginCoordinate

import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption

class PluginManager(
    private val root: Path,
    private val compatibility: HostCompatibility,
    private val retention: InstalledDirectoryRetention = InstalledDirectoryRetention(root.resolve("plugins")),
) {
    private val installer = PluginPackageInstaller(root, compatibility, retention)
    private val scanner = PluginInventoryScanner(root)
    private val selections = PluginSelectionStore(root)
    private val disabled = DisabledPluginsStore(root)
    private val startup = PluginStartupRecovery(root)
    private val stateLock = root.resolve("plugin-state.lock")

    fun installExternal(archive: Path): InstalledPluginPackage = PluginStoreTransactionLock.withLock(root) {
        val installed = installer.install(archive)
        select(installed.identity, PluginSelectionSource.EXTERNAL)
        installed
    }

    fun installBundled(archives: Collection<Path>): List<InstalledPluginPackage> = PluginStoreTransactionLock.withLock(root) {
        val installed = archives.map(installer::install)
        mutateState {
            selections.reconcileBundled(
                inventory = scanner.scan(),
                bundledIdentities = installed.map { it.identity }.toSet(),
                compatibility = compatibility,
                disabled = disabled.read(),
            )
        }
        installed
    }

    fun setDisabled(coordinates: Set<PluginCoordinate>) = mutateState { disabled.replace(coordinates) }

    fun setGloballyEnabled(identity: PluginPackageIdentity, enabled: Boolean) = mutateState {
        if (enabled) {
            val installed = requireNotNull(scanner.scan().find(identity)) {
                "cannot enable a missing or invalid plugin package"
            }
            require(compatibility.accepts(installed.admitted)) { "cannot enable an incompatible plugin package" }
            selections.enable(identity)
        } else {
            selections.disable(identity)
        }
    }

    fun repairDisabled(coordinates: Set<PluginCoordinate>) = mutateState { disabled.repair(coordinates) }

    fun select(identity: PluginPackageIdentity, source: PluginSelectionSource) = mutateState {
        val installed = requireNotNull(scanner.scan().find(identity)) {
            "cannot select a missing or invalid plugin package"
        }
        require(compatibility.accepts(installed.admitted)) { "cannot select an incompatible plugin package" }
        val previous = selections.readAll().selections[identity.coordinate]
        selections.write(
            PluginSelection(
                coordinate = identity.coordinate,
                selected = identity,
                lastKnownGood = previous?.lastKnownGood,
                source = source,
            ),
        )
    }

    fun rollbackToLastKnownGood(coordinate: PluginCoordinate): InstalledPluginPackage = mutateState {
        val current = requireNotNull(selections.readAll().selections[coordinate]) {
            "plugin has no selection state"
        }
        val identity = requireNotNull(current.lastKnownGood) { "plugin has no last-known-good identity" }
        val installed = requireNotNull(scanner.scan().find(identity)) {
            "last-known-good payload is missing or invalid"
        }
        require(compatibility.accepts(installed.admitted)) { "last-known-good payload is incompatible" }
        selections.write(current.copy(selected = identity))
        installed
    }

    fun unselect(coordinate: PluginCoordinate) = mutateState {
        val previous = selections.readAll().selections[coordinate]
        if (previous != null) selections.write(previous.copy(selected = null))
        selections.disablePlugin(coordinate)
    }

    fun requestUninstall(identity: PluginPackageIdentity): Boolean = mutateState {
        val current = selections.readAll().selections[identity.coordinate]
        if (current?.selected == identity) selections.write(current.copy(selected = null))
        selections.disable(identity)
        val directory = root.resolve("plugins").resolve(identity.coordinate.groupId).resolve(identity.coordinate.pluginId).resolve(identity.directoryName)
        val validOccupant = scanner.scan().packages.singleOrNull { it.directory == directory }
        require(validOccupant == null || validOccupant.identity == identity) {
            "installed directory is occupied by a different exact package identity"
        }
        retention.requestDeletion(directory, identity)
    }

    fun buildPluginSet(): PluginSetBuildResult = mutateState {
        val cleanupFailures = installer.recoverTransactions()
        val crashed = startup.beginStartup()
        PluginSetResolver(compatibility, retention).build(
            inventory = scanner.scan(),
            selections = selections.readAll(),
            disabled = disabled.read(),
            forceMinimalHostReason = listOfNotNull(
                if (crashed) "previous Host startup did not reach ready" else null,
                cleanupFailures.takeIf { it.isNotEmpty() }?.joinToString("; "),
            ).takeIf { it.isNotEmpty() }?.joinToString("; "),
        )
    }

    fun buildRuntime(
        classLoaders: ModuleClassLoaderFactory,
        environment: PluginRuntimeEnvironment,
    ): PluginRuntimeBuildResult {
        val built = buildPluginSet()
        if (built.minimalHostReason != null) {
            built.pluginSet.close()
            return PluginRuntimeBuildResult(
                runtime = null,
                unavailable = built.unavailable,
                installedButUnselected = built.installedButUnselected,
                corruptSelections = built.corruptSelections,
                minimalHostReason = built.minimalHostReason,
            )
        }
        val runtime = PluginRuntimeSet.open(
            pluginSet = built.pluginSet,
            stateRoot = root.resolve("plugin-state"),
            classLoaders = classLoaders,
            environment = environment,
            compatibility = compatibility,
        )
        return PluginRuntimeBuildResult(
            runtime = runtime,
            unavailable = built.unavailable,
            installedButUnselected = built.installedButUnselected,
            corruptSelections = built.corruptSelections,
            minimalHostReason = null,
        )
    }

    fun markReady(pluginSet: PluginSet) = mutateState {
        val snapshot = selections.readAll()
        pluginSet.plugins.forEach { loaded ->
            val current = snapshot.selections[loaded.installed.identity.coordinate] ?: return@forEach
            if (current.selected == loaded.installed.identity) {
                selections.write(current.copy(lastKnownGood = current.selected))
            }
        }
        startup.markReady()
    }

    fun inventory(): InstalledInventory = scanner.scan()

    fun selectionSnapshot(): SelectionSnapshot = selections.readAll()

    fun disabledSnapshot(): DisabledPluginsSnapshot = disabled.read()

    private fun <T> mutateState(block: () -> T): T = PluginStoreTransactionLock.withLock(root) {
        Files.createDirectories(root)
        FileChannel.open(stateLock, StandardOpenOption.CREATE, StandardOpenOption.WRITE).use { channel ->
            channel.lock().use { block() }
        }
    }
}

private class PluginStartupRecovery(private val root: Path) {
    private val marker = root.resolve("startup-in-progress")

    fun beginStartup(): Boolean {
        val previousCrashed = Files.exists(marker)
        atomicWrite(marker, byteArrayOf())
        return previousCrashed
    }

    fun markReady() {
        if (!Files.deleteIfExists(marker)) return
        FileChannel.open(root, StandardOpenOption.READ).use { it.force(true) }
    }
}
