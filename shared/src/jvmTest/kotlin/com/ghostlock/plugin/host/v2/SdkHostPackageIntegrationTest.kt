package com.ghostlock.plugin.host.v2

import dev.ghostlock.hostfixture.HostFixtureProfile
import com.ghostlock.plugin.api.v2.ExecutionDomain
import com.ghostlock.plugin.api.v2.OperationOutcome
import com.ghostlock.plugin.api.v2.OperationValue
import com.ghostlock.plugin.api.v2.PluginMessages
import com.ghostlock.plugin.api.v2.RequestSlotId
import com.ghostlock.plugin.api.v2.SelectedSourceInput
import com.ghostlock.plugin.api.v2.TargetFingerprint
import com.ghostlock.plugin.api.v2.ArtifactWriter
import com.ghostlock.plugin.api.v2.GeneratedOperationModule
import com.ghostlock.plugin.ui.v2.PluginNavigation
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.jar.JarFile
import java.util.ServiceLoader
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createTempDirectory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.apache.logging.log4j.core.LogEvent
import org.apache.logging.log4j.core.appender.AbstractAppender
import org.junit.After
import com.ghostlock.logging.runtime.Log4jRuntime
import java.util.concurrent.TimeUnit
import kotlin.test.assertTrue

class SdkHostPackageIntegrationTest {
    @After
    fun closeLoggingContext() {
        assertTrue(Log4jRuntime.stop(3, TimeUnit.SECONDS))
    }

