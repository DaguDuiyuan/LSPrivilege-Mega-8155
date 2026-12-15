package org.lsposed.lsprivilege.firstparty.diagnose.planprovider

import org.lsposed.lsprivilege.firstparty.diagnose.DiagnosePlanDocument
import org.lsposed.lsprivilege.firstparty.diagnose.DiagnosePlanCodec
import org.lsposed.lsprivilege.plugin.api.PluginContext
import org.lsposed.lsprivilege.plugin.api.ProviderDefinition
import org.lsposed.lsprivilege.plugin.api.ResourceProvider
import org.lsposed.lsprivilege.plugin.api.ResourceProviderScope
import org.lsposed.lsprivilege.plugin.api.ResourceType

private val planType = ResourceType("org.lsposed.lsprivilege.firstparty.diagnose.plan", DiagnosePlanCodec)

class DiagnosePlanProviderDefinition(@Suppress("unused") private val pluginContext: PluginContext) :
    ProviderDefinition<DiagnosePlanDocument> {
    override val id: String = "org.lsposed.lsprivilege.firstparty.diagnose.defaultPlan"
    override val resourceType: ResourceType<DiagnosePlanDocument> = planType

    override fun open(context: PluginContext): ResourceProvider<DiagnosePlanDocument> = DefaultDiagnosePlanProvider()
}

private class DefaultDiagnosePlanProvider : ResourceProvider<DiagnosePlanDocument> {
    override suspend fun prepare(scope: ResourceProviderScope<DiagnosePlanDocument>) {
        val uniqueName = "Default checks ${java.util.UUID.randomUUID()}"
        scope.publish(DiagnosePlanDocument.defaultPlan().copy(displayName = uniqueName))
    }
}
