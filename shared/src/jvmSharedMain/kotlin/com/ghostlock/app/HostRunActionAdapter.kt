package com.ghostlock.app

/** Selects the active Host-owned Attack v2 action, with an explicit legacy fallback. */
object HostRunActionAdapter {
    fun primaryAction(v2RequestRun: (() -> Unit)?, legacyAction: () -> Unit): () -> Unit =
        v2RequestRun ?: legacyAction
}
