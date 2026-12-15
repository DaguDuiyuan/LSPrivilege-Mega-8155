package org.lsposed.lsprivilege.plugin.core

import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ManifestAdmissionTest {
    @Test
    fun `replacement manifest rejects every retired business point`() {
        val retired = listOf(
            "lsprivilege.backend",
            "lsprivilege.preparationTool",
            "lsprivilege.extractor",
            "lsprivilege.customExecutor",
        )

        retired.forEach { point ->
            val source = manifest("""{"point":"$point","id":"legacy","properties":{}}""")
            assertFailsWith<IllegalArgumentException>(point) {
                PluginMetadataCodec.decodeManifest(source)
            }
        }
    }

    private fun manifest(extension: String): String =
        """
        {"format":2,"apiVersion":2,"plugin":{"groupId":"fixture.sdk","pluginId":"fixture.sdk","versionCode":1,"versionName":"Fixture"},"target":{"platform":"ANDROID","architecture":"ARM64","minimumPlatformVersion":31},"hostApi":{"major":2,"minMinor":0},"files":[],"main":{"id":"main","loading":"REQUIRED","dependencies":[],"codeRoots":[],"extensionPoints":[],"extensions":[$extension],"nativeLibraries":[],"resources":[],"i18n":[]},"content":[]}
        """.trimIndent()
}
