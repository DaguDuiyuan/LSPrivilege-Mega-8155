package org.lsposed.lsprivilege.plugin.host.v2

import org.lsposed.lsprivilege.plugin.api.v2.ArtifactReader
import org.lsposed.lsprivilege.plugin.api.v2.ArtifactRef
import org.lsposed.lsprivilege.plugin.api.v2.ArtifactSnapshot
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationRecordId
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationRef
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationTypeId
import org.lsposed.lsprivilege.plugin.api.v2.ExecutionDomain
import org.lsposed.lsprivilege.plugin.api.v2.ExactExtensionRef
import org.lsposed.lsprivilege.plugin.api.v2.FrozenConfigurationSnapshot
import org.lsposed.lsprivilege.plugin.api.v2.PluginArchitecture
import org.lsposed.lsprivilege.plugin.api.v2.PluginIdentity
import org.lsposed.lsprivilege.plugin.api.v2.PluginPlatform
import org.lsposed.lsprivilege.plugin.api.v2.PluginRuntimeTarget
import org.lsposed.lsprivilege.plugin.api.v2.PluginTypeId
import org.lsposed.lsprivilege.plugin.api.v2.ReadablePayload
import org.lsposed.lsprivilege.plugin.core.v2.PluginMetadataCodecV2
import java.nio.file.Files
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.CancellationException
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.test.assertEquals

class PhysicalRunCarrierTest {
    @Test
    fun localeFailureOrCancellationPrecedesSnapshotAcquisitionAndCleanupDelegation() = runBlocking {
        listOf<Throwable>(
            IllegalStateException("controlled locale failure"),
            CancellationException("controlled locale cancellation"),
        ).forEach { localeFailure ->
            val snapshotAcquisitions = AtomicInteger()
            val observed = runCatching {
                afterCanonicalFrozenLocale(flow { throw localeFailure }) {
                    snapshotAcquisitions.incrementAndGet()
                }
            }.exceptionOrNull()
            assertTrue(observed === localeFailure)
            assertEquals(0, snapshotAcquisitions.get())
        }
    }

    @Test
    fun physicalDescriptorRejectsInvocationAuthorityFields() {
        val descriptor = minimalDescriptor().dropLast(1) + ",\"operation\":{},\"request\":{}}"

        assertFailsWith<IllegalArgumentException> {
            PhysicalRunCarrierCodec.decode(descriptor.encodeToByteArray())
        }
    }

    @Test
    fun physicalDescriptorContainsNoInvocationAuthorityVocabulary() {
        val decoded = PhysicalRunCarrierCodec.decode(minimalDescriptor().encodeToByteArray())
        val names = decoded::class.members.map { it.name }.toSet()

        assertTrue("operation" !in names)
        assertTrue("request" !in names)
        assertTrue("requestType" !in names)
        assertTrue("successType" !in names)
    }

    @Test
    fun physicalDescriptorRequiresCanonicalFrozenLocale() {
        assertEquals("en-CA", PhysicalRunCarrierCodec.decode(
            minimalDescriptor(locale = "en-CA").encodeToByteArray(),
        ).locale)
        listOf("", "en_ca", "EN-ca", "und").forEach { locale ->
            assertFailsWith<IllegalArgumentException> {
                PhysicalRunCarrierCodec.decode(minimalDescriptor(locale = locale).encodeToByteArray())
            }
        }
    }

    @Test
    fun physicalCarrierFreezesCallerSpecificOperationSelectionsWithExactVersions() {
        val valid = physicalFixture()
        val caller = ExactExtensionRef(
            PluginIdentity(org.lsposed.lsprivilege.plugin.api.v2.PluginCoordinate("dev.lsprivilege", "fixture"), 1, PluginRuntimeTarget(
                PluginPlatform.ANDROID, PluginArchitecture.ARM64, 31,
            )),
            "main", "lsprivilege.consumer", "fixture-consumer",
        )
        val selected = ExactExtensionRef(
            PluginIdentity(org.lsposed.lsprivilege.plugin.api.v2.PluginCoordinate("dev.lsprivilege", "provider"), 7, PluginRuntimeTarget(
                PluginPlatform.ANDROID, PluginArchitecture.ARM64, 31,
            )),
            "main", "lsprivilege.operationSurface", "extractor-v7",
        )
        val encoded = PhysicalRunCarrierCodec.encode(
            valid.build(
                operationBindings = OperationBindingPlan(
                    selections = listOf(OperationBindingSelection(caller, "dev.lsprivilege.extract", selected)),
                    domainEnabledInstallations = listOf(
                        caller.plugin.toPackageIdentity(), selected.plugin.toPackageIdentity(),
                    ),
                ),
            ),
        )

        val decoded = PhysicalRunCarrierCodec.decode(encoded)
        assertEquals(1, decoded.operationBindings.size)
        assertEquals("dev.lsprivilege", decoded.operationBindings.single().caller.groupId)
        assertEquals("fixture", decoded.operationBindings.single().caller.pluginId)
        assertEquals(1, decoded.operationBindings.single().caller.versionCode)
        assertEquals("dev.lsprivilege", decoded.operationBindings.single().implementation.groupId)
        assertEquals("provider", decoded.operationBindings.single().implementation.pluginId)
        assertEquals(7, decoded.operationBindings.single().implementation.versionCode)
    }

