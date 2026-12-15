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
import org.lsposed.lsprivilege.plugin.api.v2.OperationRef
import org.lsposed.lsprivilege.plugin.api.v2.OperationValue
import org.lsposed.lsprivilege.plugin.api.v2.PluginArchitecture
import org.lsposed.lsprivilege.plugin.api.v2.PluginIdentity
import org.lsposed.lsprivilege.plugin.api.v2.PluginPlatform
import org.lsposed.lsprivilege.plugin.api.v2.PluginRuntimeTarget
import org.lsposed.lsprivilege.plugin.api.v2.PluginTypeId
import org.lsposed.lsprivilege.plugin.api.v2.ReadablePayload
import org.lsposed.lsprivilege.plugin.core.v2.PluginMetadataCodecV2
import java.nio.file.Files
import java.io.ByteArrayOutputStream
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
    fun preparedPluginRunBridgesExactDescriptorInputsInvocationAndOwnersOnce() {
        val fixture = physicalFixture()
        val configurationBytes = "configuration-bytes".encodeToByteArray()
        val configurationDigest = runSha256(configurationBytes)
        val configRef = ConfigurationRef<Any>(
            ConfigurationRecordId("record-1"),
            ConfigurationTypeId(fixture.identity.coordinate, "profile"),
            configurationDigest,
            3,
        )
        val configuration = FrozenRunConfiguration(
            FrozenConfigurationSnapshot(configRef, configurationBytes),
            PluginTypeId(fixture.identity.coordinate, "main", "dev.lsprivilege.Profile"),
        )
        val artifactBytes = "artifact-bytes".encodeToByteArray()
        val artifactClosed = AtomicInteger()
        val artifact = ByteArrayArtifact(artifactBytes, artifactClosed)
        val codeBytes = "dex-code-root".encodeToByteArray()
        val codePath = Files.write(fixture.root.resolve("code.jar"), codeBytes)
        val codeFile = FrozenRunFile(
            fileId(fixture.identity, "code.jar"),
            fixture.identity,
            "code.jar",
            FrozenRunFileRole.CODE,
            codeBytes.size.toLong(),
            runSha256(codeBytes),
            codePath,
        )
        val module = fixture.module.copy(
            model = fixture.module.model.copy(codeRoots = listOf("code.jar")),
            fileIds = listOf(codeFile.id),
        )
        val pluginDirectory = fixture.root.resolve("plugins/dev.lsprivilege/fixture/1-android-arm64")
        val retentionOwner = InstalledDirectoryRetention(fixture.root.resolve("plugins"))
        val retention = retentionOwner.retain(listOf(pluginDirectory))
        val caller = ExactExtensionRef(
            PluginIdentity(
                fixture.identity.coordinate,
                fixture.identity.versionCode,
                PluginRuntimeTarget(PluginPlatform.ANDROID, PluginArchitecture.ARM64, 31),
            ),
            "main",
            "lsprivilege.consumer",
            "fixture-consumer",
        )
        val snapshot = FrozenRunSnapshot(
            runId = "prepared-run-1",
            hostApiMajor = 2,
            hostApiMinor = 0,
            kind = PluginRunKind.CONSUMER_ROOT,
            caller = caller,
            executionDomain = ExecutionDomain.APP_UID,
            activationDomain = OperationActivationDomain(caller, "physical-test-domain"),
            operation = OperationRef<Any, Any>("fixture.run", "dispatch-run"),
            request = OperationValue.StringValue("request-bytes"),
            locale = "en-CA",
            modules = listOf(module),
            files = listOf(fixture.manifestFile, codeFile),
            configurations = listOf(configuration),
            artifacts = listOf(artifact),
            directoryRetention = retention,
            operationBindings = OperationBindingPlan(domainEnabledInstallations = listOf(fixture.identity)),
        )

        val prepared = snapshot.prepareForPhysicalRun()
        assertEquals("prepared-run-1", prepared.runId)
        assertEquals(caller, prepared.invocation.caller)
        assertEquals("fixture.run", prepared.invocation.operation.contractId)
        assertEquals("dispatch-run", prepared.invocation.operation.dispatchKey)
        assertEquals(OperationValue.StringValue("request-bytes"), prepared.invocation.request)
        val descriptor = PhysicalRunCarrierCodec.decode(prepared.descriptorBytes)
        val descriptorFacts = descriptor.inputFacts()
        assertEquals(setOf(fixture.manifestFile.id, codeFile.id, "configuration:0", "artifact:0"), descriptorFacts.keys)
        assertEquals(descriptorFacts.keys, prepared.inputs.mapTo(linkedSetOf()) { it.id })
        prepared.inputs.forEach { input ->
            assertEquals(input.size to input.sha256, descriptorFacts.getValue(input.id))
            val bytes = readPayload(input.payload)
            assertEquals(input.size, bytes.size.toLong())
            assertEquals(input.sha256, runSha256(bytes))
        }
        assertEquals(
            "configuration-bytes",
            readPayload(prepared.inputs.single { it.id == "configuration:0" }.payload).decodeToString(),
        )
        assertEquals(
            "artifact-bytes",
            readPayload(prepared.inputs.single { it.id == "artifact:0" }.payload).decodeToString(),
        )
        assertEquals(
            "dex-code-root",
            readPayload(prepared.inputs.single { it.id == codeFile.id }.payload).decodeToString(),
        )
        assertTrue(retentionOwner.isRetained(pluginDirectory))
        assertFailsWith<IllegalStateException> { snapshot.prepareForPhysicalRun() }

        prepared.close()
        prepared.close()
        assertEquals(1, artifactClosed.get())
        assertTrue(!retentionOwner.isRetained(pluginDirectory))
        assertFailsWith<IllegalStateException> { prepared.inputs.first().payload.open() }
    }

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

    private class ByteArrayArtifact(
        private val bytes: ByteArray,
        private val closeCount: AtomicInteger,
    ) : ArtifactSnapshot {
        override val ref = ArtifactRef("prepared-artifact", "report", runSha256(bytes))
        override val mediaType = "application/octet-stream"
        override val size = bytes.size.toLong()
        override val digest = ref.digest
        override val source = object : ReadablePayload {
            override fun open(): ArtifactReader {
                val input = bytes.inputStream()
                return object : ArtifactReader {
                    override val size = bytes.size.toLong()
                    override fun read(buffer: ByteArray, offset: Int, length: Int) = input.read(buffer, offset, length)
                    override fun close() = input.close()
                }
            }
        }
        override fun close() {
            closeCount.incrementAndGet()
        }
    }

    private fun readPayload(payload: ReadablePayload): ByteArray = payload.open().use { reader ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(128)
        while (true) {
            val read = reader.read(buffer, 0, buffer.size)
            if (read < 0) break
            output.write(buffer, 0, read)
        }
        output.toByteArray()
    }
}
