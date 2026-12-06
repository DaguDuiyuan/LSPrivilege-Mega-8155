package com.ghostlock.plugin.host.v2

import com.ghostlock.plugin.api.v2.ArtifactReader
import com.ghostlock.plugin.api.v2.ArtifactRef
import com.ghostlock.plugin.api.v2.ArtifactSnapshot
import com.ghostlock.plugin.api.v2.ConfigurationRecordId
import com.ghostlock.plugin.api.v2.ConfigurationRef
import com.ghostlock.plugin.api.v2.ConfigurationTypeId
import com.ghostlock.plugin.api.v2.ExecutionDomain
import com.ghostlock.plugin.api.v2.FrozenConfigurationSnapshot
import com.ghostlock.plugin.api.v2.PluginTypeId
import com.ghostlock.plugin.api.v2.ReadablePayload
import com.ghostlock.plugin.core.v2.PluginMetadataCodecV2
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Physical-only carrier descriptor. Operation invocation Q is deliberately absent. */
@Serializable
internal data class PhysicalRunDescriptor(
    val format: Int = 2,
    val hostApiMajor: Int,
    val hostApiMinor: Int,
    val kind: String,
    val executionDomain: String,
    val locale: String,
    val modules: List<PhysicalModuleDescriptor>,
    val files: List<PhysicalFileDescriptor>,
    val configurations: List<PhysicalConfigurationDescriptor> = emptyList(),
    val artifacts: List<PhysicalArtifactDescriptor> = emptyList(),
)

@Serializable internal data class PhysicalModuleDescriptor(
    val pluginId: String,
    val moduleId: String,
    val semanticContentRoot: String,
)
@Serializable internal data class PhysicalFileDescriptor(
    val id: String,
    val pluginId: String,
    val relativePath: String,
    val role: String,
    val size: Long,
    val sha256: String,
)
@Serializable internal data class PhysicalConfigurationDescriptor(
    val fileId: String,
    val recordId: String,
    val ownerPluginId: String,
    val typeLocalId: String,
    val payloadDigest: String,
    val revision: Long,
    val valuePluginId: String,
    val valueModuleId: String,
    val valueClassName: String,
)
@Serializable internal data class PhysicalArtifactDescriptor(
    val fileId: String,
    val id: String,
    val kind: String,
    val digest: String,
    val mediaType: String,
    val size: Long,
)

internal object PhysicalRunCarrierCodec {
    private val json = Json { ignoreUnknownKeys = false; explicitNulls = false }

    fun encode(preparation: FrozenPhysicalRunPreparation): ByteArray =
        json.encodeToString(preparation.toDescriptor()).encodeToByteArray()

    fun decode(bytes: ByteArray): PhysicalRunDescriptor =
        json.decodeFromString<PhysicalRunDescriptor>(bytes.decodeToString()).also {
            require(it.format == 2)
            requireCanonicalFrozenLocale(it.locale)
        }
}

internal fun PhysicalRunDescriptor.inputFacts(): Map<String, Pair<Long, String>> = buildMap {
    files.forEach { require(put(it.id, it.size to it.sha256) == null) { "duplicate physical input id" } }
    configurations.forEach {
        require(put(it.fileId, -1L to it.payloadDigest) == null) { "duplicate physical input id" }
    }
    artifacts.forEach {
        require(put(it.fileId, it.size to it.digest) == null) { "duplicate physical input id" }
    }
}

