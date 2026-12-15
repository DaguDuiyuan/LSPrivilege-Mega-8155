package org.lsposed.lsprivilege.plugin.host.v2

import org.lsposed.lsprivilege.logging.runtime.Log4jRuntime
import org.lsposed.lsprivilege.plugin.api.v2.ArtifactWriter
import org.lsposed.lsprivilege.plugin.api.v2.ExecutionDomain
import org.lsposed.lsprivilege.plugin.api.v2.OperationCall
import org.lsposed.lsprivilege.plugin.api.v2.OperationOutcome
import org.lsposed.lsprivilege.plugin.api.v2.OperationValue
import org.lsposed.lsprivilege.plugin.api.v2.PluginMessages
import org.lsposed.lsprivilege.plugin.api.v2.RequestSlotId
import org.lsposed.lsprivilege.plugin.api.v2.SelectedSourceInput
import org.lsposed.lsprivilege.plugin.api.v2.TargetFingerprint
import org.lsposed.lsprivilege.plugin.ui.v2.PluginNavigation
import dev.lsprivilege.hostfixture.HostFixtureProfile
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import java.util.jar.JarFile
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.concurrent.thread
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.apache.logging.log4j.core.LogEvent
import org.apache.logging.log4j.core.appender.AbstractAppender
import org.apache.logging.log4j.Logger

class PluginRunSessionStopTest {
    @AfterTest
    fun resetFixture() {
        System.clearProperty(FIXTURE_PROFILE_PROPERTY)
        System.getProperties().remove(STOP_HANDLER_ENTERED_PROPERTY)
        System.getProperties().remove(STOP_HANDLER_RELEASE_PROPERTY)
        Log4jRuntime.stop(3, TimeUnit.SECONDS)
    }

    @Test
    fun `stop is nonblocking exact once rejects admission and preserves the operation outcome`() = runBlocking {
        val handlerEntered = CountDownLatch(1)
        val releaseHandler = CountDownLatch(1)
        System.getProperties()[STOP_HANDLER_ENTERED_PROPERTY] = handlerEntered
        System.getProperties()[STOP_HANDLER_RELEASE_PROPERTY] = releaseHandler
        prepared("gated-stop-handler").use { prepared ->
            val session = prepared.start()
            prepared.awaitEvent("FIXTURE_RUN_WAITING gated-stop-handler")

            val requestReturned = CountDownLatch(1)
            val requester = thread {
                session.requestStop()
                requestReturned.countDown()
            }
            try {
                assertTrue(handlerEntered.await(2, TimeUnit.SECONDS))
                assertTrue(requestReturned.await(2, TimeUnit.SECONDS))
                repeat(8) { session.requestStop() }

                assertEquals(1L, releaseHandler.count)
                assertEquals(PluginRunSessionState.StopRequested, session.state.value)
                assertFailsWith<IllegalStateException> {
                    prepared.invokeAgain(session)
                }
            } finally {
                releaseHandler.countDown()
            }
            requester.join()

            val terminal = withTimeout(5_000) { session.await() }
            assertEquals(
                OperationOutcome.Completed(
                    OperationValue.StringValue("ran:gated-stop-handler"),
                    org.lsposed.lsprivilege.plugin.api.v2.ExternalEffectState.NONE,
                ),
                terminal.primaryOutcome,
            )
            assertEquals(1, prepared.messages().count { it == "FIXTURE_STOP_REQUESTED" })
        }
    }

    @Test
    fun `concurrent stop and close share one orderly terminal`() = runBlocking {
        prepared("cooperative-stop").use { prepared ->
            val session = prepared.start()
            prepared.awaitEvent("FIXTURE_RUN_WAITING cooperative-stop")
            val failures = Collections.synchronizedList(mutableListOf<Throwable>())
            val ready = CountDownLatch(3)
            val go = CountDownLatch(1)
            val workers = listOf(
                thread {
                    ready.countDown()
                    go.await()
                    runCatching(session::requestStop).exceptionOrNull()?.let(failures::add)
                },
                thread {
                    ready.countDown()
                    go.await()
                    runCatching(session::close).exceptionOrNull()?.let(failures::add)
                },
                thread {
                    ready.countDown()
                    go.await()
                    runCatching(session::requestStop).exceptionOrNull()?.let(failures::add)
                },
            )
            assertTrue(ready.await(2, TimeUnit.SECONDS))
            go.countDown()
            workers.forEach(Thread::join)

            val terminal = withTimeout(5_000) { session.await() }
            assertTrue(failures.isEmpty(), failures.joinToString { it.toString() })
            assertEquals(1, prepared.messages().count { it == "FIXTURE_STOP_REQUESTED" })
            assertEquals(1, prepared.messages().count { it == "FIXTURE_RUN cooperative-stop" })
            assertIs<PluginRunSessionState.Closed>(session.state.value)
            assertEquals(terminal, (session.state.value as PluginRunSessionState.Closed).terminal)
        }
    }

