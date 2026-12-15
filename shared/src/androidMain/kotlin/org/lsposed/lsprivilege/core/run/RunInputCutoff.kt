package org.lsposed.lsprivilege.core.run

import org.lsposed.lsprivilege.plugin.core.PluginPackageIdentity
import org.lsposed.lsprivilege.domain.finish.FinishDefinition
import org.lsposed.lsprivilege.domain.payload.PayloadDefinition
import kotlinx.coroutines.Deferred

/** Exact installed package reference retained by the Android RunHost request carrier. */
data class PluginObjectRef(
    val packageIdentity: PluginPackageIdentity,
    val variant: String,
    val versionCode: Long,
    val minAndroidSdk: Int,
)

/**
 * Exact actor-cutoff handles captured synchronously by one run action.
 *
 * @property backendKey Stable backend key bound to both snapshots.
 * @property pluginObjectRef Exact immutable package object from the same accepted catalog generation.
 * @property payload Immutable Payload transaction result.
 * @property finish Immutable Finish transaction result.
 */
class RunInputCutoff constructor(
    val backendKey: String,
    val pluginObjectRef: PluginObjectRef,
    val payload: Deferred<PayloadDefinition>,
    val finish: Deferred<FinishDefinition>,
)
