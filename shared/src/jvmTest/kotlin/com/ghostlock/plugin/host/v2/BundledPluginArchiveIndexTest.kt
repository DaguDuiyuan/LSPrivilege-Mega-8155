package com.ghostlock.plugin.host.v2

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class BundledPluginArchiveIndexTest {
    @Test
    fun acceptsOnlyPathsAndReturnsArchivePathsInDeclaredOrder() {
        val paths = BundledPluginArchiveIndex.parse(
            """{"archives":["ghostlock-plugins/archives/0000.glplugin.zip","ghostlock-plugins/archives/0001.glplugin.zip"]}""",
        )

        assertEquals(
            listOf(
                "ghostlock-plugins/archives/0000.glplugin.zip",
                "ghostlock-plugins/archives/0001.glplugin.zip",
            ),
            paths,
        )
    }

    @Test
    fun rejectsIdentityMetadataAndUnsafePaths() {
        assertFailsWith<IllegalArgumentException> {
            BundledPluginArchiveIndex.parse(
                """{"archives":["ghostlock-plugins/archives/a.glplugin.zip"],"pluginId":"diagnose"}""",
            )
        }
        assertFailsWith<IllegalArgumentException> {
            BundledPluginArchiveIndex.parse("""{"archives":["ghostlock-plugins/archives/../x.glplugin.zip"]}""")
        }
    }
}