    @Test
    fun `handler cleanup failure is logged without changing the operation outcome`() = runBlocking {
        prepared(
            "stop-handler-failure",
            loggerProvider = { name ->
                if (name == "lsprivilege.plugin.host.runtime") error("cleanup logger unavailable")
                Log4jRuntime.getLogger(name)
            },
        ).use { prepared ->
            val states = Collections.synchronizedList(mutableListOf<PluginRunSessionState>())
            val session = prepared.start()
            val collector = launch { session.state.collect(states::add) }
            prepared.awaitEvent("FIXTURE_RUN_WAITING stop-handler-failure")
            session.requestStop()

            val terminal = withTimeout(5_000) { session.await() }
            collector.cancel()
            assertEquals(
                OperationOutcome.Completed(
                    OperationValue.StringValue("ran:stop-handler-failure"),
                    org.lsposed.lsprivilege.plugin.api.v2.ExternalEffectState.NONE,
                ),
                terminal.primaryOutcome,
            )
            assertEquals(null, terminal.runtimeFailure)
            assertEquals(1, prepared.messages().count { it == "FIXTURE_STOP_REQUESTED" })
            assertEquals(1, prepared.messages().count { it == "FIXTURE_RUN_CLOSED closed" })
            assertIs<PluginRunSessionState.Closed>(session.state.value)
            val closing = states.indexOfFirst { it == PluginRunSessionState.Closing }
            val closed = states.indexOfFirst { it is PluginRunSessionState.Closed }
            assertTrue(closing >= 0 && closed > closing, states.toString())
        }
    }

    @Test
    fun `cleanup and logger failures do not prevent later cleanup attempts`() {
        val attempted = mutableListOf<Int>()
        val logged = mutableListOf<String>()

        val result = runCatching {
            cleanupBestEffort(
                listOf(
                    "first" to { attempted += 1; error("first close failed") },
                    "second" to { attempted += 2 },
                    "third" to { attempted += 3 },
                ),
                logFailure = { owner, error ->
                    logged += "$owner:${error.message}"
                    error("logger failed")
                },
            )
        }

        assertTrue(result.isSuccess)
        assertEquals(setOf(1, 2, 3), attempted.toSet())
        assertEquals(listOf("first:first close failed"), logged)
    }

    @Test
    fun `early stop does not construct a service and stop after completion is inert`() = runBlocking {
        prepared("cooperative-stop").use { prepared ->
            val admissionEntered = CountDownLatch(1)
            val releaseAdmission = CountDownLatch(1)
            val admissionDecided = CountDownLatch(1)
            val operationAdmitted = AtomicReference<Boolean>()
            val session = prepared.startWithAdmissionHook(
                beforeOperationAdmission = {
                    admissionEntered.countDown()
                    releaseAdmission.await()
                },
                onOperationAdmission = { admitted ->
                    operationAdmitted.set(admitted)
                    admissionDecided.countDown()
                },
            )
            try {
                assertTrue(admissionEntered.await(2, TimeUnit.SECONDS))
                session.requestStop()
                assertEquals(PluginRunSessionState.StopRequested, session.state.value)
            } finally {
                releaseAdmission.countDown()
            }
            assertTrue(admissionDecided.await(2, TimeUnit.SECONDS))
            assertFalse(requireNotNull(operationAdmitted.get()))
            val terminal = withTimeout(5_000) { session.await() }
            assertEquals(null, terminal.runtimeFailure)
            assertEquals(null, terminal.primaryOutcome)
            assertTrue(terminal.facts.isEmpty())
            assertFalse(prepared.messages().any {
                it.startsWith("FIXTURE_RUN ") ||
                    it.startsWith("FIXTURE_RUN_WAITING") ||
                    it == "FIXTURE_RUN_CLOSED closed" ||
                    it == "FIXTURE_STOP_REQUESTED"
            })
            assertEquals(terminal, session.await())
            assertEquals(terminal, (session.state.value as PluginRunSessionState.Closed).terminal)
        }

        assertTrue(Log4jRuntime.stop(3, TimeUnit.SECONDS))
        prepared("completed-before-stop").use { prepared ->
            val session = prepared.start()
            val terminal = withTimeout(5_000) { session.await() }
            val messagesBeforeStop = prepared.messages()
            session.requestStop()
            session.close()
            assertEquals(terminal, (session.state.value as PluginRunSessionState.Closed).terminal)
            assertEquals(messagesBeforeStop, prepared.messages())
        }
    }

