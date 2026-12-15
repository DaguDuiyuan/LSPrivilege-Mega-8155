package com.ghostlock.app.data.plugin

import com.ghostlock.plugin.api.v2.ExactExtensionRef
import com.ghostlock.plugin.host.v2.AttackRuntimeEntry

/** Exact candidates shown while the Host has a loaded runtime but no saved Attack activation. */
internal data class PluginAttackSelectionUiState(
    val entries: List<AttackRuntimeEntry>,
) {
    val isEmpty: Boolean get() = entries.isEmpty()

    fun requireCandidate(ref: ExactExtensionRef): AttackRuntimeEntry =
        entries.singleOrNull { it.exactRef == ref }
            ?: error("selected Attack is not one of the displayed exact candidates")

    fun label(entry: AttackRuntimeEntry): String {
        requireCandidate(entry.exactRef)
        val plugin = entry.exactRef.plugin
        return "${entry.id} · ${plugin.coordinate.groupId}:${plugin.coordinate.pluginId} v${plugin.versionCode}"
    }
}
