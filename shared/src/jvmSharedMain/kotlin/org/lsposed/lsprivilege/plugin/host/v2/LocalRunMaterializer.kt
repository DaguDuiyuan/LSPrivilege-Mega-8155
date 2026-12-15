package org.lsposed.lsprivilege.plugin.host.v2

import org.lsposed.lsprivilege.plugin.api.v2.ArtifactRef
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationRef
import org.lsposed.lsprivilege.plugin.api.v2.ExecutionDomain
import org.lsposed.lsprivilege.plugin.core.v2.PluginMetadataCodecV2
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.util.Collections
import java.util.UUID
import java.util.zip.ZipInputStream

data class MaterializedConfiguration(
    val ref: ConfigurationRef<*>,
    val valueType: org.lsposed.lsprivilege.plugin.api.v2.PluginTypeId,
    val path: Path,
)

data class MaterializedArtifact(
    val ref: ArtifactRef,
    val mediaType: String,
    val size: Long,
    val path: Path,
)

data class MaterializedResource(
    val ref: org.lsposed.lsprivilege.plugin.api.v2.ResourceRef<*>,
    val valueType: org.lsposed.lsprivilege.plugin.api.v2.PluginTypeId,
    val path: Path,
)

class MaterializedRunWorkspace internal constructor(
    val runId: String,
    val hostApiMajor: Int,
    val hostApiMinor: Int,
    val kind: PluginRunKind,
    val executionDomain: ExecutionDomain,
    internal val activationDomain: OperationActivationDomain,
    val locale: String,
    val root: Path,
    val modules: List<FrozenRunModule>,
    val files: Map<String, Path>,
    val configurations: List<MaterializedConfiguration>,
    val artifacts: List<MaterializedArtifact>,
    internal val plugins: List<InstalledPluginPackage>,
    internal val operationBindings: OperationBindingPlan,
    val resources: List<MaterializedResource> = emptyList(),
) : AutoCloseable {
    private var closed = false

    @Synchronized
    override fun close() {
        if (closed) return
        deleteTree(root)
        closed = true
    }
}

