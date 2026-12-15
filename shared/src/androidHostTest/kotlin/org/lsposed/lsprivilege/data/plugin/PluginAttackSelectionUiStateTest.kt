package org.lsposed.lsprivilege.data.plugin

import org.lsposed.lsprivilege.plugin.api.v2.ExactExtensionRef
import org.lsposed.lsprivilege.plugin.api.v2.PluginArchitecture
import org.lsposed.lsprivilege.plugin.api.v2.PluginCoordinate
import org.lsposed.lsprivilege.plugin.api.v2.PluginIdentity
import org.lsposed.lsprivilege.plugin.api.v2.PluginPlatform
import org.lsposed.lsprivilege.plugin.api.v2.PluginRuntimeTarget
import org.lsposed.lsprivilege.plugin.host.v2.AttackRuntimeEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PluginAttackSelectionUiStateTest {
    @Test
    fun noCandidatesCanBePresentedWithoutChoosingAnAttack() {
        assertTrue(PluginAttackSelectionUiState(emptyList()).isEmpty)
    }

    @Test
    fun multipleCandidatesKeepExactPluginVersionAndRequireExplicitSelection() {
        val first = entry("attack-one", "group.one", "plugin-one", 1)
        val second = entry("attack-two", "group.two", "plugin-two", 8)
        val state = PluginAttackSelectionUiState(listOf(first, second))

        assertFalse(state.isEmpty)
        assertEquals(second.exactRef, state.requireCandidate(second.exactRef).exactRef)
        assertEquals("attack-two · group.two:plugin-two v8", state.label(second))
        assertFailsWith<IllegalStateException> {
            state.requireCandidate(entry("not-shown", "other", "plugin", 1).exactRef)
        }
    }

    private fun entry(id: String, groupId: String, pluginId: String, versionCode: Long) =
        AttackRuntimeEntry(
            id,
            ExactExtensionRef(
                plugin = PluginIdentity(
                    PluginCoordinate(groupId, pluginId),
                    versionCode,
                    PluginRuntimeTarget(PluginPlatform.ANDROID, PluginArchitecture.ARM64, 26),
                ),
                moduleId = "main",
                extensionPointId = "lsprivilege.attack",
                extensionId = id,
            ),
        )
}
