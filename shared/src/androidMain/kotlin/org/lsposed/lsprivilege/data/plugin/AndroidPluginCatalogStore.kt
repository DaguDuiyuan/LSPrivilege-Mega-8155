package org.lsposed.lsprivilege.data.plugin

import android.os.Build
import android.system.Os
import android.system.OsConstants
import android.util.AtomicFile
import org.lsposed.lsprivilege.plugin.core.PluginCatalogSnapshot
import org.lsposed.lsprivilege.plugin.core.PluginMetadataCodec
import org.lsposed.lsprivilege.plugin.core.PluginPackageManifest
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermission
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.ReentrantLock
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.concurrent.withLock

/** One package reopened from its coordinate path and fully reverified. */
internal data class StoredPluginObject(
    val file: File,
    val verified: VerifiedPluginArchive,
    internal val generation: String? = null,
)

@Serializable
private data class PersistedPluginCatalog(
    val storageVersion: Int,
    val snapshot: PluginCatalogSnapshot,
    val objects: List<PersistedPluginObject>,
)

@Serializable
private data class PersistedPluginObject(
    val publisherId: String,
    val packageId: String,
    val variant: String,
    val versionCode: Long,
    val generation: String,
)

/**
 * Sole physical owner of the app-private plugin catalog.
 *
 * Package files are published before the AtomicFile catalog can reference them. Every read used for
 * a READY publication reopens and verifies each declared file; a coordinate path is never treated
 * as proof of its bytes.
 */