    private fun prepared(
        profile: String,
        loggerProvider: (String) -> Logger = Log4jRuntime::getLogger,
    ): PreparedRun {
        System.setProperty(FIXTURE_PROFILE_PROPERTY, profile)
        val root = createTempDirectory("plugin-run-stop")
        val archive = packageArchive(root.resolve("fixture.glplugin.zip"))
        val manager = PluginManager(root, ANDROID_ARM64_HOST)
        manager.installExternal(archive)
        val events = Collections.synchronizedList(mutableListOf<LogEvent>())
        Log4jRuntime.start(listOf(TestAppender(events)))
        val classLoaders = JvmModuleClassLoaderFactory()
        val environment = PluginRuntimeEnvironment(
            messages = object : PluginMessages {
                override val locale = MutableStateFlow("en")
                override fun message(
                    key: String,
                    arguments: Map<String, org.lsposed.lsprivilege.plugin.api.v2.PluginValue>,
                ) = key
            },
            loggerProvider = loggerProvider,
        )
        val runtimeSet = assertNotNull(
            manager.buildRuntime(
                classLoaders,
                environment,
            ).runtime,
        )
        val data = runtimeSet.openDataRuntime(object : PluginDataIo {
            override suspend fun openImport(request: PluginDataImportRequest) = null
            override suspend fun openExport(request: PluginDataExportRequest): ArtifactWriter? = null
        })
        val coordinator = runtimeSet.runCoordinator(data, root.resolve("runs"), runtimeSet.localRunLauncher(root.resolve("runs")))
        val ui = runtimeSet.openUiHost(data, object : PluginNavigation {
            override fun open(route: String) = Unit
            override fun back() = false
        })
        val consumer = ui.openConsumer(ui.entries().single().exactRef, "fixture.host", ExecutionDomain.APP_UID)
        val slot = RequestSlotId("profile")
        val sourceEntry = ui.sourceEntries(consumer, slot, ExecutionDomain.APP_UID).single()
        val source = ui.openSource(
            consumer,
            slot,
            sourceEntry.exactRef,
            ExecutionDomain.APP_UID,
            TargetFingerprint("fixture", "target-a"),
        )
        val publication = runBlocking { ui.completeSource(source) { true } }
        source.close()
        val selected = assertIs<SourcePublicationResult.ConfigurationPublished>(publication).completedInput
        val snapshot = runBlocking {
            coordinator.freezeConsumer(
                ui,
                consumer,
                mapOf(slot to assertIs<SelectedSourceInput.Configuration>(selected)),
                ExecutionDomain.APP_UID,
                "fixture.host",
            )
        }
        return PreparedRun(
            coordinator,
            snapshot,
            runtimeSet,
            data,
            ui,
            consumer,
            events,
        )
    }

