package org.lsposed.lsprivilege.plugin.testkit

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PluginPackageFixture internal constructor(private val manifestSource: String) {
    fun archiveBytes(): ByteArray = ByteArrayOutputStream().also { output ->
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("plugin.conf"))
            zip.write(manifestSource.encodeToByteArray())
            zip.closeEntry()
        }
    }.toByteArray()
}

object PluginPackageFixtures {
    /** A minimal format-v2 package for loader and persisted-selection tests. */
    fun validPackageArchive(): PluginPackageFixture = PluginPackageFixture(
        """
        {"format":2,"apiVersion":2,"plugin":{"groupId":"dev.lsprivilege","pluginId":"fixture","versionCode":1,"versionName":"Fixture"},"target":{"platform":"ANDROID","architecture":"ARM64","minimumPlatformVersion":31},"hostApi":{"major":2,"minMinor":0},"files":[],"main":{"id":"main","loading":"REQUIRED","dependencies":[],"codeRoots":[],"extensionPoints":[],"extensions":[],"nativeLibraries":[],"resources":[],"i18n":[]},"content":[]}
        """.trimIndent(),
    )
}
