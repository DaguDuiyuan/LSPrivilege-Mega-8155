package org.lsposed.lsprivilege

/** Projects only a Ready v2 Host action onto the shared Run button. */
object HostRunActionAdapter {
    fun primaryAction(controller: PluginRunController): () -> Unit =
        if (controller.readiness == PluginRunReadiness.Ready && controller.phase == PluginRunPhase.Idle) {
            controller.requestRun ?: {}
        } else {
            {}
        }
}