    @Test
    fun frozenLocaleSurvivesCarrierAndMaterializationWithoutReadingSystemDefault() {
        val valid = physicalFixture()
        val physical = valid.build(locale = "en-CA")
        val encoded = PhysicalRunCarrierCodec.encode(physical)
        val priorDefault = Locale.getDefault()
        Locale.setDefault(Locale.JAPAN)
        try {
            val decoded = PhysicalRunCarrierCodec.decode(encoded)
            val reconstructed = physicalPreparationFromCarrier(
                physical.runId,
                decoded,
                mapOf(valid.manifestFile.id to valid.manifestFile.source),
                AutoCloseable {},
            )
            LocalRunMaterializer(valid.root.resolve("materialized")).materialize(reconstructed).use { workspace ->
                assertEquals("en-CA", workspace.locale)
            }
        } finally {
            Locale.setDefault(priorDefault)
            physical.close()
        }
    }

    @Test
    fun duplicatePhysicalInputIdentityIsRejected() {
        val decoded = PhysicalRunCarrierCodec.decode(
            minimalDescriptor(files = """
                [{"id":"same","plugin":{"groupId":"com.example","pluginId":"fixture","versionCode":1,"platform":"ANDROID","architecture":"ARM64","minimumPlatformVersion":31},"relativePath":"manifest.json","role":"MANIFEST","size":1,"sha256":"${"0".repeat(64)}"},
                 {"id":"same","plugin":{"groupId":"com.example","pluginId":"fixture","versionCode":1,"platform":"ANDROID","architecture":"ARM64","minimumPlatformVersion":31},"relativePath":"classes.zip","role":"CODE","size":1,"sha256":"${"1".repeat(64)}"}]
            """.trimIndent()).encodeToByteArray(),
        )

        assertFailsWith<IllegalArgumentException> { decoded.inputFacts() }
    }

    @Test
    fun frozenPhysicalClosureRejectsEmptyAndDuplicateModulesBeforeMaterialization() {
        val valid = physicalFixture()
        val closes = AtomicInteger(0)
        assertFailsWith<IllegalArgumentException> {
            valid.build(modules = emptyList(), owner = AutoCloseable { closes.incrementAndGet() })
                .transferOwnersToMaterializer()
        }
        kotlin.test.assertEquals(1, closes.get())
        assertFailsWith<IllegalArgumentException> {
            valid.build(modules = listOf(valid.module, valid.module)).transferOwnersToMaterializer()
        }
        assertTrue(Files.notExists(valid.root.resolve("sessions")))
    }

    @Test
    fun frozenPhysicalClosureRejectsDuplicateConfigurationAndArtifactIdentities() {
        val valid = physicalFixture()
        val configRef = ConfigurationRef<Any>(ConfigurationRecordId("record"),
            ConfigurationTypeId(org.lsposed.lsprivilege.plugin.api.v2.PluginCoordinate("dev.lsprivilege", "fixture"), "profile"), "2".repeat(64), 1)
        val config = FrozenRunConfiguration(FrozenConfigurationSnapshot(configRef, byteArrayOf()),
            PluginTypeId(org.lsposed.lsprivilege.plugin.api.v2.PluginCoordinate("dev.lsprivilege", "fixture"), "main", "dev.lsprivilege.Profile"))
        val artifact = TestArtifact(ArtifactRef("artifact", "profile", "3".repeat(64)))
        assertFailsWith<IllegalArgumentException> {
            valid.build(configurations = listOf(config, config)).transferOwnersToMaterializer()
        }
        assertFailsWith<IllegalArgumentException> {
            valid.build(artifacts = listOf(artifact, artifact)).transferOwnersToMaterializer()
        }
        assertTrue(Files.notExists(valid.root.resolve("sessions")))
    }

