package com.ghostlock.plugin.host.v2

import com.ghostlock.plugin.api.v2.ExecutionDomain
import com.ghostlock.plugin.api.v2.ExactExtensionRef
import com.ghostlock.plugin.api.v2.PluginCoordinate
import com.ghostlock.plugin.core.v2.ArchitectureModel
import com.ghostlock.plugin.core.v2.PlatformModel
import com.ghostlock.plugin.core.v2.TargetModel
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/** One exact v2 Attack activation. Global enablement remains owned by PluginSelectionStore. */
internal data class PluginActivationRecord(
    val hostDomainId: String,
    val executionDomain: ExecutionDomain,
    val domainEnabledInstallations: Set<PluginPackageIdentity>,
    val attack: ExactExtensionRef,
    val operationSelections: List<OperationBindingSelection>,
    val extensionSelections: List<ExtensionBindingSelection>,
) {
    init {
        require(hostDomainId.matches(Regex("[A-Za-z0-9._-]+"))) { "invalid Host domain ID" }
        require(domainEnabledInstallations.isNotEmpty()) { "activation domain must enable at least one installation" }
        require(attack.plugin.toPackageIdentity() in domainEnabledInstallations) {
            "selected Attack is not enabled in its activation domain"
        }
    }

    fun bindingPlan(): OperationBindingPlan = OperationBindingPlan(
        selections = operationSelections,
        domainEnabledInstallations = domainEnabledInstallations,
        extensionSelections = extensionSelections,
    ).also(OperationBindingPlan::requireDomainEnabledSelections)
}

internal fun initialAttackCandidate(entries: List<AttackRuntimeEntry>): AttackRuntimeEntry? = entries.singleOrNull()

internal fun PluginActivationRecord.requireAvailableAttack(available: Collection<ExactExtensionRef>) {
    require(attack in available) { "activation references a missing exact Attack contribution" }
}

/** Persists one exact v2 activation record per Host domain. */
internal class PluginActivationStore(private val root: Path) {
    private val directory = root.resolve("plugin-activations-v2")
    private val json = Json { prettyPrint = false }

    @Synchronized
    fun read(hostDomainId: String): PluginActivationRecord? {
        require(hostDomainId.matches(Regex("[A-Za-z0-9._-]+"))) { "invalid Host domain ID" }
        val file = pathFor(hostDomainId)
        if (Files.notExists(file, LinkOption.NOFOLLOW_LINKS)) return null
        require(Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            "activation record is not a regular file: $file"
        }
        return try {
            decode(Files.readString(file, StandardCharsets.UTF_8)).also { record ->
                require(record.hostDomainId == hostDomainId) { "activation filename differs from its Host domain ID" }
            }
        } catch (error: Exception) {
            throw IllegalStateException("invalid activation record for $hostDomainId: ${error.message}", error)
        }
    }

    @Synchronized
    fun write(record: PluginActivationRecord) {
        record.bindingPlan()
        val target = pathFor(record.hostDomainId)
        atomicWrite(target, encode(record).toString().toByteArray(StandardCharsets.UTF_8))
    }

    private fun pathFor(hostDomainId: String): Path = directory.resolve("$hostDomainId.json")

    private fun encode(record: PluginActivationRecord): JsonObject = JsonObject(
        linkedMapOf(
            "hostDomainId" to JsonPrimitive(record.hostDomainId),
            "executionDomain" to JsonPrimitive(record.executionDomain.name),
            "domainEnabledInstallations" to JsonArray(record.domainEnabledInstallations
                .sortedWith(PACKAGE_IDENTITY_ORDER).map(::encodeIdentity)),
            "attack" to encodeRef(record.attack),
            "operationSelections" to JsonArray(record.operationSelections
                .map { selection -> JsonObject(mapOf(
                    "caller" to encodeRef(selection.caller),
                    "contractId" to JsonPrimitive(selection.contractId),
                    "implementation" to encodeRef(selection.implementation),
                )) }),
            "extensionSelections" to JsonArray(record.extensionSelections
                .map { selection -> JsonObject(mapOf(
                    "caller" to encodeRef(selection.caller),
                    "extensionPointId" to JsonPrimitive(selection.extensionPointId),
                    "contributions" to JsonArray(selection.contributions.map(::encodeRef)),
                )) }),
        ),
    )

