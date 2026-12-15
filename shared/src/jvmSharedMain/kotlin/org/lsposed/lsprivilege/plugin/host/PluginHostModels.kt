package org.lsposed.lsprivilege.plugin.host

import org.lsposed.lsprivilege.plugin.core.AdmittedPluginPackage
import org.lsposed.lsprivilege.plugin.core.ArchitectureModel
import org.lsposed.lsprivilege.plugin.core.PlatformModel
import org.lsposed.lsprivilege.plugin.core.PluginMetadataCodec
import org.lsposed.lsprivilege.plugin.core.TargetModel
import java.nio.file.Path

data class HostCompatibility(
    val platform: PlatformModel,
    val architecture: ArchitectureModel,
    val platformVersion: Int?,
    val hostApiMajor: Int,
    val hostApiMinor: Int,
) {
    fun accepts(target: TargetModel): Boolean {
        val platformMatches = target.platform == PlatformModel.UNIVERSAL || target.platform == platform
        val architectureMatches =
            target.architecture == ArchitectureModel.UNIVERSAL || target.architecture == architecture
        val versionMatches = target.minimumPlatformVersion?.let { minimum ->
            platformVersion != null && platformVersion >= minimum
        } ?: true
        return platformMatches && architectureMatches && versionMatches
    }

    fun accepts(plugin: AdmittedPluginPackage): Boolean {
        val range = plugin.manifest.hostApi
        val maximumMinor = range.maxMinor
        return accepts(plugin.manifest.target) &&
            range.major == hostApiMajor &&
            hostApiMinor >= range.minMinor &&
            (maximumMinor == null || hostApiMinor <= maximumMinor)
    }
}

data class PluginPackageIdentity(
    val coordinate: org.lsposed.lsprivilege.plugin.api.PluginCoordinate,
    val versionCode: Long,
    val target: TargetModel,
) {
    init {
        require(versionCode > 0) { "versionCode must be positive" }
    }

    val directoryName: String
        get() = buildString {
            append(versionCode)
            append('-')
            append(target.platform.name.lowercase())
            append('-')
            append(target.architecture.name.lowercase())
            target.minimumPlatformVersion?.let {
                append('-')
                append(it)
            }
        }

    companion object {
        fun from(plugin: AdmittedPluginPackage): PluginPackageIdentity {
            return PluginPackageIdentity(
                coordinate = plugin.manifest.plugin.coordinate,
                versionCode = plugin.manifest.plugin.versionCode,
                target = plugin.manifest.target,
            )
        }
    }
}

internal fun org.lsposed.lsprivilege.plugin.api.PluginIdentity.toPackageIdentity(): PluginPackageIdentity =
    PluginPackageIdentity(
        coordinate = coordinate,
        versionCode = versionCode,
        target = TargetModel(
            platform = PlatformModel.valueOf(target.platform.name),
            architecture = ArchitectureModel.valueOf(target.architecture.name),
            minimumPlatformVersion = target.minimumPlatformVersion,
        ),
    )

data class InstalledPluginPackage(
    val identity: PluginPackageIdentity,
    val directory: Path,
    val admitted: AdmittedPluginPackage,
)

data class InvalidInstalledPackage(
    val directory: Path,
    val reason: String,
)

data class InstalledInventory(
    val packages: List<InstalledPluginPackage>,
    val invalid: List<InvalidInstalledPackage>,
) {
    private val byIdentity = packages.associateBy(InstalledPluginPackage::identity)

    fun find(identity: PluginPackageIdentity): InstalledPluginPackage? = byIdentity[identity]
}

enum class PluginSelectionSource { BUNDLED, EXTERNAL }

data class PluginSelection(
    val coordinate: org.lsposed.lsprivilege.plugin.api.PluginCoordinate,
    val selected: PluginPackageIdentity?,
    val lastKnownGood: PluginPackageIdentity?,
    val source: PluginSelectionSource,
) {
    init {
        require(selected == null || selected.coordinate == coordinate)
        require(lastKnownGood == null || lastKnownGood.coordinate == coordinate)
    }
}

data class SelectionSnapshot(
    val selections: Map<org.lsposed.lsprivilege.plugin.api.PluginCoordinate, PluginSelection>,
    val corruptCoordinates: Set<org.lsposed.lsprivilege.plugin.api.PluginCoordinate>,
    val globallyEnabledInstallations: Set<PluginPackageIdentity> = emptySet(),
)

sealed interface DisabledPluginsSnapshot {
    data class Available(val coordinates: Set<org.lsposed.lsprivilege.plugin.api.PluginCoordinate>) : DisabledPluginsSnapshot
    data class FailSafe(val reason: String) : DisabledPluginsSnapshot
}