class LocalRunMaterializer(private val root: Path) {
    internal fun materialize(preparation: FrozenPhysicalRunPreparation): MaterializedRunWorkspace {
        require(preparation.executionDomain == ExecutionDomain.APP_UID) {
            "local run materializer does not provide ${preparation.executionDomain}"
        }
        val owners = preparation.transferOwnersToMaterializer()
        val base = root.toAbsolutePath().normalize()
        val stagingRoot = base.resolve("staging")
        val sessionsRoot = base.resolve("sessions")
        val destination = sessionsRoot.resolve(preparation.runId)
        var staging: Path? = null
        var moved = false
        try {
            Files.createDirectories(stagingRoot)
            Files.createDirectories(sessionsRoot)
            val stagingDirectory = Files.createDirectory(
                stagingRoot.resolve("${preparation.runId}-${UUID.randomUUID()}"),
            ).also { staging = it }
            require(Files.notExists(destination, LinkOption.NOFOLLOW_LINKS)) { "run workspace already exists" }
            val stagingFiles = linkedMapOf<String, Path>()
            preparation.files.forEach { file ->
                verifySource(file.source, file.size, file.sha256)
                val target = pluginPath(stagingDirectory, file.plugin).resolve(file.relativePath).normalize()
                require(target.startsWith(pluginPath(stagingDirectory, file.plugin))) {
                    "run file escapes plugin workspace"
                }
                Files.createDirectories(target.parent)
                Files.copy(file.source, target)
                verifySource(target, file.size, file.sha256)
                sealReadOnly(target)
                stagingFiles[file.id] = target
            }

            val configurations = preparation.configurations.mapIndexed { index, frozen ->
                val target = stagingDirectory.resolve("inputs/configurations/$index.json")
                Files.createDirectories(target.parent)
                Files.write(target, frozen.snapshot.bytes, StandardOpenOption.CREATE_NEW)
                require(runSha256(target) == frozen.snapshot.ref.payloadDigest) {
                    "configuration payload digest changed during materialization"
                }
                sealReadOnly(target)
                MaterializedConfiguration(
                    frozen.snapshot.ref,
                    frozen.valueType,
                    target,
                )
            }

            val artifacts = preparation.artifacts.mapIndexed { index, frozen ->
                val target = stagingDirectory.resolve("inputs/artifacts/$index.bin")
                Files.createDirectories(target.parent)
                frozen.source.open().use { input ->
                    Files.newOutputStream(target, StandardOpenOption.CREATE_NEW).use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var count = 0L
                        while (true) {
                            val read = input.read(buffer, 0, buffer.size)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            count += read
                        }
                        require(count == frozen.size) { "artifact size changed during materialization" }
                    }
                }
                require(runSha256(target) == frozen.digest && frozen.digest == frozen.ref.digest) {
                    "artifact digest changed during materialization"
                }
                sealReadOnly(target)
                MaterializedArtifact(frozen.ref, frozen.mediaType, frozen.size, target)
            }

            val resources = preparation.resources.mapIndexed { index, frozen ->
                val target = stagingDirectory.resolve("inputs/resources/$index.bin")
                Files.createDirectories(target.parent)
                Files.write(target, frozen.bytes, StandardOpenOption.CREATE_NEW)
                sealReadOnly(target)
                MaterializedResource(frozen.ref, frozen.valueType, target)
            }

            try {
                Files.move(stagingDirectory, destination, StandardCopyOption.ATOMIC_MOVE)
            } catch (error: AtomicMoveNotSupportedException) {
                throw IllegalStateException("run workspace does not support atomic commit", error)
            }
            moved = true
            owners.close()

            val finalFiles = stagingFiles.mapValues { (_, path) ->
                destination.resolve(stagingDirectory.relativize(path))
            }
            val finalConfigurations = configurations.map { value ->
                value.copy(path = destination.resolve(stagingDirectory.relativize(value.path)))
            }
            val finalArtifacts = artifacts.map { value ->
                value.copy(path = destination.resolve(stagingDirectory.relativize(value.path)))
            }
            val finalResources = resources.map { value ->
                value.copy(path = destination.resolve(stagingDirectory.relativize(value.path)))
            }
            val plugins = preparation.modules.map(FrozenRunModule::plugin).distinct().map { identity ->
                val directory = pluginPath(destination, identity)
                val manifestSource = Files.readString(directory.resolve("manifest.json"))
                val decoded = PluginMetadataCodecV2.decodeManifest(manifestSource)
                val included = preparation.modules.filter { it.plugin == identity }
                val includedIds = included.mapTo(linkedSetOf()) { it.id.moduleId }
                val admitted = PluginMetadataCodecV2.admitManifestClosure(manifestSource, includedIds) { moduleId, path ->
                    val module = decoded.modules.singleOrNull { it.id == moduleId }
                        ?: return@admitManifestClosure null
                    module.codeRoots.firstNotNullOfOrNull { root ->
                        zipEntry(Files.readAllBytes(directory.resolve(root)), path)
                    }
                }
                val exactIdentity = PluginPackageIdentity.from(admitted)
                require(exactIdentity == identity) { "materialized manifest identity differs from the frozen plugin" }
                included.forEach { frozen ->
                    require(decoded.modules.singleOrNull { it.id == frozen.id.moduleId } == frozen.model) {
                        "materialized module declaration differs from the frozen closure"
                    }
                }
                val expectedPaths = included.flatMapTo(linkedSetOf()) { frozen ->
                    frozen.model.codeRoots +
                        frozen.model.nativeLibraries.map { it.path } +
                        frozen.model.resources.map { it.path } +
                        frozen.model.i18n.map { it.path }
                } + "manifest.json"
                val actualPaths = preparation.files.asSequence()
                    .filter { it.plugin == identity }
                    .mapTo(linkedSetOf(), FrozenRunFile::relativePath)
                require(actualPaths == expectedPaths) {
                    "materialized file closure differs from included module declarations"
                }
                InstalledPluginPackage(identity, directory, admitted)
            }
            return MaterializedRunWorkspace(
                preparation.runId,
                preparation.hostApiMajor,
                preparation.hostApiMinor,
                preparation.kind,
                preparation.executionDomain,
                preparation.activationDomain,
                preparation.locale,
                destination,
                java.util.List.copyOf(preparation.modules),
                Collections.unmodifiableMap(finalFiles),
                java.util.List.copyOf(finalConfigurations),
                java.util.List.copyOf(finalArtifacts),
                java.util.List.copyOf(plugins),
                preparation.operationBindings,
                java.util.List.copyOf(finalResources),
            )
        } catch (error: Throwable) {
            try {
                owners.close()
            } catch (cleanup: Throwable) {
                error.addSuppressed(cleanup)
            }
            try {
                if (moved) deleteTree(destination) else staging?.let(::deleteTree)
            } catch (cleanup: Throwable) {
                error.addSuppressed(cleanup)
            }
            throw error
        }
    }

    private fun pluginPath(base: Path, plugin: PluginPackageIdentity): Path =
        base.resolve("plugins").resolve(plugin.coordinate.groupId).resolve(plugin.coordinate.pluginId).resolve(plugin.directoryName)
}

