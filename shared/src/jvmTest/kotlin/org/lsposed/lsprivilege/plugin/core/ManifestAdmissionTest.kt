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
            "lsprivilege.configurationType",
            "lsprivilege.configurationImporter",
            "lsprivilege.configurationExporter",
        )

        retired.forEach { point ->
            val source = manifest("""{"point":"$point","id":"legacy","properties":{}}""")
            assertFailsWith<IllegalArgumentException>(point) {
                PluginMetadataCodec.decodeManifest(source)
            }
        }
    }

    @Test
    fun `source manifest cannot declare source kind or a second UI factory`() {
        val unknownSourceKind = manifest(
            """{"point":"lsprivilege.configurationSource","id":"source","implementationClass":"fixture.SourceFactory","properties":{"outputKind":"ARTIFACT","artifactKind":"symbols","domains":["APP_UID"],"sourceKind":"BUILTIN"}}""",
        )
        val sourceKindFailure = assertFailsWith<IllegalArgumentException> {
            PluginMetadataCodec.decodeManifest(unknownSourceKind)
        }
        assertTrue(sourceKindFailure.message.orEmpty().contains("sourceKind"))

        val duplicateFactory = manifest(
            """{"point":"lsprivilege.configurationSource","id":"source","implementationClass":"fixture.SourceFactory","properties":{"outputKind":"ARTIFACT","artifactKind":"symbols","domains":["APP_UID"],"uiFactoryClass":"fixture.SourceUi"}}""",
        )
        val secondFactoryFailure = assertFailsWith<IllegalArgumentException> {
            PluginMetadataCodec.decodeManifest(duplicateFactory)
        }
        assertTrue(secondFactoryFailure.message.orEmpty().contains("uiFactoryClass"))
    }

    private fun manifest(extension: String): String =
        """
        {"format":2,"apiVersion":2,"plugin":{"groupId":"fixture.sdk","pluginId":"fixture.sdk","versionCode":1,"versionName":"Fixture"},"target":{"platform":"ANDROID","architecture":"ARM64","minimumPlatformVersion":31},"hostApi":{"major":2,"minMinor":0},"files":[],"main":{"id":"main","loading":"REQUIRED","dependencies":[],"codeRoots":[],"extensionPoints":[],"extensions":[$extension],"nativeLibraries":[],"resources":[],"i18n":[]},"content":[]}
        """.trimIndent()
}
