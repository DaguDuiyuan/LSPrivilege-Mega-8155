package com.ghostlock.app.data.plugin

import com.ghostlock.plugin.core.v2.ArchitectureModel
import com.ghostlock.plugin.core.v2.PlatformModel
import com.ghostlock.plugin.core.v2.TargetModel
import com.ghostlock.plugin.api.v2.PluginCoordinate
import com.ghostlock.plugin.host.v2.PluginPackageIdentity
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** Exact persisted installation, Attack root, and execution-domain binding for the first slice. */
internal class DiagnoseAttackBindingStore(private val path: Path) {
    data class Binding(
        val installation: PluginPackageIdentity,
        val moduleId: String,
        val pointId: String,
        val attackId: String,
        val executionDomain: String,
        val globallyEnabled: Boolean,
        val domainEnabled: Boolean,
    )

    @Synchronized
    fun read(): Binding? {
        if (!Files.isRegularFile(path)) return null
        val fields = Files.readAllLines(path).filter { it.isNotBlank() }.associate {
            val split = it.indexOf('=')
            require(split > 0) { "invalid Diagnose Attack binding record" }
            it.substring(0, split) to it.substring(split + 1)
        }
        val target = TargetModel(
            PlatformModel.valueOf(fields.getValue("platform")),
            ArchitectureModel.valueOf(fields.getValue("architecture")),
            fields["minimumPlatformVersion"]?.takeIf(String::isNotEmpty)?.toInt(),
        )
        return Binding(
            PluginPackageIdentity(
                PluginCoordinate(fields.getValue("groupId"), fields.getValue("pluginId")),
                fields.getValue("versionCode").toLong(),
                target,
            ),
            fields.getValue("moduleId"), fields.getValue("pointId"), fields.getValue("attackId"),
            fields.getValue("executionDomain"), fields.getValue("globallyEnabled").toBooleanStrict(),
            fields.getValue("domainEnabled").toBooleanStrict(),
        )
    }

    @Synchronized
    fun initializeIfAbsent(identity: PluginPackageIdentity): Binding {
        read()?.let { return it }
        val value = Binding(
            identity,
            moduleId = "diagnose",
            pointId = "ghostlock.attack",
            attackId = "com.ghostlock.firstparty.diagnose",
            executionDomain = "APP_UID",
            globallyEnabled = true,
            domainEnabled = true,
        )
        Files.createDirectories(requireNotNull(path.parent))
        val staging = path.resolveSibling(".${path.fileName}.tmp")
        val text = listOf(
            "groupId=${identity.coordinate.groupId}",
            "pluginId=${identity.coordinate.pluginId}",
            "versionCode=${identity.versionCode}",
            "platform=${identity.target.platform.name}",
            "architecture=${identity.target.architecture.name}",
            "minimumPlatformVersion=${identity.target.minimumPlatformVersion ?: ""}",
            "moduleId=${value.moduleId}",
            "pointId=${value.pointId}",
            "attackId=${value.attackId}",
            "executionDomain=${value.executionDomain}",
            "globallyEnabled=${value.globallyEnabled}",
            "domainEnabled=${value.domainEnabled}",
        ).joinToString("\n", postfix = "\n")
        Files.writeString(staging, text)
        try {
            Files.move(staging, path, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(staging, path)
        } finally {
            Files.deleteIfExists(staging)
        }
        return value
    }
}
