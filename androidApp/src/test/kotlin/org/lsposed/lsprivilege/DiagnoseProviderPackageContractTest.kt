package org.lsposed.lsprivilege

import java.nio.file.Files
import java.nio.file.Path
import java.util.jar.JarInputStream
import java.util.zip.ZipFile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnoseProviderPackageContractTest {
    @Test
    fun providerIsASeparatePackageDependingOnCoreAndCoreDoesNotShipItsImplementation() {
        val assetsDirectory = Path.of(requireNotNull(System.getProperty("lsprivilege.bundledPluginAssets")))
        val indexPath = assetsDirectory.resolve("lsprivilege-plugins/index.json")
        assertTrue("staged bundled-plugin index must exist: $indexPath", Files.isRegularFile(indexPath))

        val index = Json.parseToJsonElement(Files.readString(indexPath)).jsonObject
        assertEquals(setOf("archives"), index.keys)
        val archivePaths = index.getValue("archives").jsonArray.map { it.jsonPrimitive.content }
        assertTrue("bundled-plugin index must list archives", archivePaths.isNotEmpty())
        val packages = archivePaths.map { archivePath ->
            val archive = assetsDirectory.resolve(archivePath).normalize()
            assertTrue("indexed archive must exist: $archivePath", archive.startsWith(assetsDirectory) && Files.isRegularFile(archive))
            readPackage(archive)
        }

        val core = packages.single { it.coordinate == Coordinate(CORE_GROUP, CORE_PLUGIN) }
        val provider = packages.single { it.coordinate == Coordinate(CORE_GROUP, PROVIDER_PLUGIN) }
        assertTrue(core.manifest.getValue("main").jsonObject.getValue("extensionPoints").jsonArray.any {
            it.jsonObject.getValue("id").jsonPrimitive.content == "diagnose.planProviders"
        })
        assertTrue(core.manifest.getValue("main").jsonObject.getValue("extensions").jsonArray.none {
            it.jsonObject["implementationClass"]?.jsonPrimitive?.content == PROVIDER_CLASS
        })

        val coreClasses = core.classDefinitions
        val providerClasses = provider.classDefinitions
        assertTrue("core DEX must define DiagnoseAttackDefinition", ATTACK_CLASS in coreClasses)
        assertFalse("core DEX must not define DiagnosePlanProviderDefinition", PROVIDER_CLASS in coreClasses)
        assertTrue("provider DEX must define DiagnosePlanProviderDefinition", PROVIDER_CLASS in providerClasses)
        assertFalse("provider DEX must not define DiagnoseAttackDefinition", ATTACK_CLASS in providerClasses)

        val providerDependencies = provider.manifest.getValue("main").jsonObject.getValue("dependencies").jsonArray
        assertTrue(
            "provider must declare the core module as a required dependency",
            providerDependencies.any { dependency ->
                val value = dependency.jsonObject
                value.getValue("groupId").jsonPrimitive.content == CORE_GROUP &&
                    value.getValue("pluginId").jsonPrimitive.content == CORE_PLUGIN &&
                    value.getValue("moduleId").jsonPrimitive.content == CORE_MODULE
            },
        )
    }

    private fun readPackage(path: Path): PackageArchive = ZipFile(path.toFile()).use { zip ->
        val manifestEntry = requireNotNull(zip.getEntry("manifest.json")) {
            "${path.fileName} must contain manifest.json"
        }
        val manifest = Json.parseToJsonElement(zip.getInputStream(manifestEntry).bufferedReader().use { it.readText() }).jsonObject
        val plugin = manifest.getValue("plugin").jsonObject
        val coordinate = Coordinate(
            plugin.getValue("groupId").jsonPrimitive.content,
            plugin.getValue("pluginId").jsonPrimitive.content,
        )
        val dexEntries = zip.entries().asSequence()
            .filter { !it.isDirectory && it.name.endsWith(".jar") }
            .flatMap { jarEntry ->
                val jarBytes = zip.getInputStream(jarEntry).use { it.readBytes() }
                JarInputStream(jarBytes.inputStream()).use { jar ->
                    generateSequence {
                        jar.nextJarEntry?.let { entry -> entry.name to jar.readBytes() }
                    }.filter { (name, _) -> DEX_ENTRY.matches(name) }
                        .toList().asSequence()
                }
            }
            .toList()
        assertTrue("${coordinate.pluginId} must contain at least one classes*.dex code root", dexEntries.isNotEmpty())
        val classDefinitions = dexEntries.flatMap { (dexName, dexBytes) ->
            dexdumpDefinitions(coordinate.pluginId, dexName, dexBytes)
        }.toSet()
        return PackageArchive(coordinate, manifest, classDefinitions)
    }

    private fun dexdumpDefinitions(pluginId: String, dexName: String, dexBytes: ByteArray): Set<String> {
        val sdkDirectory = Path.of(requireNotNull(System.getProperty("android.sdkDirectory")))
        val buildToolsVersion = requireNotNull(System.getProperty("android.buildToolsVersion"))
        val executableName = if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) "dexdump.exe" else "dexdump"
        val dexdump = sdkDirectory.resolve("build-tools").resolve(buildToolsVersion).resolve(executableName)
        assertTrue("Android SDK dexdump must exist: $dexdump", Files.isExecutable(dexdump))

        val temporaryDirectory = Files.createTempDirectory("diagnose-package-dex-")
        try {
            val dexFile = temporaryDirectory.resolve("$pluginId-$dexName")
            Files.write(dexFile, dexBytes)
            val process = ProcessBuilder(dexdump.toString(), dexFile.toString())
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            assertEquals("dexdump failed for $pluginId/$dexName:\n$output", 0, process.waitFor())
            return CLASS_DESCRIPTOR.findAll(output)
                .map { it.groupValues[1].replace('/', '.') }
                .toSet()
        } finally {
            temporaryDirectory.toFile().deleteRecursively()
        }
    }

    private data class Coordinate(val groupId: String, val pluginId: String)

    private data class PackageArchive(
        val coordinate: Coordinate,
        val manifest: kotlinx.serialization.json.JsonObject,
        val classDefinitions: Set<String>,
    )

    private companion object {
        const val CORE_GROUP = "org.lsposed.lsprivilege.firstparty"
        const val CORE_PLUGIN = "diagnose"
        const val CORE_MODULE = "diagnose"
        const val PROVIDER_PLUGIN = "diagnose-plan-provider"
        const val ATTACK_CLASS = "org.lsposed.lsprivilege.firstparty.diagnose.DiagnoseAttackDefinition"
        const val PROVIDER_CLASS = "org.lsposed.lsprivilege.firstparty.diagnose.planprovider.DiagnosePlanProviderDefinition"
        val DEX_ENTRY = Regex("classes(?:[0-9]+)?\\.dex")
        val CLASS_DESCRIPTOR = Regex("Class descriptor\\s*:\\s*'L([^;]+);'")
    }
}
