package org.lsposed.lsprivilege.plugin.host

import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.nio.file.attribute.PosixFilePermissions
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PluginDirectoryReaderRuntimeProfileTest {
    @Test
    fun `android code root jar runtime profile is allowed`() {
        val packageDirectory = packageDirectory(codeRoots = listOf("classes.jar"))
        Files.createDirectories(packageDirectory.resolve("oat"))
        Files.write(packageDirectory.resolve("oat/classes.jar.cur.prof"), byteArrayOf(9, 8, 7))

        PluginDirectoryReader.read(packageDirectory)
    }

    @Test
    fun `nested android code root jar runtime profile is allowed beside its parent`() {
        val packageDirectory = packageDirectory(codeRoots = listOf("modules/nested/classes.jar"))
        Files.createDirectories(packageDirectory.resolve("modules/nested/oat"))
        Files.write(packageDirectory.resolve("modules/nested/oat/classes.jar.cur.prof"), byteArrayOf(9, 8, 7))

        PluginDirectoryReader.read(packageDirectory)
    }

    @Test
    fun `runtime profile for declared non-code jar is not allowed`() {
        val packageDirectory = packageDirectory(resourcePaths = listOf("assets/helper.jar"))
        Files.createDirectories(packageDirectory.resolve("assets/oat"))
        Files.write(packageDirectory.resolve("assets/oat/helper.jar.cur.prof"), byteArrayOf(9, 8, 7))

        assertFailsWith<IllegalArgumentException> { PluginDirectoryReader.read(packageDirectory) }
    }

    @Test
    fun `near-match runtime profile is not allowed`() {
        val packageDirectory = packageDirectory(codeRoots = listOf("classes.jar"))
        Files.createDirectories(packageDirectory.resolve("oat"))
        Files.write(packageDirectory.resolve("oat/classes.jar.cur.prof.extra"), byteArrayOf(9, 8, 7))

        assertFailsWith<IllegalArgumentException> { PluginDirectoryReader.read(packageDirectory) }
    }

    @Test
    fun `non-android code root runtime profile is not allowed`() {
        val packageDirectory = packageDirectory(
            codeRoots = listOf("classes.jar"),
            platform = "DESKTOP_LINUX",
            architecture = "X86_64",
            minimumPlatformVersion = "null",
        )
        Files.createDirectories(packageDirectory.resolve("oat"))
        Files.write(packageDirectory.resolve("oat/classes.jar.cur.prof"), byteArrayOf(9, 8, 7))

        assertFailsWith<IllegalArgumentException> { PluginDirectoryReader.read(packageDirectory) }
    }

    @Test
    fun `runtime profile allowance does not skip declared code root hash validation`() {
        val packageDirectory = packageDirectory(codeRoots = listOf("classes.jar"))
        Files.setPosixFilePermissions(packageDirectory.resolve("classes.jar"), PosixFilePermissions.fromString("rw-r--r--"))
        Files.write(packageDirectory.resolve("classes.jar"), byteArrayOf(0, 1, 2))
        Files.setPosixFilePermissions(packageDirectory.resolve("classes.jar"), PosixFilePermissions.fromString("r--r--r--"))
        Files.createDirectories(packageDirectory.resolve("oat"))
        Files.write(packageDirectory.resolve("oat/classes.jar.cur.prof"), byteArrayOf(9, 8, 7))

        val failure = assertFailsWith<IllegalArgumentException> { PluginDirectoryReader.read(packageDirectory) }
        assertTrue(failure.message.orEmpty().contains("content hash mismatch for classes.jar"))
    }

    private fun packageDirectory(
        codeRoots: List<String> = emptyList(),
        resourcePaths: List<String> = emptyList(),
        platform: String = "ANDROID",
        architecture: String = "ARM64",
        minimumPlatformVersion: String = "31",
    ): Path {
        val root = createTempDirectory("plugin-directory-reader-profile")
        val payloadPaths = (codeRoots + resourcePaths).distinct()
        val payloads = payloadPaths.associateWith { path ->
            Files.createDirectories(root.resolve(path).parent)
            byteArrayOf(path.length.toByte(), 2, 4, 8).also {
                Files.write(root.resolve(path), it)
                if (path in codeRoots) {
                    Files.setPosixFilePermissions(root.resolve(path), PosixFilePermissions.fromString("r--r--r--"))
                }
            }
        }
        val files = payloads.entries.joinToString(",") { (path, bytes) ->
            """{"path":"$path","usage":"${if (path in codeRoots) "code" else "resource"}","sha256":"${sha256(bytes)}"}"""
        }
        val roots = codeRoots.joinToString(",") { "\"$it\"" }
        val resources = resourcePaths.mapIndexed { index, path ->
            """{"id":"resource-$index","path":"$path"}"""
        }.joinToString(",")
        val manifest = """
            {"format":2,"apiVersion":2,
             "plugin":{"groupId":"dev.fixture","pluginId":"profile-fixture","versionCode":1,"versionName":"1"},
             "target":{"platform":"$platform","architecture":"$architecture","minimumPlatformVersion":$minimumPlatformVersion},
             "hostApi":{"major":2,"minMinor":0},"files":[$files],
             "main":{"id":"main","loading":"REQUIRED","dependencies":[],"codeRoots":[$roots],
               "extensionPoints":[],"extensions":[],"nativeLibraries":[],"resources":[$resources],"i18n":[]},"content":[]}
        """.trimIndent()
        Files.writeString(root.resolve("manifest.json"), manifest)
        return root
    }

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { "%02x".format(it) }
}
