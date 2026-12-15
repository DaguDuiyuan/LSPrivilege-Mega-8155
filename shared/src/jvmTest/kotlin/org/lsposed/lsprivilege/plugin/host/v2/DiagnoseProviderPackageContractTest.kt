package org.lsposed.lsprivilege.plugin.host.v2

import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipFile
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnoseProviderPackageContractTest {
    @Test
    fun providerIsASeparatePackageDependingOnCoreAndCoreDoesNotShipItsImplementation() {
        val repository = generateSequence(Path.of(System.getProperty("user.dir"))) { it.parent }
            .first { Files.isDirectory(it.resolve("bundled-plugins/diagnose-plan-provider")) }
        val coreArchive = repository.resolve("bundled-plugins/diagnose/build/outputs/glplugin/androidArm64/diagnose.glplugin.zip")
        val providerArchive = repository.resolve(
            "bundled-plugins/diagnose-plan-provider/build/outputs/glplugin/androidArm64/diagnose-plan-provider.glplugin.zip",
        )
        assertTrue("Diagnose core package must be built", Files.isRegularFile(coreArchive))
        assertTrue("independent provider package must be built", Files.isRegularFile(providerArchive))

        val core = readPackage(coreArchive)
        val provider = readPackage(providerArchive)
        assertTrue(core.manifest.contains("\"pluginId\":\"diagnose\""))
        assertTrue(core.manifest.contains("\"id\":\"diagnose.planProviders\""))
        assertFalse(core.manifest.contains("org.lsposed.lsprivilege.firstparty.diagnose.defaultPlan"))
        assertTrue(provider.manifest.contains("\"pluginId\":\"diagnose-plan-provider\""))
        assertTrue(provider.manifest.contains("\"groupId\":\"org.lsposed.lsprivilege.firstparty\",\"pluginId\":\"diagnose\",\"moduleId\":\"diagnose\""))
        assertTrue(provider.manifest.contains("diagnose.planProviders"))
        assertTrue(provider.manifest.contains("org.lsposed.lsprivilege.firstparty.diagnose.defaultPlan"))
        assertTrue(provider.classEntries.any { it.endsWith("DiagnosePlanProviderDefinition.class") })
        assertFalse(provider.classEntries.any { it.endsWith("DiagnoseAttackDefinition.class") })
    }

    private fun readPackage(path: Path): PackageArchive = ZipFile(path.toFile()).use { zip ->
        val manifest = requireNotNull(zip.getEntry("manifest.json")) { "${path.fileName} must contain manifest.json" }
        val manifestText = zip.getInputStream(manifest).bufferedReader().use { it.readText() }
        val classEntries = zip.entries().asSequence()
            .filter { !it.isDirectory && it.name.endsWith(".jar") }
            .flatMap { jarEntry ->
                val bytes = zip.getInputStream(jarEntry).use { it.readBytes() }
                java.util.jar.JarInputStream(bytes.inputStream()).use { jar ->
                    generateSequence { jar.nextJarEntry?.name }.toList().asSequence()
                }
            }
            .toList()
        PackageArchive(manifestText, classEntries)
    }

    private data class PackageArchive(val manifest: String, val classEntries: List<String>)
}