    private fun decode(source: String): PluginActivationRecord {
        val root = json.parseToJsonElement(source).jsonObject
        require(root.keys == setOf(
            "hostDomainId", "executionDomain", "domainEnabledInstallations", "attack",
            "operationSelections", "extensionSelections",
        )) { "activation record has missing or unknown fields" }
        return PluginActivationRecord(
            hostDomainId = root.requiredString("hostDomainId"),
            executionDomain = ExecutionDomain.valueOf(root.requiredString("executionDomain")),
            domainEnabledInstallations = root.getValue("domainEnabledInstallations").jsonArray
                .map(::decodeIdentity).toSet().also { values ->
                    require(values.size == root.getValue("domainEnabledInstallations").jsonArray.size) {
                        "duplicate domain-enabled installation"
                    }
                },
            attack = decodeRef(root.getValue("attack")),
            operationSelections = root.getValue("operationSelections").jsonArray.map { value ->
                val item = value.jsonObject
                require(item.keys == setOf("caller", "contractId", "implementation"))
                OperationBindingSelection(
                    decodeRef(item.getValue("caller")),
                    item.requiredString("contractId"),
                    decodeRef(item.getValue("implementation")),
                )
            },
            extensionSelections = root.getValue("extensionSelections").jsonArray.map { value ->
                val item = value.jsonObject
                require(item.keys == setOf("caller", "extensionPointId", "contributions"))
                ExtensionBindingSelection(
                    decodeRef(item.getValue("caller")),
                    item.requiredString("extensionPointId"),
                    item.getValue("contributions").jsonArray.map(::decodeRef),
                )
            },
        ).also { record -> record.bindingPlan() }
    }

    private fun encodeIdentity(identity: PluginPackageIdentity): JsonObject = JsonObject(mapOf(
        "groupId" to JsonPrimitive(identity.coordinate.groupId),
        "pluginId" to JsonPrimitive(identity.coordinate.pluginId),
        "versionCode" to JsonPrimitive(identity.versionCode),
        "target" to JsonObject(mapOf(
            "platform" to JsonPrimitive(identity.target.platform.name),
            "architecture" to JsonPrimitive(identity.target.architecture.name),
            "minimumPlatformVersion" to (identity.target.minimumPlatformVersion?.let(::JsonPrimitive) ?: JsonNull),
        )),
    ))

    private fun decodeIdentity(value: JsonElement): PluginPackageIdentity {
        val item = value.jsonObject
        require(item.keys == setOf("groupId", "pluginId", "versionCode", "target"))
        val target = item.getValue("target").jsonObject
        require(target.keys == setOf("platform", "architecture", "minimumPlatformVersion"))
        return PluginPackageIdentity(
            PluginCoordinate(item.requiredString("groupId"), item.requiredString("pluginId")),
            item.getValue("versionCode").jsonPrimitive.long,
            TargetModel(
                PlatformModel.valueOf(target.requiredString("platform")),
                ArchitectureModel.valueOf(target.requiredString("architecture")),
                target.getValue("minimumPlatformVersion").nullableInt(),
            ),
        )
    }

    private fun encodeRef(ref: ExactExtensionRef): JsonObject = JsonObject(mapOf(
        "identity" to encodeIdentity(ref.plugin.toPackageIdentity()),
        "moduleId" to JsonPrimitive(ref.moduleId),
        "extensionPointId" to JsonPrimitive(ref.extensionPointId),
        "extensionId" to JsonPrimitive(ref.extensionId),
    ))

    private fun decodeRef(value: JsonElement): ExactExtensionRef {
        val item = value.jsonObject
        require(item.keys == setOf("identity", "moduleId", "extensionPointId", "extensionId"))
        return ExactExtensionRef(
            decodeIdentity(item.getValue("identity")).toApiIdentity(),
            item.requiredString("moduleId"),
            item.requiredString("extensionPointId"),
            item.requiredString("extensionId"),
        )
    }

    private fun JsonObject.requiredString(name: String): String = getValue(name).jsonPrimitive.content
    private fun JsonElement.nullableInt(): Int? = if (this is JsonNull) null else jsonPrimitive.int

    companion object {
        private val PACKAGE_IDENTITY_ORDER = compareBy<PluginPackageIdentity>(
            { it.coordinate.groupId }, { it.coordinate.pluginId }, { it.versionCode },
            { it.target.platform.name }, { it.target.architecture.name }, { it.target.minimumPlatformVersion ?: -1 },
        )
    }
}