    @Test
    fun frozenPhysicalClosureRejectsMissingManifestAndUndeclaredFile() {
        val valid = physicalFixture()
        assertFailsWith<IllegalArgumentException> { valid.build(files = emptyList()).transferOwnersToMaterializer() }
        val extraPath = Files.writeString(valid.root.resolve("extra.bin"), "extra")
        val extra = FrozenRunFile(fileId(valid.identity, "extra.bin"), valid.identity, "extra.bin",
            FrozenRunFileRole.RESOURCE, Files.size(extraPath), runSha256(extraPath), extraPath)
        assertFailsWith<IllegalArgumentException> {
            valid.build(files = listOf(valid.manifestFile, extra)).transferOwnersToMaterializer()
        }
        assertTrue(Files.notExists(valid.root.resolve("sessions")))
    }

    private fun minimalDescriptor(files: String = "[]", locale: String = "en"): String = """
        {"format":2,"hostApiMajor":2,"hostApiMinor":0,"kind":"CONSUMER_ROOT","executionDomain":"APP_UID",
         "activationRootPlugin":{"groupId":"com.example","pluginId":"fixture","versionCode":1,"platform":"ANDROID","architecture":"ARM64","minimumPlatformVersion":31},
         "activationRootModuleId":"main","activationRootExtensionPointId":"lsprivilege.consumer",
         "activationRootExtensionId":"fixture-consumer","hostDomainId":"test-domain",
         "locale":"$locale",
         "modules":[],"files":$files,"configurations":[],"artifacts":[]}
    """.trimIndent()

    private fun physicalFixture(): PhysicalFixture {
        val root = Files.createTempDirectory("physical-invariants")
        val manifest = """
            {"format":2,"apiVersion":2,"plugin":{"groupId":"dev.lsprivilege","pluginId":"fixture","versionCode":1,"versionName":"1"},
             "target":{"platform":"ANDROID","architecture":"ARM64","minimumPlatformVersion":31},"hostApi":{"major":2,"minMinor":0},"files":[],
             "main":{"id":"main","loading":"REQUIRED","dependencies":[],"codeRoots":[],"extensionPoints":[],"extensions":[],"nativeLibraries":[],"resources":[],"i18n":[]},"content":[]}
        """.trimIndent()
        val manifestPath = Files.writeString(root.resolve("manifest.json"), manifest)
        val admitted = PluginMetadataCodecV2.admitManifestClosure(manifest, setOf("main")) { _, _ -> null }
        val identity = PluginPackageIdentity.from(admitted)
        val manifestFile = FrozenRunFile(fileId(identity, "manifest.json"), identity, "manifest.json",
            FrozenRunFileRole.MANIFEST, Files.size(manifestPath), runSha256(manifestPath), manifestPath)
        val module = FrozenRunModule(RuntimeModuleId(identity, "main"), identity,
            admitted.manifest.main, emptyList())
        return PhysicalFixture(root, identity, manifestFile, module)
    }

    private data class PhysicalFixture(
        val root: java.nio.file.Path,
        val identity: PluginPackageIdentity,
        val manifestFile: FrozenRunFile,
        val module: FrozenRunModule,
    ) {
        fun build(
            modules: List<FrozenRunModule> = listOf(module),
            files: List<FrozenRunFile> = listOf(manifestFile),
            configurations: List<FrozenRunConfiguration> = emptyList(),
            artifacts: List<ArtifactSnapshot> = emptyList(),
            owner: AutoCloseable = AutoCloseable {},
            locale: String = "en",
            operationBindings: OperationBindingPlan = OperationBindingPlan(
                domainEnabledInstallations = listOf(identity),
            ),
        ) = FrozenPhysicalRunPreparation(
            "9".repeat(32), 2, 0, PluginRunKind.CONSUMER_ROOT,
            ExecutionDomain.APP_UID,
            OperationActivationDomain(
                ExactExtensionRef(
                    PluginIdentity(
                        identity.coordinate,
                        identity.versionCode,
                        PluginRuntimeTarget(
                            PluginPlatform.valueOf(identity.target.platform.name),
                            PluginArchitecture.valueOf(identity.target.architecture.name),
                            identity.target.minimumPlatformVersion,
                        ),
                    ),
                    module.id.moduleId,
                    "lsprivilege.consumer",
                    "fixture-consumer",
                ),
                "physical-test-domain",
            ),
            locale, modules, files, configurations, artifacts, owner, operationBindings,
        )
    }

    private class TestArtifact(override val ref: ArtifactRef) : ArtifactSnapshot {
        override val mediaType = "application/octet-stream"
        override val size = 0L
        override val digest = ref.digest
        override val source = object : ReadablePayload {
            override fun open(): ArtifactReader = object : ArtifactReader {
                override val size = 0L
                override fun read(buffer: ByteArray, offset: Int, length: Int) = -1
                override fun close() = Unit
            }
        }
        override fun close() = Unit
    }
}
