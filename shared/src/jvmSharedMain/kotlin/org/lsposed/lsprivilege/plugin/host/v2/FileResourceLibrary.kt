package org.lsposed.lsprivilege.plugin.host.v2

import org.lsposed.lsprivilege.plugin.api.v2.FrozenResourceSnapshot
import org.lsposed.lsprivilege.plugin.api.v2.ResourceLibrary
import org.lsposed.lsprivilege.plugin.api.v2.ResourceRef
import org.lsposed.lsprivilege.plugin.api.v2.ResourceRevision
import org.lsposed.lsprivilege.plugin.api.v2.ResourceType
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.WRITE
import java.util.UUID

/** Persistent, plugin scoped storage for typed ResourceLibrary documents. */
internal class FileResourceLibrary(private val root: Path) : ResourceLibrary {
    private val base = root.toAbsolutePath().normalize()

    override suspend fun <T : Any> commit(type: ResourceType<T>, value: T): ResourceRevision<T> {
        val codec = requireNotNull(type.codec) { "resource type ${type.id} has no codec" }
        val bytes = codec.encode(value)
        val id = UUID.randomUUID().toString()
        val revision = 1L
        val directory = typeDirectory(type, create = true)
        val destination = resourcePath(directory, id, revision)
        val staging = checkedChild(directory, ".$id-${UUID.randomUUID()}.tmp")
        try {
            Files.newOutputStream(staging, CREATE_NEW, WRITE, NOFOLLOW_LINKS).use { it.write(bytes) }
            requireRegularFile(staging)
            try {
                Files.move(staging, destination, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(staging, destination)
            }
            requireRegularFile(destination)
        } finally {
            Files.deleteIfExists(staging)
        }
        return ResourceRevision(ResourceRef(id, revision, type.id))
    }

    override suspend fun <T : Any> read(
        type: ResourceType<T>,
        ref: ResourceRef<T>,
        expectedRevision: Long,
    ): T {
        require(ref.revision == expectedRevision) { "resource revision differs from the selected reference" }
        require(ref.typeId == type.id) { "resource reference belongs to another resource type" }
        val directory = typeDirectory(type)
        val path = resourcePath(directory, ref.id, ref.revision)
        requireRegularFile(path)
        return requireNotNull(type.codec) { "resource type ${type.id} has no codec" }.decode(
            readNoFollow(path),
        )
    }

    override suspend fun freeze(ref: ResourceRef<*>): FrozenResourceSnapshot {
        require(ref.revision > 0) { "resource revision must be positive" }
        val type = ResourceType<Any>(ref.typeId)
        val directory = typeDirectory(type)
        val path = resourcePath(directory, ref.id, ref.revision)
        requireRegularFile(path)
        return FrozenResourceSnapshot(ref, readNoFollow(path))
    }

    private fun <T : Any> typeDirectory(type: ResourceType<T>, create: Boolean = false): Path {
        val safeId = type.id.toByteArray(Charsets.UTF_8).joinToString("") { "%02x".format(it) }
        val directory = checkedChild(base, safeId)
        if (create) {
            Files.createDirectories(base)
            requireDirectory(base)
            Files.createDirectories(directory)
        }
        requireContained(directory)
        requireDirectory(base)
        requireDirectory(directory)
        return directory
    }

    private fun resourcePath(directory: Path, id: String, revision: Long): Path {
        require(CANONICAL_UUID.matches(id)) { "resource id must be a canonical UUID" }
        require(revision > 0) { "resource revision must be positive" }
        return checkedChild(directory, "$id-$revision.resource")
    }

    private fun checkedChild(parent: Path, name: String): Path {
        val normalizedParent = parent.toAbsolutePath().normalize()
        val child = normalizedParent.resolve(name).normalize()
        require(child != normalizedParent && child.parent == normalizedParent) { "resource path escapes its base directory" }
        requireContained(child)
        return child
    }

    private fun requireContained(path: Path) {
        require(path.toAbsolutePath().normalize().startsWith(base)) { "resource path escapes its base directory" }
    }

    private fun requireDirectory(path: Path) {
        require(Files.isDirectory(path, NOFOLLOW_LINKS)) { "resource directory is missing or is not a real directory" }
    }

    private fun requireRegularFile(path: Path) {
        requireContained(path)
        require(!Files.isSymbolicLink(path) && Files.isRegularFile(path, NOFOLLOW_LINKS)) {
            "resource reference is missing or is not a regular file"
        }
    }

    private fun readNoFollow(path: Path): ByteArray =
        Files.newInputStream(path, NOFOLLOW_LINKS).use { it.readBytes() }

    private companion object {
        val CANONICAL_UUID = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}")
    }
}
