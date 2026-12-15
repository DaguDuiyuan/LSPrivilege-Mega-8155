package org.lsposed.lsprivilege.plugin.host.v2

import java.io.File
import java.nio.file.Path
import org.lsposed.lsprivilege.plugin.api.v2.PluginCoordinate
import org.lsposed.lsprivilege.plugin.core.v2.ArchitectureModel
import org.lsposed.lsprivilege.plugin.core.v2.PlatformModel
import org.lsposed.lsprivilege.plugin.core.v2.TargetModel
import kotlin.test.Test
import kotlin.test.assertEquals

class AndroidNativeLibrarySearchPathTest {
    @Test
    fun androidFactoryInputPreservesOwnerThenDependencyDirectoriesOnly() {
        val owner = Path.of("/frozen/owner/lib")
        val dependency = Path.of("/frozen/dependency/lib")
        val source = ModuleCodeSource(
            RuntimeModuleId(
                PluginPackageIdentity(
                    coordinate = PluginCoordinate("dev.lsprivilege.fixture", "owner"),
                    versionCode = 1,
                    target = TargetModel(PlatformModel.ANDROID, ArchitectureModel.ARM64, 31),
                ),
                "main",
            ),
            listOf(Path.of("/frozen/owner/classes.jar")),
            listOf(owner, dependency),
        )

        assertEquals(listOf(owner, dependency).joinToString(File.pathSeparator), androidNativeLibrarySearchPath(source))
    }
}
