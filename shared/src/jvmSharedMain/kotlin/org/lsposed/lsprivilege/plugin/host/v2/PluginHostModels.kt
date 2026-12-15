package org.lsposed.lsprivilege.plugin.host.v2

import org.lsposed.lsprivilege.plugin.core.v2.AdmittedPluginPackageV2
import org.lsposed.lsprivilege.plugin.core.v2.ArchitectureModel
import org.lsposed.lsprivilege.plugin.core.v2.PlatformModel
import org.lsposed.lsprivilege.plugin.core.v2.PluginMetadataCodecV2
import org.lsposed.lsprivilege.plugin.core.v2.TargetModel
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

    fun accepts(plugin: AdmittedPluginPackageV2): Boolean {
        val range = plugin.manifest.hostApi
        val maximumMinor = range.maxMinor
        return accepts(plugin.manifest.target) &&
            range.major == hostApiMajor &&
            hostApiMinor >= range.minMinor &&
            (maximumMinor == null || hostApiMinor <= maximumMinor)
    }
}

data class PluginPackageIdentity(
    val coordinate: org.lsposed.lsprivilege.plugin.api.v2.PluginCoordinate,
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
        fun from(plugin: AdmittedPluginPackageV2): PluginPackageIdentity {
            return PluginPackageIdentity(
                coordinate = plugin.manifest.plugin.coordinate,
                versionCode = plugin.manifest.plugin.versionCode,
                target = plugin.manifest.target,
            )
        }
    }
}

internal fun org.lsposed.lsprivilege.plugin.api.v2.PluginIdentity.toPackageIdentity(): PluginPackageIdentity =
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
    val admitted: AdmittedPluginPackageV2,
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
    val coordinate: org.lsposed.lsprivilege.plugin.api.v2.PluginCoordinate,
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
    val selections: Map<org.lsposed.lsprivilege.plugin.api.v2.PluginCoordinate, PluginSelection>,
    val corruptCoordinates: Set<org.lsposed.lsprivilege.plugin.api.v2.PluginCoordinate>,
    val globallyEnabledInstallations: Set<PluginPackageIdentity> = emptySet(),
)

sealed interface DisabledPluginsSnapshot {
    data class Available(val coordinates: Set<org.lsposed.lsprivilege.plugin.api.v2.PluginCoordinate>) : DisabledPluginsSnapshot
    data class FailSafe(val reason: String) : DisabledPluginsSnapshot
}