    private fun packageArchive(path: Path): Path {
        val codeRoot = Path.of(requireNotNull(System.getProperty("lsprivilege.host.fixture.jar")))
        JarFile(codeRoot.toFile()).use { jar ->
            assertFalse(jar.entries().asSequence().any { it.name.startsWith("org/apache/logging/log4j/") })
        }
        val codeBytes = Files.readAllBytes(codeRoot)
        val operationFragment = resourceText("META-INF/lsprivilege/operations/dev.lsprivilege.hostfixture_main_attack.json")
            .trim()
            .replaceFirst("{\"moduleId\":\"main\",", "{")
        val rootOperation = hostFixtureRootOperationJson()
        val descriptorPath = "META-INF/lsprivilege/operation-descriptors/dev.lsprivilege.hostfixture_main_attack.json"
        val descriptorBytes = resourceText(descriptorPath).encodeToByteArray()
        val manifest = """
            {"format":2,"apiVersion":2,"plugin":{"groupId":"dev.lsprivilege.hostfixture","pluginId":"dev.lsprivilege.hostfixture","versionCode":1,"versionName":"Host fixture"},
             "target":{"platform":"ANDROID","architecture":"ARM64","minimumPlatformVersion":31},"hostApi":{"major":2,"minMinor":0},
             "files":[{"path":"fixture.jar","usage":"code","sha256":"${sha256(codeBytes)}"},{"path":"$descriptorPath","usage":"module-registration","sha256":"${sha256(descriptorBytes)}"}],
             "main":{"id":"main","loading":"REQUIRED","dependencies":[],"codeRoots":["fixture.jar"],"extensionPoints":[],"extensions":[
               {"point":"lsprivilege.consumer","id":"fixture-consumer","properties":{"rootOperation":$rootOperation,"operationContracts":["attack"],"inputAssemblerClass":"dev.lsprivilege.hostfixture.HostFixtureConsumerAssembler","optionsFactoryClass":"dev.lsprivilege.hostfixture.HostFixtureConsumerUiFactory"}},
               {"point":"lsprivilege.configurationSource","id":"fixture-provider","implementationClass":"dev.lsprivilege.hostfixture.HostFixtureSourceFactory","properties":{"outputKind":"CONFIGURATION","configurationTypeId":{"owner":{"groupId":"dev.lsprivilege.hostfixture","pluginId":"dev.lsprivilege.hostfixture"},"localId":"profile"},"domains":["APP_UID"]}},
               {"point":"lsprivilege.configurationRepository","id":"profile","implementationClass":"dev.lsprivilege.hostfixture.HostFixtureRepositoryFactory","properties":{"documentClass":"dev.lsprivilege.hostfixture.HostFixtureProfile"}},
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

    private fun resourceText(name: String): String =
        requireNotNull(HostFixtureProfile::class.java.classLoader.getResourceAsStream(name)).use { it.readBytes() }.decodeToString()

    private fun hostFixtureRootOperationJson(): String {
        val contract = java.util.ServiceLoader.load(org.lsposed.lsprivilege.plugin.api.v2.GeneratedOperationModule::class.java)
            .flatMap { it.contracts() }
            .single { it.contractId == "attack" }
        val descriptor = requireNotNull(contract.transportAdapter).descriptor
        val operation = descriptor.operations.single { it.displayNameKey == "fixture.run" }
        return "{\"contractId\":\"${descriptor.contractId}\",\"dispatchKey\":\"${operation.ref.dispatchKey}\"}"
    }

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { "%02x".format(it) }

    private class PreparedRun(
        private val coordinator: PluginRunCoordinator,
        private val snapshot: FrozenRunSnapshot,
        private val runtimeSet: PluginRuntimeSet,
        private val data: PluginDataRuntime,
        private val ui: PluginUiHost,
        private val consumer: ConsumerPluginUiSession,
        private val events: MutableList<LogEvent>,
    ) : AutoCloseable {
        fun start(): PluginRunSession = coordinator.start(snapshot) as PluginRunSession

        fun startWithAdmissionHook(
            beforeOperationAdmission: () -> Unit,
            onOperationAdmission: (Boolean) -> Unit,
        ): PluginRunSession = coordinator.startWithAdmissionHookForTest(
            snapshot,
            beforeOperationAdmission,
            onOperationAdmission,
        )

        suspend fun awaitEvent(message: String) {
            withTimeout(5_000) {
                while (message !in messages()) delay(10)
            }
        }

        fun messages(): List<String> = synchronized(events) { events.map { it.message.formattedMessage } }

        suspend fun invokeAgain(session: PluginRunSession) {
            val runtimeField = PluginRunSession::class.java.getDeclaredField("runtime").apply { isAccessible = true }
            val runtime = runtimeField.get(session) as PluginRunRuntime
            runtime.registry.invoke(OperationCall(runtime.invocation.operation, runtime.invocation.request))
        }

        override fun close() {
            consumer.close()
            ui.close()
            data.close()
            runtimeSet.close()
        }
    }

    private class TestAppender(private val events: MutableList<LogEvent>) :
        AbstractAppender("plugin-run-stop", null, null, true, emptyArray()) {
        override fun append(event: LogEvent) {
            events += event.toImmutable()
        }
    }

    private companion object {
        const val FIXTURE_PROFILE_PROPERTY = "lsprivilege.host.fixture.profile"
        const val STOP_HANDLER_ENTERED_PROPERTY = "lsprivilege.host.fixture.stop.entered"
        const val STOP_HANDLER_RELEASE_PROPERTY = "lsprivilege.host.fixture.stop.release"
    }
}
