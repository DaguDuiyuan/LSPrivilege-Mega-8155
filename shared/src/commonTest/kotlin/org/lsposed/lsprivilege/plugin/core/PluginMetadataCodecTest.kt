package org.lsposed.lsprivilege.plugin.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PluginMetadataCodecTest {
    @Test
    fun sourceWhitespaceAndFieldOrderDecodeToTheSameManifest() {
        val manifest = testManifest()
        val canonical = PluginMetadataCodec.encodeManifest(manifest)
        val fields = Json.parseToJsonElement(canonical).jsonObject.entries.reversed()
        val reordered = fields.joinToString(prefix = "{\n  ", postfix = "\n}", separator = ",\n  ") {
            "${Json.encodeToString(it.key)} : ${it.value}"
        }

        val decodedCanonical = PluginMetadataCodec.decodeManifest(canonical)
        val decodedReordered = PluginMetadataCodec.decodeManifest(reordered)
        assertEquals(decodedCanonical, decodedReordered)
    }

    @Test
    fun duplicateAndUnknownMembersFailClosed() {
        val canonical = PluginMetadataCodec.encodeManifest(testManifest())
        val duplicate = canonical.replaceFirst("{", "{\"formatMajor\":1,")
        val escapedDuplicate = canonical.replaceFirst("{", "{\"\\u0066ormatMajor\":1,")
        val unknown = canonical.replaceFirst("{", "{\"archiveSha256\":\"deadbeef\",")

        assertFailsWith<IllegalArgumentException> { PluginMetadataCodec.decodeManifest(duplicate) }
        assertFailsWith<IllegalArgumentException> { PluginMetadataCodec.decodeManifest(escapedDuplicate) }
        assertFailsWith<IllegalArgumentException> { PluginMetadataCodec.decodeManifest(unknown) }
    }

    @Test
    fun normalizedManifestSortsSetsAndBindsEveryFileDigest() {
        val manifest = testManifest()
        val decoded = PluginMetadataCodec.decodeManifest(PluginMetadataCodec.encodeManifest(manifest))
        assertEquals(decoded.files.sortedBy { it.path }, decoded.files)
        assertEquals(decoded.nativeLibraries.sortedBy { it.path }, decoded.nativeLibraries)
        assertEquals(
            listOf("libc.so", "libdl.so", "liblog.so", "libm.so"),
            decoded.nativeLibraries.first { it.logicalLoadName == "lsprivilege_diagnose" }.neededLibraries,
        )

        val changedFile = decoded.copy(
            files = decoded.files.map {
                if (it.path == "code/classes.dex") it.copy(sha256 = "9".repeat(64)) else it
            },
        )
        assertEquals("9".repeat(64), changedFile.files.single { it.path == "code/classes.dex" }.sha256)
    }

    @Test
    fun nativeAndDexReferencesAreExact() {
        assertFailsWith<IllegalArgumentException> {
            testManifest().copy(
                nativeLibraries = testManifest().nativeLibraries.map {
                    if (it.logicalLoadName == "lsprivilege_diagnose") {
                        it.copy(path = "lib/arm64-v8a/missing.so")
                    } else {
                        it
                    }
                },
            ).normalized()
        }
        assertFailsWith<IllegalArgumentException> {
            testManifest().copy(
                files = testManifest().files + PluginFileEntry("code/classes3.dex", "8".repeat(64)),
            ).normalized()
        }
        assertFailsWith<IllegalArgumentException> {
            testManifest().copy(
                files = testManifest().files.filterNot { it.path == "code/classes.dex" },
            ).normalized()
        }
        assertFailsWith<IllegalArgumentException> {
            testManifest().copy(
                files = testManifest().files.filterNot { it.path == "code/classes.dex" } +
                    PluginFileEntry("code/classes999999999999999999999.dex", "8".repeat(64)),
            ).normalized()
        }
    }

    @Test
    fun builtinIndexUsesThePackageVersionAndTargetCoordinate() {
        val index = BuiltinPluginIndex(
            schemaMajor = 1,
            schemaMinor = 0,
            records = listOf(
                BuiltinPluginIndexRecord(
                    publisherId = "org.lsposed.lsprivilege.firstparty",
                    packageId = "org.lsposed.lsprivilege.diagnose",
                    versionCode = 1,
                    variant = "android-arm64-v8a",
                    assetPath = "lsprivilege-plugins/packages/org.lsposed.lsprivilege.firstparty/org.lsposed.lsprivilege.diagnose/android-arm64-v8a/1.glplugin.zip",
                ),
            ),
            defaultBackendKey = "DIAGNOSE",
        )
        assertEquals(
            index.normalized(),
            PluginMetadataCodec.decodeBuiltinIndex(PluginMetadataCodec.encodeBuiltinIndex(index)),
        )
    }
}

internal fun testManifest(
    publisherId: String = "org.lsposed.lsprivilege.firstparty",
    packageId: String = "org.lsposed.lsprivilege.diagnose",
    versionCode: Long = 1,
): PluginPackageManifest = PluginPackageManifest(
    formatMajor = 1,
    formatMinor = 0,
    publisherId = publisherId,
    packageId = packageId,
    versionCode = versionCode,
    versionName = "Diagnose 1",
    variant = "android-arm64-v8a",
    minAndroidSdk = 31,
    hostApiMajor = 1,
    minHostApiMinor = 0,
    files = listOf(
        PluginFileEntry("licenses/jna/LICENSE", "4".repeat(64)),
        PluginFileEntry("lib/arm64-v8a/libjnidispatch.so", "3".repeat(64)),
        PluginFileEntry("code/classes.dex", "1".repeat(64)),
        PluginFileEntry("lib/arm64-v8a/liblsprivilege_diagnose.so", "2".repeat(64)),
    ),
    nativeLibraries = listOf(
        PluginNativeLibrary(
            path = "lib/arm64-v8a/libjnidispatch.so",
            abi = "arm64-v8a",
            elfClass = 2,
            elfMachine = 183,
            soname = null,
            logicalLoadName = "jnidispatch",
            neededLibraries = listOf("libm.so", "libc.so", "libdl.so"),
        ),
        PluginNativeLibrary(
            path = "lib/arm64-v8a/liblsprivilege_diagnose.so",
            abi = "arm64-v8a",
            elfClass = 2,
            elfMachine = 183,
            soname = "liblsprivilege_diagnose.so",
            logicalLoadName = "lsprivilege_diagnose",
            neededLibraries = listOf("libm.so", "liblog.so", "libc.so", "libdl.so"),
        ),
    ),
    components = listOf(
        PluginManifestComponent(
            kind = PluginComponentKind.BACKEND,
            id = "diagnose.backend",
            backendKey = "DIAGNOSE",
            entryContract = "diagnostic-v1",
            entryClass = "org.lsposed.lsprivilege.plugin.diagnose.DiagnoseEntryPoint",
            selectionPolicy = PluginSelectionPolicy.SELECTABLE,
            abortPolicy = PluginAbortPolicy.BEFORE_START_ONLY,
            executionDomains = listOf(PluginExecutionDomain.SHIZUKU_SHELL, PluginExecutionDomain.APP),
            runCapability = PluginRunCapability.DIAGNOSTIC_ONLY,
        ),
    ),
)