    @Test
    fun `format two package runs source commit selected slot decode and dispatch through Host`() = runBlocking {
        val root = createTempDirectory("sdk-host-package-integration")
        val fixtureJar = Path.of(requireNotNull(System.getProperty("ghostlock.host.fixture.jar")))
        JarFile(fixtureJar.toFile()).use { jar ->
            assertFalse(jar.entries().asSequence().any { entry ->
                entry.name.startsWith("org/apache/logging/log4j/")
            })
        }
        val archive = packageArchive(root.resolve("fixture.glplugin.zip"))
        val manager = PluginManager(root, ANDROID_ARM64_HOST)
        val installed = manager.installExternal(archive)
        val events = java.util.Collections.synchronizedList(mutableListOf<LogEvent>())
        val appender = CapturingAppender(events)
        Log4jRuntime.start(listOf(appender))
        val hostLogger = Log4jRuntime.getLogger("ghostlock.host.integration")
        val build = manager.buildRuntime(
            JvmModuleClassLoaderFactory(),
            PluginRuntimeEnvironment(
                messages = object : PluginMessages {
                    override val locale = MutableStateFlow("en")
                    override fun message(key: String, arguments: Map<String, com.ghostlock.plugin.api.v2.PluginValue>) = key
                },
                loggerProvider = Log4jRuntime::getLogger,
            ),
        )
        hostLogger.info("HOST_CONTEXT_EVENT")
        val runtime = assertNotNull(build.runtime, build.minimalHostReason)
        val data = runtime.openDataRuntime(object : PluginDataIo {
            override suspend fun openImport(request: PluginDataImportRequest) = null
            override suspend fun openExport(request: PluginDataExportRequest): ArtifactWriter? = null
        })
        val coordinator = runtime.runCoordinator(data, root.resolve("runs"))
        val uiHost = runtime.openUiHost(data, object : PluginNavigation {
            override fun open(route: String) = Unit
            override fun back() = false
        })
        val consumerRef = uiHost.entries().single().exactRef
        val consumer = uiHost.openConsumer(consumerRef, "fixture.host", ExecutionDomain.APP_UID)
        val slotId = RequestSlotId("profile")
        val sourceEntry = uiHost.sourceEntries(consumer, slotId, ExecutionDomain.APP_UID).single()
        assertEquals("fixture-provider", sourceEntry.exactRef.extensionId)
        val target = TargetFingerprint("fixture", "target-a")
        val source = uiHost.openSource(consumer, slotId, sourceEntry.exactRef, ExecutionDomain.APP_UID, target)

        val publication = assertIs<SourcePublicationResult.ConfigurationPublished>(
            uiHost.completeSource(source) { true },
        )
        val selected = assertIs<SelectedSourceInput.Configuration>(assertNotNull(publication.completedInput))
        assertEquals(slotId, publication.slot)
        source.close()

        val wrongKind = uiHost.useExistingInput(
            consumer,
            slotId,
            ExecutionDomain.APP_UID,
            SelectedSourceInput.Artifact(com.ghostlock.plugin.api.v2.ArtifactRef("x", "wrong", "0".repeat(64))),
        )
        assertEquals("EXISTING_ARTIFACT_SLOT_MISMATCH", (wrongKind as SourcePublicationResult.Rejected).code)
        assertFalse(events.any { it.message.formattedMessage.startsWith("FIXTURE_RUN ") })

        val request = consumer.request(mapOf(slotId to selected))
        val requestRef = request.javaClass.getMethod("getProfile").invoke(request)
        assertEquals(selected.ref, requestRef)
        val snapshot = coordinator.freezeConsumer(
            uiHost,
            consumer,
            mapOf(slotId to selected),
            ExecutionDomain.APP_UID,
            "fixture.host",
        )
        assertEquals(PluginRunKind.CONSUMER_ROOT, snapshot.kind)
        assertEquals(1, snapshot.configurations.size)
        assertEquals(selected.ref, snapshot.configurations.single().snapshot.ref)
        assertFailsWith<IllegalArgumentException> {
            runBlocking {
                coordinator.freezeConsumer(
                    uiHost,
                    consumer,
                    mapOf(RequestSlotId("unknown") to selected),
                    ExecutionDomain.APP_UID,
                    "fixture.host",
                )
            }
        }
        assertFalse(events.any { it.message.formattedMessage.startsWith("FIXTURE_RUN ") })

        val terminal = coordinator.start(snapshot).await()
        assertEquals(
            OperationOutcome.Completed(OperationValue.StringValue("ran:loaded-profile"), com.ghostlock.plugin.api.v2.ExternalEffectState.NONE),
            terminal.primaryOutcome,
        )

        consumer.close()
        uiHost.close()
        data.close()
        runtime.close()
        assertTrue(Log4jRuntime.stop(3, TimeUnit.SECONDS))
        val messages = events.map { it.message.formattedMessage }
        assertTrue(events.any {
            it.message.formattedMessage.contains("FIXTURE_REPOSITORY_CREATE") &&
                it.message.formattedMessage.contains("target=$target") &&
                it.message.formattedMessage.contains("fixture-provider")
        })
        assertTrue(messages.any { it.contains("FIXTURE_SOURCE_CLOSED") })
        assertEquals(1, messages.count { it == "HOST_CONTEXT_EVENT" })
        assertEquals(1, messages.count { it.contains("FIXTURE_RUN_DECODED") })
        assertEquals(1, messages.count { it.startsWith("FIXTURE_RUN ") })
        assertTrue(messages.indexOfFirst { it.contains("FIXTURE_RUN_DECODED") } <
            messages.indexOfFirst { it.startsWith("FIXTURE_RUN ") })
        assertTrue(events.any { it.message.formattedMessage.contains("FIXTURE_CONSUMER_UI_CLOSED") })
        assertTrue(events.any { it.message.formattedMessage.contains("FIXTURE_REPOSITORY_CLOSED") })
        assertTrue(events.any { it.message.formattedMessage.contains("FIXTURE_DECODER_CLOSED") })
        assertTrue(events.any { it.message.formattedMessage.contains("FIXTURE_RUN_CLOSED") })
        assertEquals(installed.identity.coordinate.pluginId, "dev.ghostlock.hostfixture")
    }

