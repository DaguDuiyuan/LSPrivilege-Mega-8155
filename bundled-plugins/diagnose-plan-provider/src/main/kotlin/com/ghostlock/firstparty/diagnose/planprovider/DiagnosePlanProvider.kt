package com.ghostlock.firstparty.diagnose.planprovider

import com.ghostlock.firstparty.diagnose.DiagnosePlanDocument
import com.ghostlock.firstparty.diagnose.DiagnosePlanCodec
import com.ghostlock.plugin.api.v2.PluginContext
import com.ghostlock.plugin.api.v2.ProviderDefinition
import com.ghostlock.plugin.api.v2.ResourceProvider
import com.ghostlock.plugin.api.v2.ResourceProviderScope
import com.ghostlock.plugin.api.v2.ResourceType

private val planType = ResourceType("com.ghostlock.firstparty.diagnose.plan", DiagnosePlanCodec)

class DiagnosePlanProviderDefinition(@Suppress("unused") private val pluginContext: PluginContext) :
    ProviderDefinition<DiagnosePlanDocument> {
    override val id: String = "com.ghostlock.firstparty.diagnose.defaultPlan"
    override val resourceType: ResourceType<DiagnosePlanDocument> = planType

    override fun open(context: PluginContext): ResourceProvider<DiagnosePlanDocument> = DefaultDiagnosePlanProvider()
}

private class DefaultDiagnosePlanProvider : ResourceProvider<DiagnosePlanDocument> {
    override suspend fun prepare(scope: ResourceProviderScope<DiagnosePlanDocument>) {
        scope.publish(DiagnosePlanDocument.defaultPlan())
    }
}
