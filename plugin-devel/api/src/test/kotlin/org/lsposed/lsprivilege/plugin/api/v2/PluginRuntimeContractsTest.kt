package org.lsposed.lsprivilege.plugin.api.v2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class PluginRuntimeContractsTest {
    @Test
    fun `runtime keys preserve exact JVM class identity`() {
        val point = ExtensionPointName("dev.fixture.point", Contract::class.java)

        assertSame(Contract::class.java, point.type)
    }

    @Test
    fun `failure identity cannot cross plugin ownership`() {
        val target = PluginRuntimeTarget(PluginPlatform.ANDROID, PluginArchitecture.ARM64, 31)
        val plugin = PluginIdentity(PluginCoordinate("dev.fixture", "fixture"), 1, target)
        val other = PluginIdentity(PluginCoordinate("dev.other", "fixture"), 1, target)

        assertThrows(IllegalArgumentException::class.java) {
            PluginFailure(
                plugin,
                ModuleIdentity(other, "main"),
                "operation",
                PluginFailurePhase.CONSTRUCT,
                "failed",
            )
        }
    }

    private interface Contract

}
