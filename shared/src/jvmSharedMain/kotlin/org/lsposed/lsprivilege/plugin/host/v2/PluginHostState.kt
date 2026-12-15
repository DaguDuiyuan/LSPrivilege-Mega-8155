package org.lsposed.lsprivilege.plugin.host.v2

import org.lsposed.lsprivilege.plugin.core.v2.ArchitectureModel
import org.lsposed.lsprivilege.plugin.core.v2.PlatformModel
import org.lsposed.lsprivilege.plugin.core.v2.PluginMetadataCodecV2
import org.lsposed.lsprivilege.plugin.core.v2.TargetModel
import org.lsposed.lsprivilege.plugin.api.v2.PluginCoordinate
import java.nio.charset.StandardCharsets
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

internal class PluginSelectionStore(private val root: Path) {
    private val selectionsRoot = root.resolve("selections")
    private val enabledInstallationsPath = selectionsRoot.resolve("enabled-installations.json")
    private val json = Json { ignoreUnknownKeys = false }

    fun readAll(): SelectionSnapshot {
        if (!Files.isDirectory(selectionsRoot)) return SelectionSnapshot(emptyMap(), emptySet())
        val selections = LinkedHashMap<PluginCoordinate, PluginSelection>()
        val corrupt = LinkedHashSet<PluginCoordinate>()
        Files.list(selectionsRoot).use { groups ->
            groups.filter { Files.isDirectory(it, LinkOption.NOFOLLOW_LINKS) }.sorted().forEach { groupDirectory ->
                Files.list(groupDirectory).use { files -> files.sorted().forEach { file ->
                val pluginId = file.fileName.toString().removeSuffix(".json")
                val coordinate = runCatching { PluginCoordinate(groupDirectory.fileName.toString(), pluginId) }.getOrNull()
                    ?: return@forEach
                try {
                    require(file.fileName.toString().endsWith(".json"))
                    require(Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                        "selection is not a regular file"
                    }
                    val selection = decode(Files.readString(file, StandardCharsets.UTF_8))
                    require(selection.coordinate == coordinate) { "selection filename differs from plugin coordinate" }
                    selections[coordinate] = selection
                } catch (_: Exception) {
                    corrupt += coordinate
                }
            } } }
        }
        val enabled = readEnabledInstallations(selections.values)
        return SelectionSnapshot(selections.toMap(), corrupt.toSet(), enabled)
    }

    fun write(selection: PluginSelection) {
        atomicWrite(
            selectionsRoot.resolve(selection.coordinate.groupId).resolve("${selection.coordinate.pluginId}.json"),
            encode(selection).toString().encodeToByteArray(),
        )
        selection.selected?.let { identity ->
            writeEnabledInstallations(readAll().globallyEnabledInstallations + identity)
        }
    }

    fun enable(identity: PluginPackageIdentity) {
        writeEnabledInstallations(readAll().globallyEnabledInstallations + identity)
    }

    fun disable(identity: PluginPackageIdentity) {
        writeEnabledInstallations(readAll().globallyEnabledInstallations - identity)
    }

    fun disablePlugin(coordinate: PluginCoordinate) {
        writeEnabledInstallations(readAll().globallyEnabledInstallations.filterNot { it.coordinate == coordinate }.toSet())
    }

    fun reconcileBundled(
        inventory: InstalledInventory,
        bundledIdentities: Set<PluginPackageIdentity>,
        compatibility: HostCompatibility,
        disabled: DisabledPluginsSnapshot,
    ): List<PluginSelection> {
        if (disabled is DisabledPluginsSnapshot.FailSafe) return emptyList()
        val current = readAll()
        val created = ArrayList<PluginSelection>()
        inventory.packages
            .filter { it.identity in bundledIdentities && compatibility.accepts(it.admitted) }
            .groupBy { it.identity.coordinate }
            .forEach { (coordinate, packages) ->
                if (coordinate in current.selections || coordinate in current.corruptCoordinates) return@forEach
                val selected = packages.maxWithOrNull(
                    compareBy<InstalledPluginPackage> { it.identity.versionCode }
                        .thenBy { it.identity.target.platform.name }
                        .thenBy { it.identity.target.architecture.name }
                        .thenBy { it.identity.target.minimumPlatformVersion ?: -1 },
                ) ?: return@forEach
                val selection = PluginSelection(
                    coordinate = coordinate,
                    selected = selected.identity,
                    lastKnownGood = null,
                    source = PluginSelectionSource.BUNDLED,
                )
                write(selection)
                created += selection
            }
        return created
    }

