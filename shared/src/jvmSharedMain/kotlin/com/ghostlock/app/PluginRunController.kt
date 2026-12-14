package com.ghostlock.app

/** Host runtime readiness and action projected to the shared Run button. */
data class PluginRunController(
    val readiness: PluginRunReadiness,
    val phase: PluginRunPhase,
    val reason: String? = null,
    val requestRun: (() -> Unit)? = null,
)

enum class PluginRunReadiness { Loading, NoAttackSelected, Ready, Unavailable }
enum class PluginRunPhase { Idle, Running, Outcome, InfrastructureFailure }
