package com.ghostlock.plugin.host.v2

import com.ghostlock.plugin.api.v2.ExactExtensionRef
import com.ghostlock.plugin.api.v2.PluginArchitecture
import com.ghostlock.plugin.api.v2.PluginIdentity
import com.ghostlock.plugin.api.v2.PluginPlatform
import com.ghostlock.plugin.api.v2.PluginRuntimeTarget
import com.ghostlock.plugin.core.v2.ExtensionPointCardinalityModel
import com.ghostlock.plugin.core.v2.ExtensionPointModel
import com.ghostlock.plugin.core.v2.ArchitectureModel
import com.ghostlock.plugin.core.v2.PlatformModel
import com.ghostlock.plugin.core.v2.TargetModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RuntimePointOwnershipTest {
    @Test
    fun sharedPointClassRetainsEveryVersionOwnerIndependentOfLoadOrder() {
        val v1 = point("dev.ghostlock.shared.contract", 1)
        val v2 = point("dev.ghostlock.shared.contract", 2)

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
            coordinate = com.ghostlock.plugin.api.v2.PluginCoordinate("dev.fixture", pluginId),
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
                com.ghostlock.plugin.api.v2.PluginCoordinate("dev.ghostlock", "backend"),
                1,
                PluginRuntimeTarget(PluginPlatform.ANDROID, PluginArchitecture.ARM64, 26),
            ),
            "main",
            "ghostlock.attack",
            "backend",
        )
    }
}