    private fun encode(selection: PluginSelection): JsonObject = JsonObject(
        linkedMapOf(
            "groupId" to JsonPrimitive(selection.coordinate.groupId),
            "pluginId" to JsonPrimitive(selection.coordinate.pluginId),
            "selected" to (selection.selected?.let(::encodeIdentity) ?: JsonNull),
            "lastKnownGood" to (selection.lastKnownGood?.let(::encodeIdentity) ?: JsonNull),
            "source" to JsonPrimitive(selection.source.name),
        ),
    )

    private fun decode(source: String): PluginSelection {
        val root = json.parseToJsonElement(source).jsonObject
        require(root.keys == setOf("groupId", "pluginId", "selected", "lastKnownGood", "source")) {
            "selection has missing or unknown fields"
        }
        return PluginSelection(
            coordinate = PluginCoordinate(
                PluginMetadataCodecV2.requireIdentifier(root.requiredString("groupId")),
                PluginMetadataCodecV2.requireIdentifier(root.requiredString("pluginId")),
            ),
            selected = root["selected"].identityOrNull(),
            lastKnownGood = root["lastKnownGood"].identityOrNull(),
            source = PluginSelectionSource.valueOf(root.requiredString("source")),
        )
    }

    private fun readEnabledInstallations(selections: Collection<PluginSelection>): Set<PluginPackageIdentity> {
        if (Files.notExists(enabledInstallationsPath, LinkOption.NOFOLLOW_LINKS)) {
            return selections.mapNotNullTo(linkedSetOf(), PluginSelection::selected)
        }
        require(Files.isRegularFile(enabledInstallationsPath, LinkOption.NOFOLLOW_LINKS)) {
            "global installation enable state is not a regular file"
        }
        val identities = json.parseToJsonElement(
            Files.readString(enabledInstallationsPath, StandardCharsets.UTF_8),
        ).jsonArray.mapNotNull { element ->
            element.identityOrNull()
        }
        require(identities.size == identities.toSet().size) { "duplicate globally enabled installation" }
        return identities.toSet()
    }

    private fun writeEnabledInstallations(identities: Set<PluginPackageIdentity>) {
        val canonical = identities.sortedWith(
            compareBy<PluginPackageIdentity> { it.coordinate.groupId }.thenBy { it.coordinate.pluginId }
                .thenBy { it.versionCode }
                .thenBy { it.target.platform.name }
                .thenBy { it.target.architecture.name }
                .thenBy { it.target.minimumPlatformVersion ?: -1 },
        )
        atomicWrite(
            enabledInstallationsPath,
            JsonArray(canonical.map(::encodeIdentity)).toString().encodeToByteArray(),
        )
    }
}

internal class DisabledPluginsStore(private val root: Path) {
    private val path = root.resolve("disabled-plugins.txt")
    private val repairMarker = root.resolve("disabled-plugins.repair-in-progress")