internal fun physicalPreparationFromCarrier(
    runId: String,
    descriptor: PhysicalRunDescriptor,
    sources: Map<String, Path>,
    owner: AutoCloseable,
): FrozenPhysicalRunPreparation {
    require(descriptor.files.map { it.id }.toSet().size == descriptor.files.size) { "duplicate run file id" }
    val expectedIds = descriptor.files.mapTo(linkedSetOf()) { it.id } +
        descriptor.configurations.map { it.fileId } + descriptor.artifacts.map { it.fileId }
    require(expectedIds.size == descriptor.files.size + descriptor.configurations.size + descriptor.artifacts.size) {
        "duplicate physical input id"
    }
    require(sources.keys == expectedIds) { "physical input set differs from descriptor" }
    val manifestFiles = descriptor.files.filter { it.role == FrozenRunFileRole.MANIFEST.name }
    require(manifestFiles.map { it.pluginId }.toSet().size == manifestFiles.size) { "duplicate plugin identity" }
    val manifestByPlugin = manifestFiles
        .associate { it.pluginId to PluginMetadataCodecV2.decodeManifest(Files.readString(sources.getValue(it.id))) }
    val roots = descriptor.modules.groupBy { it.pluginId }.mapValues { (_, modules) ->
        modules.map { it.semanticContentRoot }.distinct().single()
    }
    val identities = manifestByPlugin.mapValues { (pluginId, manifest) ->
        require(manifest.plugin.id == pluginId) { "manifest plugin identity differs from descriptor" }
        PluginPackageIdentity(pluginId, manifest.plugin.versionCode, manifest.target,
            requireNotNull(roots[pluginId]) { "manifest has no included module" })
    }
    val files = descriptor.files.map { file ->
        FrozenRunFile(file.id, identities.getValue(file.pluginId), file.relativePath,
            FrozenRunFileRole.valueOf(file.role), file.size, file.sha256, sources.getValue(file.id))
    }
    val modules = descriptor.modules.map { module ->
        val identity = requireNotNull(identities[module.pluginId]) { "module plugin manifest is missing" }
        val model = requireNotNull(manifestByPlugin[module.pluginId]).modules.singleOrNull { it.id == module.moduleId }
            ?: throw IllegalArgumentException("included module declaration is missing")
        val paths = model.codeRoots + model.nativeLibraries.map { it.path } +
            model.resources.map { it.path } + model.i18n.map { it.path }
        FrozenRunModule(RuntimeModuleId(module.pluginId, module.moduleId), identity, model,
            paths.map { path ->
                files.singleOrNull { it.plugin == identity && it.relativePath == path }?.id
                    ?: throw IllegalArgumentException("included module file is missing")
            })
    }
    val configurations = descriptor.configurations.map { value ->
        val ref = ConfigurationRef<Any>(ConfigurationRecordId(value.recordId),
            ConfigurationTypeId(value.ownerPluginId, value.typeLocalId), value.payloadDigest, value.revision)
        FrozenRunConfiguration(FrozenConfigurationSnapshot(ref, Files.readAllBytes(sources.getValue(value.fileId))),
            PluginTypeId(value.valuePluginId, value.valueModuleId, value.valueClassName))
    }
    val artifacts = descriptor.artifacts.map { value -> CarrierArtifactSnapshot(value, sources.getValue(value.fileId)) }
    return FrozenPhysicalRunPreparation(runId, descriptor.hostApiMajor, descriptor.hostApiMinor,
        PluginRunKind.valueOf(descriptor.kind), ExecutionDomain.valueOf(descriptor.executionDomain), descriptor.locale,
        modules, files, configurations, artifacts, owner)
}

private fun FrozenPhysicalRunPreparation.toDescriptor(): PhysicalRunDescriptor = PhysicalRunDescriptor(
    hostApiMajor = hostApiMajor,
    hostApiMinor = hostApiMinor,
    kind = kind.name,
    executionDomain = executionDomain.name,
    locale = requireCanonicalFrozenLocale(locale),
    modules = modules.map { PhysicalModuleDescriptor(it.plugin.pluginId, it.id.moduleId, it.plugin.semanticContentRoot) },
    files = files.map { PhysicalFileDescriptor(it.id, it.plugin.pluginId, it.relativePath, it.role.name, it.size, it.sha256) },
    configurations = configurations.mapIndexed { index, value ->
        PhysicalConfigurationDescriptor(
            fileId = "configuration:$index",
            recordId = value.snapshot.ref.recordId.value,
            ownerPluginId = value.snapshot.ref.typeId.ownerPluginId,
            typeLocalId = value.snapshot.ref.typeId.localId,
            payloadDigest = value.snapshot.ref.payloadDigest,
            revision = value.snapshot.ref.revision,
            valuePluginId = value.valueType.pluginId,
            valueModuleId = value.valueType.moduleId,
            valueClassName = value.valueType.className,
        )
    },
    artifacts = artifacts.mapIndexed { index, value ->
        PhysicalArtifactDescriptor("artifact:$index", value.ref.id, value.ref.kind, value.digest, value.mediaType, value.size)
    },
)

internal fun requireCanonicalFrozenLocale(value: String): String {
    require(value.isNotBlank()) { "frozen locale is blank" }
    val parsed = Locale.forLanguageTag(value)
    require(parsed.language.isNotBlank() && parsed.toLanguageTag() == value) { "frozen locale is not canonical" }
    return value
}

private class CarrierArtifactSnapshot(
    descriptor: PhysicalArtifactDescriptor,
    path: Path,
) : ArtifactSnapshot {
    override val ref = ArtifactRef(descriptor.id, descriptor.kind, descriptor.digest)
    override val mediaType = descriptor.mediaType
    override val size = descriptor.size
    override val digest = descriptor.digest
    override val source = object : ReadablePayload {
        override fun open(): ArtifactReader {
            val input = Files.newInputStream(path)
            return object : ArtifactReader {
                override val size = descriptor.size
                override fun read(buffer: ByteArray, offset: Int, length: Int): Int = input.read(buffer, offset, length)
                override fun close() = input.close()
            }
        }
    }
    override fun close() = Unit
}
