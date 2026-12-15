package org.lsposed.lsprivilege.plugin.host

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class BundledPluginArchiveIndexTest {
    @Test
    fun acceptsOnlyPathsAndReturnsArchivePathsInDeclaredOrder() {
        val paths = BundledPluginArchiveIndex.parse(
            """{"archives":["lsprivilege-plugins/archives/0000.glplugin.zip","lsprivilege-plugins/archives/0001.glplugin.zip"]}""",
        )

        assertEquals(
            listOf(
                "lsprivilege-plugins/archives/0000.glplugin.zip",
                "lsprivilege-plugins/archives/0001.glplugin.zip",
            ),
            paths,
        )
    }

    @Test
    fun rejectsIdentityMetadataAndUnsafePaths() {
        assertFailsWith<IllegalArgumentException> {
            BundledPluginArchiveIndex.parse(
                """{"archives":["lsprivilege-plugins/archives/a.glplugin.zip"],"pluginId":"diagnose"}""",
            )
        }
        assertFailsWith<IllegalArgumentException> {
            BundledPluginArchiveIndex.parse("""{"archives":["lsprivilege-plugins/archives/../x.glplugin.zip"]}""")
        }
    }

    @Test
    fun rejectsDuplicateArchivePaths() {
        assertFailsWith<IllegalArgumentException> {
            BundledPluginArchiveIndex.parse(
                """{"archives":["lsprivilege-plugins/archives/a.glplugin.zip","lsprivilege-plugins/archives/a.glplugin.zip"]}""",
            )
        }
    }
}