    private fun packageArchive(path: Path): Path {
        val codeRoot = Path.of(requireNotNull(System.getProperty("ghostlock.host.fixture.jar")))
        val codeBytes = Files.readAllBytes(codeRoot)
        val operationFragment = resourceText("META-INF/ghostlock/operations/dev.ghostlock.hostfixture_main_attack.json")
            .trim()
            .replaceFirst("{\"moduleId\":\"main\",", "{")
        val rootOperation = hostFixtureRootOperationJson()
        val descriptorPath = "META-INF/ghostlock/operation-descriptors/dev.ghostlock.hostfixture_main_attack.json"
        val descriptorBytes = resourceText(descriptorPath).encodeToByteArray()
        val manifest = """
            {"format":2,"apiVersion":2,
             "plugin":{"groupId":"dev.ghostlock.hostfixture","pluginId":"dev.ghostlock.hostfixture","versionCode":1,"versionName":"Host fixture"},
             "target":{"platform":"ANDROID","architecture":"ARM64","minimumPlatformVersion":31},
             "hostApi":{"major":2,"minMinor":0},
             "files":[{"path":"fixture.jar","usage":"code","sha256":"${sha256(codeBytes)}"},{"path":"$descriptorPath","usage":"module-registration","sha256":"${sha256(descriptorBytes)}"}],
             "main":{"id":"main","loading":"REQUIRED","dependencies":[],"codeRoots":["fixture.jar"],
               "extensionPoints":[],"extensions":[
                 {"point":"ghostlock.consumer","id":"fixture-consumer","properties":{
                   "rootOperation":$rootOperation,
                   "operationContracts":["attack"],
                   "inputAssemblerClass":"dev.ghostlock.hostfixture.HostFixtureConsumerAssembler",
                   "optionsFactoryClass":"dev.ghostlock.hostfixture.HostFixtureConsumerUiFactory"}},
                 {"point":"ghostlock.configurationSource","id":"fixture-provider",
                   "implementationClass":"dev.ghostlock.hostfixture.HostFixtureSourceFactory","properties":{
                     "outputKind":"CONFIGURATION","configurationTypeId":{"owner":{"groupId":"dev.ghostlock.hostfixture","pluginId":"dev.ghostlock.hostfixture"},"localId":"profile"},"domains":["APP_UID"]}},
                 {"point":"ghostlock.configurationRepository","id":"profile",
                   "implementationClass":"dev.ghostlock.hostfixture.HostFixtureRepositoryFactory","properties":{
                     "documentClass":"dev.ghostlock.hostfixture.HostFixtureProfile"}},
                 $operationFragment
               ],"nativeLibraries":[],"resources":[],"i18n":[]},"content":[]}
        """.trimIndent()
        ZipOutputStream(Files.newOutputStream(path)).use { zip ->
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifest.encodeToByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("fixture.jar"))
            zip.write(codeBytes)
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(descriptorPath))
            zip.write(descriptorBytes)
            zip.closeEntry()
        }
        return path
    }

    private fun resourceText(name: String): String = resourceBytes(name).decodeToString()

    private fun hostFixtureRootOperationJson(): String {
        val contract = ServiceLoader.load(GeneratedOperationModule::class.java)
            .flatMap { it.contracts() }
            .single { it.contractId == "attack" }
        val descriptor = requireNotNull(contract.transportAdapter).descriptor
        val operation = descriptor.operations.single { it.displayNameKey == "fixture.run" }
        return "{\"contractId\":\"${descriptor.contractId}\",\"dispatchKey\":\"${operation.ref.dispatchKey}\"}"
    }

    private fun resourceBytes(name: String): ByteArray =
        requireNotNull(HostFixtureProfile::class.java.classLoader.getResourceAsStream(name)) { "missing KSP resource $name" }
            .use { it.readBytes() }

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes)
        .joinToString("") { "%02x".format(it) }
}

private class CapturingAppender(
    private val events: MutableList<LogEvent>,
) : AbstractAppender("sdk-host-capture", null, null, true, emptyArray()) {
    override fun append(event: LogEvent) {
        events += event.toImmutable()
    }
}