internal fun validateFrozenPhysicalPreparation(preparation: FrozenPhysicalRunPreparation) {
    require(preparation.modules.isNotEmpty()) { "run module closure must not be empty" }
    require(preparation.modules.map { it.id }.toSet().size == preparation.modules.size) {
        "run module identities must be unique"
    }
    val frozenModuleIds = preparation.modules.mapTo(hashSetOf()) { it.id }
    require(preparation.modules.flatMap { it.resolvedDependencies }.all { it in frozenModuleIds }) {
        "run module dependency closure is incomplete"
    }
    require(preparation.files.map { it.id }.toSet().size == preparation.files.size) { "run file ids must be unique" }
    require(preparation.files.map { it.plugin to it.relativePath }.toSet().size == preparation.files.size) {
        "run plugin paths must be unique"
    }
    preparation.files.forEach { file ->
        require(file.id == fileId(file.plugin, file.relativePath)) { "run file id differs from its source identity" }
    }
    require(preparation.configurations.map { it.snapshot.ref }.toSet().size == preparation.configurations.size) {
        "run configuration refs must be unique"
    }
    require(preparation.configurations.map { it.snapshot.ref.recordId }.toSet().size == preparation.configurations.size) {
        "run configuration record identities must be unique"
    }
    require(preparation.artifacts.map { it.ref }.toSet().size == preparation.artifacts.size) {
        "run artifact refs must be unique"
    }
    require(preparation.artifacts.map { it.ref.id }.toSet().size == preparation.artifacts.size) {
        "run artifact identities must be unique"
    }
    preparation.modules.groupBy { it.plugin }.forEach { (identity, modules) ->
        val pluginFiles = preparation.files.filter { it.plugin == identity }
        val manifestFile = pluginFiles.singleOrNull {
            it.role == FrozenRunFileRole.MANIFEST && it.relativePath == "manifest.json"
        } ?: throw IllegalArgumentException("run plugin must have exactly one manifest")
        val manifestSource = Files.readString(manifestFile.source)
        val decoded = PluginMetadataCodecV2.decodeManifest(manifestSource)
        val includedIds = modules.mapTo(linkedSetOf()) { it.id.moduleId }
        val admitted = PluginMetadataCodecV2.admitManifestClosure(manifestSource, includedIds) { moduleId, path ->
            val module = decoded.modules.singleOrNull { it.id == moduleId } ?: return@admitManifestClosure null
            module.codeRoots.firstNotNullOfOrNull { root ->
                val codeRoot = pluginFiles.singleOrNull { it.relativePath == root }
                    ?: throw IllegalArgumentException("run module code root is missing")
                zipEntry(Files.readAllBytes(codeRoot.source), path)
            }
        }
        require(PluginPackageIdentity.from(admitted) == identity) { "run manifest identity differs from frozen plugin" }
        modules.forEach { frozen ->
            require(frozen.id.plugin == identity) { "run module identity differs from frozen plugin" }
            require(decoded.modules.singleOrNull { it.id == frozen.id.moduleId } == frozen.model) {
                "run module declaration differs from manifest"
            }
            val expectedPaths = frozen.model.codeRoots +
                frozen.model.nativeLibraries.map { it.path } +
                frozen.model.resources.map { it.path } +
                frozen.model.i18n.map { it.path }
            val expectedFileIds = expectedPaths.mapTo(linkedSetOf()) { fileId(identity, it) }
            require(frozen.fileIds.toSet() == expectedFileIds && frozen.fileIds.size == expectedFileIds.size) {
                "run module file association differs from declaration"
            }
        }
        val expectedPaths = modules.flatMapTo(linkedSetOf()) { frozen ->
            frozen.model.codeRoots + frozen.model.nativeLibraries.map { it.path } +
                frozen.model.resources.map { it.path } + frozen.model.i18n.map { it.path }
        } + "manifest.json"
        require(pluginFiles.mapTo(linkedSetOf()) { it.relativePath } == expectedPaths) {
            "run file closure differs from included module declarations"
        }
    }
    require(preparation.files.map { it.plugin }.toSet() == preparation.modules.map { it.plugin }.toSet()) {
        "run file and module plugin closures differ"
    }
}

private fun zipEntry(bytes: ByteArray, expected: String): ByteArray? =
    ZipInputStream(bytes.inputStream()).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: return@use null
            if (!entry.isDirectory && entry.name == expected) return@use zip.readBytes()
            zip.closeEntry()
        }
        @Suppress("UNREACHABLE_CODE")
        null
    }

private fun verifySource(path: Path, size: Long, digest: String) {
    require(Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) && !Files.isSymbolicLink(path)) {
        "run payload is not a regular non-symbolic file"
    }
    require(Files.size(path) == size) { "run payload size changed before materialization" }
    require(runSha256(path) == digest) { "run payload digest changed before materialization" }
}

private fun sealReadOnly(path: Path) {
    try {
        val permissions = Files.getPosixFilePermissions(path).filterNotTo(linkedSetOf()) {
            it.name.endsWith("WRITE")
        }
        Files.setPosixFilePermissions(path, permissions)
    } catch (_: UnsupportedOperationException) {
        check(path.toFile().setWritable(false, false)) { "cannot seal run payload read-only" }
    }
}

internal fun runSha256(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

internal fun runSha256(path: Path): String {
    val digest = MessageDigest.getInstance("SHA-256")
    Files.newInputStream(path).use { input ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
