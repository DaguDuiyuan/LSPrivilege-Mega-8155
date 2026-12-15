package org.lsposed.lsprivilege.plugin.host

import org.lsposed.lsprivilege.plugin.api.ExactExtensionRef
import org.lsposed.lsprivilege.plugin.api.PluginArchitecture
import org.lsposed.lsprivilege.plugin.api.PluginIdentity
import org.lsposed.lsprivilege.plugin.api.PluginPlatform
import org.lsposed.lsprivilege.plugin.api.PluginRuntimeTarget
import org.lsposed.lsprivilege.plugin.core.ExtensionPointCardinalityModel
import org.lsposed.lsprivilege.plugin.core.ExtensionPointModel
import org.lsposed.lsprivilege.plugin.core.ArchitectureModel
import org.lsposed.lsprivilege.plugin.core.PlatformModel
import org.lsposed.lsprivilege.plugin.core.TargetModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RuntimePointOwnershipTest {
    @Test
    fun sharedPointClassRetainsEveryVersionOwnerIndependentOfLoadOrder() {
        val v1 = point("dev.lsprivilege.shared.contract", 1)
        val v2 = point("dev.lsprivilege.shared.contract", 2)

        val forward = mutableListOf<RuntimePoint>()
        mergeRuntimePointOwner(forward, v1)
        mergeRuntimePointOwner(forward, v2)

        val reverse = mutableListOf<RuntimePoint>()
        mergeRuntimePointOwner(reverse, v2)
        mergeRuntimePointOwner(reverse, v1)

        val enabledV2 = OperationBindingPlan(
            domainEnabledInstallations = listOf(v2.owners.single().plugin),
        )
        assertEquals(setOf(v1.owners.single(), v2.owners.single()), forward.single().owners.toSet())
        assertEquals(forward.single().owners.toSet(), reverse.single().owners.toSet())
        assertTrue(forward.single().isEnabledIn(enabledV2, caller))
        assertTrue(reverse.single().isEnabledIn(enabledV2, caller))
    }

    private fun point(pluginId: String, version: Long): RuntimePoint {
        val identity = PluginPackageIdentity(
            coordinate = org.lsposed.lsprivilege.plugin.api.PluginCoordinate("dev.fixture", pluginId),
            versionCode = version,
            target = TargetModel(PlatformModel.ANDROID, ArchitectureModel.ARM64, 26),
        )
        return RuntimePoint(
            owners = listOf(RuntimeModuleId(identity, "contracts")),
            model = ExtensionPointModel("example.point", "example.Point", null, ExtensionPointCardinalityModel.ONE),
            type = ExampleContract::class.java,
            shape = "ONE:example.Point:true",
        )
    }

    private interface ExampleContract

    private companion object {
        val caller = ExactExtensionRef(
            PluginIdentity(
                org.lsposed.lsprivilege.plugin.api.PluginCoordinate("dev.lsprivilege", "backend"),
                1,
                PluginRuntimeTarget(PluginPlatform.ANDROID, PluginArchitecture.ARM64, 26),
            ),
            "main",
            "lsprivilege.attack",
            "backend",
        )
    }
}