    fun read(): DisabledPluginsSnapshot {
        if (Files.exists(repairMarker, LinkOption.NOFOLLOW_LINKS)) {
            return DisabledPluginsSnapshot.FailSafe("disabled state repair did not complete")
        }
        if (Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) {
            return DisabledPluginsSnapshot.Available(emptySet())
        }
        return try {
            require(Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
                "disabled state is not a regular file"
            }
            val coordinates = Json.parseToJsonElement(Files.readString(path, StandardCharsets.UTF_8)).jsonArray.map { item ->
                val coordinate = item.jsonObject
                require(coordinate.keys == setOf("groupId", "pluginId"))
                PluginCoordinate(
                    PluginMetadataCodecV2.requireIdentifier(coordinate.requiredString("groupId")),
                    PluginMetadataCodecV2.requireIdentifier(coordinate.requiredString("pluginId")),
                )
            }
            require(coordinates.size == coordinates.toSet().size) { "duplicate disabled plugin coordinate" }
            DisabledPluginsSnapshot.Available(coordinates.toSet())
        } catch (error: Exception) {
            DisabledPluginsSnapshot.FailSafe(error.message ?: "disabled state is unreadable")
        }
    }

    fun replace(coordinates: Set<PluginCoordinate>) {
        val content = encodeCoordinates(coordinates)
        require(
            Files.notExists(path, LinkOption.NOFOLLOW_LINKS) ||
                Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS),
        ) { "abnormal disabled state requires explicit repair" }
        atomicWrite(path, content)
    }

    fun repair(coordinates: Set<PluginCoordinate>) {
        val content = encodeCoordinates(coordinates)
        atomicWrite(repairMarker, byteArrayOf())
        if (Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
            Files.move(
                path,
                root.resolve("disabled-plugins.txt.corrupt-${java.util.UUID.randomUUID()}"),
                StandardCopyOption.ATOMIC_MOVE,
            )
        }
        atomicWrite(path, content)
        Files.delete(repairMarker)
        FileChannel.open(root, StandardOpenOption.READ).use { it.force(true) }
    }
}

private fun encodeCoordinates(coordinates: Set<PluginCoordinate>): ByteArray = JsonArray(
    coordinates.sortedWith(compareBy<PluginCoordinate> { it.groupId }.thenBy { it.pluginId }).map {
        JsonObject(mapOf("groupId" to JsonPrimitive(it.groupId), "pluginId" to JsonPrimitive(it.pluginId)))
    },
).toString().encodeToByteArray()

private fun encodeIdentity(identity: PluginPackageIdentity): JsonObject = JsonObject(
    linkedMapOf(
        "pluginId" to JsonPrimitive(identity.coordinate.pluginId),
        "groupId" to JsonPrimitive(identity.coordinate.groupId),
        "versionCode" to JsonPrimitive(identity.versionCode),
        "target" to JsonObject(
            linkedMapOf(
                "platform" to JsonPrimitive(identity.target.platform.name),
                "architecture" to JsonPrimitive(identity.target.architecture.name),
                "minimumPlatformVersion" to (
                    identity.target.minimumPlatformVersion?.let(::JsonPrimitive) ?: JsonNull
                    ),
            ),
        ),
    ),
)

private fun kotlinx.serialization.json.JsonElement?.identityOrNull(): PluginPackageIdentity? {
    if (this == null || this is JsonNull) return null
    val root = jsonObject
    require(root.keys == setOf("groupId", "pluginId", "versionCode", "target"))
    val target = root.getValue("target").jsonObject
    require(target.keys == setOf("platform", "architecture", "minimumPlatformVersion"))
    val minimum = target.getValue("minimumPlatformVersion").let {
        if (it is JsonNull) null else it.jsonPrimitive.content.toInt()
    }
    return PluginPackageIdentity(
        coordinate = PluginCoordinate(
            PluginMetadataCodecV2.requireIdentifier(root.requiredString("groupId")),
            PluginMetadataCodecV2.requireIdentifier(root.requiredString("pluginId")),
        ),
        versionCode = root.getValue("versionCode").jsonPrimitive.long,
        target = TargetModel(
            platform = PlatformModel.valueOf(target.requiredString("platform")),
            architecture = ArchitectureModel.valueOf(target.requiredString("architecture")),
            minimumPlatformVersion = minimum,
        ),
    )
}

private fun JsonObject.requiredString(name: String): String =
    getValue(name).jsonPrimitive.content