internal class AndroidPluginCatalogStore(
    private val rootDirectory: File,
    private val verifier: AndroidPluginArchiveVerifier = AndroidPluginArchiveVerifier(),
) {
    private val objectsDirectory = File(rootDirectory, "objects")
    private val stagingDirectory = File(rootDirectory, "staging")
    private val catalogFile = AtomicFile(File(rootDirectory, "catalog.json"))
    private val rootLock = locks.computeIfAbsent(rootDirectory.canonicalFile.path) { ReentrantLock() }
    private val pendingObjects = LinkedHashMap<String, StoredPluginObject>()
    private val stateJson = Json { encodeDefaults = true; explicitNulls = true; ignoreUnknownKeys = false }

    internal var beforeCatalogCommitForTest: (() -> Unit)? = null

    /** Serializes asset validation, package staging, catalog commit and orphan recovery. */
    internal fun <T> transaction(block: () -> T): T = rootLock.withLock {
        ensureLayout()
        collectUnreferencedObjects(readPersistedState())
        pendingObjects.clear()
        try {
            val result = block()
            val committed = readPersistedState()
            collectUnreferencedObjects(committed)
            result
        } catch (error: Throwable) {
            pendingObjects.clear()
            collectUnreferencedObjects(readPersistedState())
            throw error
        } finally {
            pendingObjects.clear()
        }
    }

    /** Loads the committed catalog and reverifies every referenced immutable object. */
    fun readVerifiedSnapshot(): PluginCatalogSnapshot = rootLock.withLock {
        ensureLayout()
        val state = readPersistedState()
        state.snapshot.activeRecords.forEach { record ->
            val stored = reopenVerifiedObject(record.manifest, state)
            require(stored.verified.manifest == record.manifest.normalized()) {
                "stored plugin manifest does not match catalog projection"
            }
        }
        state.snapshot
    }

    /**
     * Streams, fsyncs and verifies one candidate before publishing it as a 0400 object.
     *
     * Packages with the same publisher, package, variant and version use one coordinate path.
     * Content changes update that path after per-file integrity verification.
     */
    fun installObject(source: InputStream): StoredPluginObject = rootLock.withLock {
        ensureLayout()
        val token = UUID.randomUUID().toString()
        val staged = File(stagingDirectory, "$token.glplugin.zip")
        val scratch = File(stagingDirectory, "$token.scratch")
        require(scratch.mkdir()) { "cannot create plugin verification scratch directory" }
        try {
            writeExclusive(staged, source)
            val candidate = verifier.verify(staged, scratch)
            val key = coordinateKey(candidate.manifest)
            pendingObjects[key]?.let { pending ->
                if (pending.verified.manifest == candidate.manifest) {
                    require(staged.delete()) { "cannot remove redundant staged plugin package" }
                    return@withLock pending
                }
            }
            val current = readPersistedState()
            current.snapshot.activeRecords.firstOrNull { sameCoordinate(it.manifest, candidate.manifest) }?.let { record ->
                val active = reopenVerifiedObject(record.manifest, current)
                if (active.verified.manifest == candidate.manifest) {
                    require(staged.delete()) { "cannot remove redundant staged plugin package" }
                    return@withLock active
                }
            }
            val generation = UUID.randomUUID().toString()
            val target = objectFile(candidate.manifest, generation)
            ensureObjectDirectory(candidate.manifest, create = true)
            ensureDirectory(requireNotNull(target.parentFile))
            applyMode(staged, OBJECT_MODE)
            Files.move(staged.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
            fsyncDirectory(requireNotNull(target.parentFile))
            val published = reopenFile(target, candidate.manifest)
            require(published.verified.manifest == candidate.manifest) {
                "published plugin object changed before reopen verification"
            }
            pendingObjects[key] = published.copy(generation = generation)
            pendingObjects.getValue(key)
        } finally {
            if (staged.exists()) staged.delete()
            deleteScratchDirectory(scratch)
        }
    }

    /** Atomically commits one already-normalized snapshot after all referenced objects verify. */
    fun commit(snapshot: PluginCatalogSnapshot) = rootLock.withLock {
        ensureLayout()
        val normalized = snapshot.normalized()
        val current = readPersistedState()
        val generations = LinkedHashMap<String, String>()
        normalized.activeRecords.forEach { record ->
            val key = coordinateKey(record.manifest)
            val staged = pendingObjects[key]
            val generation = staged?.generation ?: current.generationFor(record.manifest)
                ?: throw IllegalArgumentException("catalog record has no internal package generation")
            val stored = if (staged != null) {
                reopenFile(staged.file, record.manifest).copy(generation = staged.generation)
            } else {
                reopenVerifiedObject(record.manifest, current)
            }
            require(stored.verified.manifest == record.manifest) {
                "cannot commit a catalog projection that differs from its object"
            }
            generations[key] = generation
        }
        val objectRefs = normalized.activeRecords.map { record ->
            val key = coordinateKey(record.manifest)
            val generation = generations[key]
                ?: throw IllegalArgumentException("catalog record has no committed package generation")
            PersistedPluginObject(
                record.manifest.publisherId,
                record.manifest.packageId,
                record.manifest.variant,
                record.manifest.versionCode,
                generation,
            )
        }
        val bytes = stateJson.encodeToString(
            PersistedPluginCatalog(STORAGE_VERSION, normalized, objectRefs),
        ).encodeToByteArray()
        beforeCatalogCommitForTest?.invoke()
        val output = catalogFile.startWrite()
        try {
            output.write(bytes)
            output.flush()
            catalogFile.finishWrite(output)
        } catch (problem: Throwable) {
            catalogFile.failWrite(output)
            throw problem
        }
        applyMode(catalogFile.baseFile, CATALOG_MODE)
        fsyncDirectory(rootDirectory)
        pendingObjects.keys.removeAll(generations.keys)
    }

    /** Removes only regular package files not referenced by [snapshot]. */
    fun deleteUnreferencedObjects(snapshot: PluginCatalogSnapshot) = rootLock.withLock {
        ensureLayout()
        val state = readPersistedState()
        require(state.snapshot == snapshot.normalized()) { "cannot collect against a stale catalog snapshot" }
        collectUnreferencedObjects(state)
    }

    private fun collectUnreferencedObjects(state: CatalogState) {
        val referenced = state.snapshot.activeRecords.mapTo(mutableSetOf()) { record ->
            state.objectFile(record.manifest, objectsDirectory).canonicalFile
        }
        objectsDirectory.walkTopDown().filter { it.isFile && it.name.endsWith(".glplugin.zip") }.forEach { candidate ->
            if (candidate.canonicalFile !in referenced) {
                require(Files.isRegularFile(candidate.toPath(), LinkOption.NOFOLLOW_LINKS)) {
                    "plugin object candidate is not a regular file"
                }
                Files.delete(candidate.toPath())
            }
        }
        fsyncDirectory(objectsDirectory)
    }

    /** Reopens one package coordinate and repeats format, CRC and per-file hash checks. */
    internal fun reopenVerifiedObject(manifest: PluginPackageManifest): StoredPluginObject = rootLock.withLock {
        pendingObjects[coordinateKey(manifest)]?.let {
            return@withLock reopenFile(it.file, manifest).copy(generation = it.generation)
        }
        reopenVerifiedObject(manifest, readPersistedState())
    }

    internal fun reopenVerifiedObject(
        publisherId: String,
        packageId: String,
        variant: String,
        versionCode: Long,
    ): StoredPluginObject = rootLock.withLock {
        val state = readPersistedState()
        val manifest = state.snapshot.activeRecords.map { it.manifest }.singleOrNull {
            it.publisherId == publisherId && it.packageId == packageId &&
                it.variant == variant && it.versionCode == versionCode
        } ?: throw IllegalArgumentException("plugin coordinate is not active in the catalog")
        pendingObjects[coordinateKey(manifest)]?.let {
            return@withLock reopenFile(it.file, manifest).copy(generation = it.generation)
        }
        reopenVerifiedObject(manifest, state)
    }

    private fun reopenVerifiedObject(manifest: PluginPackageManifest, state: CatalogState): StoredPluginObject {
        val file = state.objectFile(manifest, objectsDirectory)
        ensureObjectDirectory(requireNotNull(file.parentFile), create = false)
        require(Files.isRegularFile(file.toPath(), LinkOption.NOFOLLOW_LINKS)) {
            "catalog plugin object is missing or not a regular file"
        }
        requireObjectMode(file)
        return reopenFile(file, manifest)
    }

    private fun reopenFile(file: File, expected: PluginPackageManifest): StoredPluginObject {
        val scratch = File(stagingDirectory, "reopen-${UUID.randomUUID()}.scratch")
        require(scratch.mkdir()) { "cannot create plugin reopen scratch directory" }
        return try {
            val verified = verifier.verify(file, scratch)
            require(sameCoordinate(verified.manifest, expected)) {
                "catalog package path differs from verified manifest coordinate"
            }
            StoredPluginObject(file, verified)
        } finally {
            deleteScratchDirectory(scratch)
        }
    }

    private fun ensureLayout() {
        ensureDirectory(rootDirectory)
        ensureDirectory(objectsDirectory)
        ensureDirectory(stagingDirectory)
    }

    private fun ensureDirectory(directory: File) {
        if (!Files.exists(directory.toPath(), LinkOption.NOFOLLOW_LINKS)) {
            Files.createDirectory(directory.toPath())
        }
        require(Files.isDirectory(directory.toPath(), LinkOption.NOFOLLOW_LINKS)) {
            "plugin catalog path is not a directory: ${directory.name}"
        }
        applyMode(directory, DIRECTORY_MODE)
    }

    private fun objectFile(manifest: PluginPackageManifest, generation: String): File =
        File(objectCoordinateDirectory(manifest), "$generation.glplugin.zip")

    private fun objectCoordinateDirectory(manifest: PluginPackageManifest): File = File(
        File(File(File(objectsDirectory, manifest.publisherId), manifest.packageId), manifest.variant),
        manifest.versionCode.toString(),
    )

    private fun ensureObjectDirectory(manifest: PluginPackageManifest, create: Boolean) {
        ensureObjectDirectory(objectCoordinateDirectory(manifest), create)
    }

    private fun ensureObjectDirectory(targetDirectory: File, create: Boolean) {
        val relative = objectsDirectory.toPath().relativize(targetDirectory.toPath())
        require(relative.nameCount == 4) { "plugin package coordinate path is invalid" }
        var current = objectsDirectory
        repeat(relative.nameCount) { index ->
            current = File(current, relative.getName(index).toString())
            if (create) ensureDirectory(current)
            else require(Files.isDirectory(current.toPath(), LinkOption.NOFOLLOW_LINKS)) {
                "plugin package coordinate directory is missing or unsafe"
            }
        }
    }

    private fun sameCoordinate(
        manifest: PluginPackageManifest,
        publisherId: String,
        packageId: String,
        variant: String,
        versionCode: Long,
    ): Boolean = manifest.publisherId == publisherId && manifest.packageId == packageId &&
        manifest.variant == variant && manifest.versionCode == versionCode

    private fun sameCoordinate(first: PluginPackageManifest, second: PluginPackageManifest): Boolean =
        sameCoordinate(first, second.publisherId, second.packageId, second.variant, second.versionCode)

    private fun coordinateKey(manifest: PluginPackageManifest): String =
        "${manifest.publisherId}/${manifest.packageId}/${manifest.variant}/${manifest.versionCode}"

    private fun readPersistedState(): CatalogState {
        val source = if (!catalogFile.baseFile.exists()) return CatalogState(PluginCatalogSnapshot.empty(), emptyList())
        else catalogFile.openRead().use(FileInputStream::readBytes).decodeToString()
        val state = try {
            stateJson.decodeFromString<PersistedPluginCatalog>(source)
        } catch (error: Exception) {
            throw IllegalArgumentException("invalid internal plugin catalog state", error)
        }
        require(state.storageVersion == STORAGE_VERSION) { "unsupported plugin catalog storage version" }
        val normalized = state.snapshot.normalized()
        val expectedCoordinates = normalized.activeRecords.mapTo(linkedSetOf<String>()) {
            coordinateKey(it.manifest)
        }
        require(state.objects.mapTo(linkedSetOf<String>()) { coordinateKey(it) } == expectedCoordinates) {
            "internal package generations differ from active catalog coordinates"
        }
        state.objects.forEach { value ->
            require(Regex("[0-9a-f-]{36}").matches(value.generation)) {
                "invalid package generation token"
            }
        }
        return CatalogState(normalized, state.objects)
    }

    private fun coordinateKey(value: PersistedPluginObject): String =
        "${value.publisherId}/${value.packageId}/${value.variant}/${value.versionCode}"

    private data class CatalogState(
        val snapshot: PluginCatalogSnapshot,
        val objects: List<PersistedPluginObject>,
    ) {
        fun generationFor(manifest: PluginPackageManifest): String? = objects.singleOrNull {
            it.publisherId == manifest.publisherId && it.packageId == manifest.packageId &&
                it.variant == manifest.variant && it.versionCode == manifest.versionCode
        }?.generation

        fun objectFile(manifest: PluginPackageManifest, objectsDirectory: File): File {
            val generation = requireNotNull(generationFor(manifest)) {
                "catalog coordinate has no internal package generation"
            }
            val coordinate = File(
                File(File(File(objectsDirectory, manifest.publisherId), manifest.packageId), manifest.variant),
                manifest.versionCode.toString(),
            )
            return File(coordinate, "$generation.glplugin.zip")
        }
    }

    private fun writeExclusive(target: File, source: InputStream) {
        val descriptor = Os.open(
            target.absolutePath,
            OsConstants.O_CREAT or OsConstants.O_EXCL or OsConstants.O_WRONLY or
                OsConstants.O_CLOEXEC or OsConstants.O_NOFOLLOW,
            STAGING_MODE,
        )
        try {
            FileOutputStream(descriptor).use { output ->
                val buffer = ByteArray(STREAM_BUFFER_BYTES)
                while (true) {
                    val count = source.read(buffer)
                    if (count < 0) break
                    if (count == 0) continue
                    output.write(buffer, 0, count)
                }
                output.flush()
                output.fd.sync()
            }
        } catch (problem: Throwable) {
            target.delete()
            throw problem
        }
    }

    private fun requireObjectMode(file: File) {
        val mode = if (Build.FINGERPRINT == "robolectric") {
            (Files.getAttribute(file.toPath(), "unix:mode", LinkOption.NOFOLLOW_LINKS) as Number)
                .toInt()
        } else {
            Os.lstat(file.absolutePath).st_mode
        }
        require(mode and OsConstants.S_IFMT == OsConstants.S_IFREG) {
            "catalog plugin object is not a regular file"
        }
        require(mode and 0b111111111 == OBJECT_MODE) {
            "catalog plugin object mode must be 0400"
        }
    }

    /** Applies Android mode and mirrors it on Robolectric's host filesystem. */
    private fun applyMode(file: File, mode: Int) {
        Os.chmod(file.absolutePath, mode)
        if (Build.FINGERPRINT == "robolectric") {
            Files.setPosixFilePermissions(file.toPath(), mode.toPermissions())
        }
    }

    private fun fsyncDirectory(directory: File) {
        if (Build.FINGERPRINT == "robolectric") return
        val descriptor = Os.open(
            directory.absolutePath,
            OsConstants.O_RDONLY or OsConstants.O_CLOEXEC or OsConstants.O_NOFOLLOW,
            0,
        )
        try {
            Os.fsync(descriptor)
        } finally {
            Os.close(descriptor)
        }
    }

    private fun deleteScratchDirectory(directory: File) {
        directory.listFiles().orEmpty().forEach { child ->
            require(child.isFile && child.delete()) { "cannot remove plugin verifier scratch entry" }
        }
        if (directory.exists()) require(directory.delete()) { "cannot remove plugin verifier scratch directory" }
    }

    private fun Int.toPermissions(): Set<PosixFilePermission> = buildSet {
        if (this@toPermissions and 0b100000000 != 0) add(PosixFilePermission.OWNER_READ)
        if (this@toPermissions and 0b010000000 != 0) add(PosixFilePermission.OWNER_WRITE)
        if (this@toPermissions and 0b001000000 != 0) add(PosixFilePermission.OWNER_EXECUTE)
        if (this@toPermissions and 0b000100000 != 0) add(PosixFilePermission.GROUP_READ)
        if (this@toPermissions and 0b000010000 != 0) add(PosixFilePermission.GROUP_WRITE)
        if (this@toPermissions and 0b000001000 != 0) add(PosixFilePermission.GROUP_EXECUTE)
        if (this@toPermissions and 0b000000100 != 0) add(PosixFilePermission.OTHERS_READ)
        if (this@toPermissions and 0b000000010 != 0) add(PosixFilePermission.OTHERS_WRITE)
        if (this@toPermissions and 0b000000001 != 0) add(PosixFilePermission.OTHERS_EXECUTE)
    }

    private companion object {
        val locks = ConcurrentHashMap<String, ReentrantLock>()
        const val STORAGE_VERSION = 1
        const val STREAM_BUFFER_BYTES = 16 * 1024
        const val DIRECTORY_MODE = 0b111000000
        const val STAGING_MODE = 0b110000000
        const val OBJECT_MODE = 0b100000000
        const val CATALOG_MODE = 0b110000000
    }
}
