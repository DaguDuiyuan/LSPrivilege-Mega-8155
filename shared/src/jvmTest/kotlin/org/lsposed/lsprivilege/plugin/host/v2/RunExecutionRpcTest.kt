package org.lsposed.lsprivilege.plugin.host.v2

import org.lsposed.lsprivilege.logging.rpc.ChannelKrpcTransport
import org.lsposed.lsprivilege.logging.rpc.BarrierResult
import org.lsposed.lsprivilege.logging.rpc.RunHostLoggingSession
import org.lsposed.lsprivilege.logging.rpc.RunLoggingIdentity
import org.lsposed.lsprivilege.logging.rpc.WorkerLogItem
import org.lsposed.lsprivilege.logging.runtime.Log4jRuntime
import org.lsposed.lsprivilege.plugin.api.v2.ArtifactWriter
import org.lsposed.lsprivilege.plugin.api.v2.ExecutionDomain
import org.lsposed.lsprivilege.plugin.api.v2.ExternalEffectState
import org.lsposed.lsprivilege.plugin.api.v2.OperationOutcome
import org.lsposed.lsprivilege.plugin.api.v2.OperationRef
import org.lsposed.lsprivilege.plugin.api.v2.OperationFact
import org.lsposed.lsprivilege.plugin.api.v2.OperationInvocationId
import org.lsposed.lsprivilege.plugin.api.v2.OperationTerminal
import org.lsposed.lsprivilege.plugin.api.v2.OperationValue
import org.lsposed.lsprivilege.plugin.api.v2.PluginMessages
import org.lsposed.lsprivilege.plugin.api.v2.RequestSlotId
import org.lsposed.lsprivilege.plugin.api.v2.SelectedSourceInput
import org.lsposed.lsprivilege.plugin.api.v2.TargetFingerprint
import org.lsposed.lsprivilege.plugin.host.v2.rpc.ObjectEntryWire
import org.lsposed.lsprivilege.plugin.host.v2.rpc.OperationValueWire
import org.lsposed.lsprivilege.plugin.host.v2.rpc.RunExecutionKrpcClient
import org.lsposed.lsprivilege.plugin.host.v2.rpc.RunExecutionKrpcServer
import org.lsposed.lsprivilege.plugin.host.v2.rpc.RunExecutionSessionService
import org.lsposed.lsprivilege.plugin.host.v2.rpc.RunExecutionSessionTestHooks
import org.lsposed.lsprivilege.plugin.host.v2.rpc.RunExecutionWireCodec
import org.lsposed.lsprivilege.plugin.host.v2.rpc.RunHostCommand
import org.lsposed.lsprivilege.plugin.host.v2.rpc.RunHostKrpcClient
import org.lsposed.lsprivilege.plugin.host.v2.rpc.RunHostKrpcServer
import org.lsposed.lsprivilege.plugin.host.v2.rpc.WorkerEvent
import org.lsposed.lsprivilege.plugin.ui.v2.PluginNavigation
import dev.lsprivilege.hostfixture.HostFixtureProfile
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.concurrent.thread
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.rpc.krpc.KrpcTransportMessage
import kotlinx.serialization.encodeToString
import org.apache.logging.log4j.core.LogEvent
import org.apache.logging.log4j.core.appender.AbstractAppender

class RunExecutionRpcTest {
    @AfterTest
    fun resetFixture() {
        System.clearProperty(FIXTURE_PROFILE_PROPERTY)
        System.getProperties().remove(STOP_HANDLER_ENTERED_PROPERTY)
        System.getProperties().remove(STOP_HANDLER_RELEASE_PROPERTY)
        Log4jRuntime.stop(3, TimeUnit.SECONDS)
    }

    @Test
    fun `wire codec preserves operation values outcomes and facts without cleanup fields`() {
        val values = listOf(
            OperationValue.Null,
            OperationValue.BooleanValue(true),
            OperationValue.SignedIntegerValue(Long.MIN_VALUE.toString()),
            OperationValue.UnsignedIntegerValue(ULong.MAX_VALUE.toString()),
            OperationValue.DecimalValue("-12.5"),
            OperationValue.StringValue("value"),
            OperationValue.BytesValue(byteArrayOf(0, 1, -1)),
            OperationValue.ListValue(listOf(OperationValue.StringValue("nested"))),
            OperationValue.ObjectValue(mapOf("z" to OperationValue.BooleanValue(false), "a" to OperationValue.Null)),
        )
        values.forEach { value ->
            val decoded = RunExecutionWireCodec.operationValue(RunExecutionWireCodec.operationValue(value))
            if (value is OperationValue.BytesValue) assertContentEquals(value.value, (decoded as OperationValue.BytesValue).value)
            else assertEquals(value, decoded)
        }
        val ref = OperationRef<Any, Any>("dev.test.contract", "op.sample")
        val outcomes = listOf(
            OperationOutcome.Completed(OperationValue.StringValue("ok"), ExternalEffectState.APPLIED),
            OperationOutcome.Refused("refused.code", "refused"),
            OperationOutcome.Failed("failed.code", "failed", ExternalEffectState.HELD),
            OperationOutcome.Cancelled(ExternalEffectState.NONE),
            OperationOutcome.Unknown("unknown.code", "unknown", ExternalEffectState.UNKNOWN),
        )
        outcomes.forEachIndexed { index, outcome ->
            val terminal = PluginRunTerminal(
                "wire-$index",
                outcome,
                listOf(OperationFact(OperationInvocationId(1), ref, OperationTerminal.values()[index], outcome.effectForTest(), null)),
                if (index == outcomes.lastIndex) "runtime failure" else null,
            )
            val wire = RunExecutionWireCodec.terminal(terminal)
            val decoded = RunExecutionWireCodec.terminal(wire)
            assertEquals(terminal.runId, decoded.runId)
            assertEquals(terminal.primaryOutcome, decoded.primaryOutcome)
            assertEquals(terminal.facts, decoded.facts)
            assertEquals(terminal.runtimeFailure, decoded.runtimeFailure)
            assertFalse(kotlinx.serialization.json.Json.encodeToString(
                org.lsposed.lsprivilege.plugin.host.v2.rpc.PluginRunTerminalWire.serializer(), wire,
            ).contains("cleanupFacts"))
        }
    }

    @Test
    fun `wire codec rejects invalid canonical values duplicate objects and invalid refs`() {
        assertFailsWith<IllegalArgumentException> {
            RunExecutionWireCodec.operationValue(OperationValueWire.SignedIntegerValue("01"))
        }
        assertFailsWith<IllegalArgumentException> {
            RunExecutionWireCodec.operationValue(OperationValueWire.UnsignedIntegerValue("-1"))
        }
        assertFailsWith<IllegalArgumentException> {
            RunExecutionWireCodec.operationValue(OperationValueWire.DecimalValue("1.0"))
        }
        assertFailsWith<IllegalArgumentException> {
            RunExecutionWireCodec.operationValue(
                OperationValueWire.ObjectValue(
                    listOf(ObjectEntryWire("same", OperationValueWire.Null), ObjectEntryWire("same", OperationValueWire.Null)),
                ),
            )
        }
        assertFailsWith<IllegalArgumentException> {
            RunExecutionWireCodec.operationRef(org.lsposed.lsprivilege.plugin.host.v2.rpc.OperationRefWire("bad id", "op.sample"))
        }
    }

    @Test
    fun `snapshot splits once and physical workspace carries no Q authority`() = runBlocking {
        prepared("split-only").use { prepared ->
            assertFailsWith<IllegalStateException> { prepared.snapshot.split() }
            assertEquals(setOf("runId", "hostApiMajor", "hostApiMinor", "kind", "executionDomain", "activationDomain", "locale", "root", "modules", "files", "configurations", "artifacts", "plugins", "operationBindings", "resources", "closed"), prepared.workspaceFieldNames().filterNot { it.startsWith("$") }.toSet())
            assertEquals(hostFixtureOperationRef(), prepared.invocation.operation)
            assertEquals(OperationValue.ObjectValue::class, prepared.invocation.request::class)
        }
    }

    @Test
    fun `real kRPC happy path and late cancel preserve one original terminal`() = runBlocking {
        prepared("rpc-happy").use { prepared ->
            prepared.rpc(this).use { rpc ->
                val commands = Channel<RunHostCommand>(Channel.UNLIMITED)
                val events = rpc.client.execution.execute(prepared.request, commands.receiveAsFlow()).toList()
                commands.trySend(RunHostCommand.Cancel)
                assertEquals(prepared.runId, assertIs<WorkerEvent.Started>(events.first()).runId)
                val terminal = RunExecutionWireCodec.terminal(assertIs<WorkerEvent.Terminal>(events.single { it is WorkerEvent.Terminal }).terminal)
                assertEquals(OperationOutcome.Completed(OperationValue.StringValue("ran:rpc-happy"), ExternalEffectState.NONE), terminal.primaryOutcome)
                assertEquals(0, prepared.messages().count { it == "FIXTURE_STOP_REQUESTED" })
            }
        }
    }

    @Test
    fun `worker registers packaged JNA paths before plugin class initialization`() = runBlocking {
        val registered = AtomicReference<Path?>()
        val sentinelObservedRegistration = AtomicBoolean(false)
        val configurer = NativeLibrarySearchPathConfigurer { logicalName, directory ->
            assertEquals("fixture_native", logicalName)
            registered.set(directory)
            System.setProperty("lsprivilege.test.native.search.path", "registered:$directory")
        }
        val observingFactory = object : ModuleClassLoaderFactory {
            private val delegate = JvmModuleClassLoaderFactory()

            override fun open(
                source: ModuleCodeSource,
                dependencies: List<ModuleRuntimeClassLoader>,
                platformLoader: ClassLoader,
            ): ModuleRuntimeClassLoader {
                val expectedDirectory = requireNotNull(registered.get())
                assertEquals(listOf(expectedDirectory), source.nativeLibrarySearchPath)
                val module = delegate.open(source, dependencies, platformLoader)
                val sentinel = Class.forName(
                    "dev.lsprivilege.hostfixture.HostFixtureNativeSearchOrderSentinel",
                    true,
                    module.classLoader,
                )
                sentinelObservedRegistration.set(sentinel.getField("registrationObserved").getBoolean(null))
                return module
            }
        }
        try {
            prepared(
                "native-search-order",
                includeNativeLibrary = true,
                workerClassLoaders = observingFactory,
                nativeLibrarySearchPathConfigurer = configurer,
            ).use { prepared ->
                prepared.rpc(this).use { rpc ->
                    val events = rpc.client.execution.execute(
                        prepared.request,
                        Channel<RunHostCommand>(Channel.UNLIMITED).receiveAsFlow(),
                    ).toList()
                    val terminal = RunExecutionWireCodec.terminal(
                        assertIs<WorkerEvent.Terminal>(events.single { it is WorkerEvent.Terminal }).terminal,
                    )
                    assertEquals(
                        OperationOutcome.Completed(OperationValue.StringValue("ran:native-search-order"), ExternalEffectState.NONE),
                        terminal.primaryOutcome,
                    )
                }
            }
            assertTrue(registered.get() != null)
            assertTrue(sentinelObservedRegistration.get())
        } finally {
            System.clearProperty("lsprivilege.test.native.search.path")
        }
        Unit
    }

    @Test
    fun `one composite kRPC connector keeps logging and execution independent`() = runBlocking {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        System.getProperties()[STOP_HANDLER_ENTERED_PROPERTY] = entered
        System.getProperties()[STOP_HANDLER_RELEASE_PROPERTY] = release
        prepared("gated-stop-handler").use { prepared ->
            val identity = RunLoggingIdentity(prepared.runId, 1)
            RunHostLoggingSession(identity).use { logging ->
                prepared.compositeRpc(this, logging).use { rpc ->
                    val replies = Channel<BarrierResult>(Channel.UNLIMITED)
                    val records = Collections.synchronizedList(mutableListOf<String>())
                    val loggingCall = launch {
                        rpc.client.logging.connect(identity, replies.receiveAsFlow()).collect { item ->
                            when (item) {
                                is WorkerLogItem.Record -> records += item.value.message
                                is WorkerLogItem.Barrier -> replies.send(BarrierResult(item.value.id, complete = true))
                            }
                        }
                    }
                    val commands = Channel<RunHostCommand>(Channel.UNLIMITED)
                    val execution = async { rpc.client.execution.execute(prepared.request, commands.receiveAsFlow()).toList() }
                    try {
                        prepared.awaitEvent("FIXTURE_RUN_WAITING gated-stop-handler")
                        logging.logger("lsprivilege.test.composite").info("composite-record")
                        assertTrue(logging.awaitFlushed().complete)
                        assertEquals(listOf("composite-record"), records)
                        logging.close()
                        loggingCall.join()
                        assertFalse(execution.isCompleted, "logging EOS terminated the active execution call")
                        commands.send(RunHostCommand.Cancel)
                        awaitLatch(entered, "composite cancel did not enter the stop handler")
                        assertFalse(execution.isCompleted)
                    } finally {
                        release.countDown()
                    }
                    val terminal = RunExecutionWireCodec.terminal(
                        assertIs<WorkerEvent.Terminal>(withTimeout(5_000) { execution.await() }.last()).terminal,
                    )
                    assertEquals(
                        OperationOutcome.Completed(OperationValue.StringValue("ran:gated-stop-handler"), ExternalEffectState.NONE),
                        terminal.primaryOutcome,
                    )
                    assertEquals(terminal.primaryOutcome, RunExecutionWireCodec.terminal(
                        assertIs<WorkerEvent.Terminal>(execution.await().last()).terminal,
                    ).primaryOutcome)
                    assertEquals(1, rpc.connectorCount)
                    assertEquals(1, rpc.serverCount)
                }
            }
        }
    }

    @Test
    fun `pre-execute workspace close failure retains owner for retry`() {
        val attempts = AtomicInteger()
        prepared(
            "rpc-happy",
            RunExecutionSessionTestHooks(
                closeWorkspace = { workspace ->
                    if (attempts.incrementAndGet() == 1) error("injected workspace close failure")
                    workspace.close()
                },
            ),
        ).use { prepared ->
            assertFailsWith<IllegalStateException> { prepared.closeExecutionService() }
            assertTrue(Files.exists(prepared.workspace.root), "failed close discarded the workspace owner")
            prepared.closeExecutionService()
            assertEquals(2, attempts.get())
            assertFalse(Files.exists(prepared.workspace.root))
            assertFailsWith<IllegalStateException> {
                runBlocking {
                    prepared.service.rpc.execute(
                        prepared.request,
                        Channel<RunHostCommand>(1).receiveAsFlow(),
                    ).toList()
                }
            }
        }
    }

    @Test
    fun `concurrent pre-execute close shares one failed attempt before retry`() {
        val attempts = AtomicInteger()
        val start = CountDownLatch(1)
        val actionsEntered = CountDownLatch(2)
        val physicalCloseEntered = CountDownLatch(1)
        val releasePhysicalClose = CountDownLatch(1)
        val sharedFailure = IllegalStateException("shared workspace close failure")
        prepared(
            "rpc-happy",
            RunExecutionSessionTestHooks(
                onWorkspaceCloseAction = { actionsEntered.countDown() },
                closeWorkspace = { workspace ->
                    if (attempts.incrementAndGet() == 1) {
                        physicalCloseEntered.countDown()
                        check(releasePhysicalClose.await(5, TimeUnit.SECONDS))
                        throw sharedFailure
                    }
                    workspace.close()
                },
            ),
        ).use { prepared ->
            val executor = java.util.concurrent.Executors.newFixedThreadPool(2)
            try {
                val closes = List(2) {
                    executor.submit<Throwable?> {
                        check(start.await(5, TimeUnit.SECONDS))
                        runCatching { prepared.closeExecutionService() }.exceptionOrNull()
                    }
                }
                start.countDown()
                assertTrue(physicalCloseEntered.await(5, TimeUnit.SECONDS))
                assertTrue(actionsEntered.await(5, TimeUnit.SECONDS), "both close calls did not join the same in-flight attempt")
                assertEquals(1, attempts.get(), "concurrent close started a second physical attempt")
                releasePhysicalClose.countDown()
                closes.forEach { close -> assertSame(sharedFailure, close.get(5, TimeUnit.SECONDS)) }
                assertEquals(1, attempts.get())
                assertTrue(Files.exists(prepared.workspace.root), "shared failure discarded the workspace owner")

                prepared.closeExecutionService()
                assertEquals(2, attempts.get())
                assertFalse(Files.exists(prepared.workspace.root))
            } finally {
                start.countDown()
                releasePhysicalClose.countDown()
                executor.shutdownNow()
            }
        }
    }

    @Test
    fun `worker requestStop is nonblocking and active close waits for cooperative terminal`() = runBlocking {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val stopReturned = CountDownLatch(1)
        val closeWaitEntered = CountDownLatch(1)
        val closeReturned = CountDownLatch(1)
        System.getProperties()[STOP_HANDLER_ENTERED_PROPERTY] = entered
        System.getProperties()[STOP_HANDLER_RELEASE_PROPERTY] = release
        prepared(
            "gated-stop-handler",
            RunExecutionSessionTestHooks(beforeSessionCloseTerminalAwait = closeWaitEntered::countDown),
        ).use { prepared ->
            prepared.rpc(this).use { rpc ->
                val events = async {
                    rpc.client.execution.execute(prepared.request, Channel<RunHostCommand>(1).receiveAsFlow()).toList()
                }
                var closer: Thread? = null
                try {
                    prepared.awaitEvent("FIXTURE_RUN_WAITING gated-stop-handler")
                    val stopper = thread {
                        prepared.service.requestStop()
                        stopReturned.countDown()
                    }
                    awaitLatch(stopReturned, "worker requestStop blocked on the stop handler")
                    awaitLatch(entered, "worker requestStop did not deliver the stop handler")
                    stopper.join()
                    closer = thread {
                        prepared.closeExecutionService()
                        closeReturned.countDown()
                    }
                    awaitLatch(closeWaitEntered, "active close did not enter terminal wait")
                    assertEquals(1L, closeReturned.count, "active close returned before cooperative cleanup")
                    assertFalse(events.isCompleted, "worker requestStop cancelled the operation job")
                } finally {
                    release.countDown()
                    closer?.let { settleThread(it) }
                }
                assertEquals(0L, closeReturned.count)
                val terminal = RunExecutionWireCodec.terminal(assertIs<WorkerEvent.Terminal>(events.await().last()).terminal)
                assertEquals(
                    OperationOutcome.Completed(OperationValue.StringValue("ran:gated-stop-handler"), ExternalEffectState.NONE),
                    terminal.primaryOutcome,
                )
                assertEquals(1, prepared.messages().count { it == "FIXTURE_STOP_REQUESTED" })
            }
        }
    }

    @Test
    fun `normal Cancel keeps call open through gated handler and conservative failure terminal`() = runBlocking {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        System.getProperties()[STOP_HANDLER_ENTERED_PROPERTY] = entered
        System.getProperties()[STOP_HANDLER_RELEASE_PROPERTY] = release
        prepared("gated-stop-handler").use { prepared ->
            prepared.rpc(this).use { rpc ->
                val commands = Channel<RunHostCommand>(Channel.UNLIMITED)
                val started = kotlinx.coroutines.CompletableDeferred<Unit>()
                val result = async {
                    rpc.client.execution.execute(prepared.request, commands.receiveAsFlow())
                        .onEach { if (it is WorkerEvent.Started) started.complete(Unit) }
                        .toList()
                }
                try {
                    withTimeout(2_000) { started.await() }
                    prepared.awaitEvent("FIXTURE_RUN_WAITING gated-stop-handler")
                    commands.send(RunHostCommand.Cancel)
                    awaitLatch(entered, "stop handler did not enter")
                    assertFalse(result.isCompleted)
                } finally {
                    release.countDown()
                }
                val terminal = RunExecutionWireCodec.terminal(
                    assertIs<WorkerEvent.Terminal>(withTimeout(5_000) { result.await() }.last()).terminal,
                )
                assertEquals(OperationOutcome.Completed(OperationValue.StringValue("ran:gated-stop-handler"), ExternalEffectState.NONE), terminal.primaryOutcome)
            }
        }

        System.getProperties().remove(STOP_HANDLER_ENTERED_PROPERTY)
        System.getProperties().remove(STOP_HANDLER_RELEASE_PROPERTY)
        prepared("stop-handler-failure").use { prepared ->
            lateinit var sealedTerminal: PluginRunTerminal
            prepared.rpc(this).use { rpc ->
                val commands = Channel<RunHostCommand>(Channel.UNLIMITED)
                val result = async { rpc.client.execution.execute(prepared.request, commands.receiveAsFlow()).toList() }
                prepared.awaitEvent("FIXTURE_RUN_WAITING stop-handler-failure")
                commands.send(RunHostCommand.Cancel)
                val terminal = RunExecutionWireCodec.terminal(assertIs<WorkerEvent.Terminal>(result.await().last()).terminal)
                sealedTerminal = terminal
                assertEquals(
                    OperationOutcome.Completed(
                        OperationValue.StringValue("ran:stop-handler-failure"),
                        ExternalEffectState.NONE,
                    ),
                    terminal.primaryOutcome,
                )
            }
            prepared.closeExecutionService()
            prepared.closeExecutionService()
            assertEquals(1, prepared.messages().count { it == "FIXTURE_STOP_REQUESTED" })
            assertEquals(
                OperationOutcome.Completed(
                    OperationValue.StringValue("ran:stop-handler-failure"),
                    ExternalEffectState.NONE,
                ),
                sealedTerminal.primaryOutcome,
            )
        }
    }

    @Test
    fun `transport cancellation before Started delivery still settles the local session`() = runBlocking {
        val beforeStarted = CountDownLatch(1)
        val releaseStarted = kotlinx.coroutines.CompletableDeferred<Unit>()
        val stopHandlerEntered = CountDownLatch(1)
        val openedSession = AtomicReference<PluginRunSession>()
        System.getProperties()[STOP_HANDLER_ENTERED_PROPERTY] = stopHandlerEntered
        val hooks = RunExecutionSessionTestHooks(
            afterSessionOpenedBeforeStarted = { session ->
                openedSession.set(session)
                beforeStarted.countDown()
                releaseStarted.await()
            },
        )
        prepared("cooperative-stop", hooks).use { prepared ->
            val rpc = prepared.rpc(this)
            val hostEvents = Collections.synchronizedList(mutableListOf<WorkerEvent>())
            val collection = async {
                rpc.client.execution.execute(prepared.request, Channel<RunHostCommand>(1).receiveAsFlow())
                    .collect { hostEvents += it }
            }
            awaitLatch(beforeStarted, "session did not open before Started delivery")
            prepared.awaitEvent("FIXTURE_RUN_WAITING cooperative-stop")
            collection.cancel(kotlinx.coroutines.CancellationException("transport interrupted before Started"))
            releaseStarted.complete(Unit)
            runCatching { collection.await() }
            awaitLatch(stopHandlerEntered, "local cooperative stop was not delivered")
            val terminal = withTimeout(5_000) { requireNotNull(openedSession.get()).await() }
            assertEquals(OperationOutcome.Completed(OperationValue.StringValue("ran:cooperative-stop"), ExternalEffectState.NONE), terminal.primaryOutcome)
            assertTrue(hostEvents.isEmpty(), "Host must not observe a terminal when Started was never delivered")
            assertEquals(1, prepared.messages().count { it == "FIXTURE_STOP_REQUESTED" })
            rpc.close()
        }
    }

    @Test
    fun `collector cancellation command close duplicate invalid and close ordering stay conservative`() = runBlocking {
        prepared("cooperative-stop").use { prepared ->
            prepared.rpc(this).use { rpc ->
                val commands = Channel<RunHostCommand>(Channel.UNLIMITED)
                val events = async { rpc.client.execution.execute(prepared.request, commands.receiveAsFlow()).toList() }
                prepared.awaitEvent("FIXTURE_RUN_WAITING cooperative-stop")
                commands.close()
                val terminal = RunExecutionWireCodec.terminal(assertIs<WorkerEvent.Terminal>(events.await().last()).terminal)
                prepared.awaitEvent("FIXTURE_STOP_REQUESTED")
                assertEquals(1, prepared.messages().count { it == "FIXTURE_STOP_REQUESTED" })
                assertFailsWith<IllegalStateException> {
                    rpc.client.execution.execute(prepared.request, Channel<RunHostCommand>(1).receiveAsFlow()).toList()
                }
            }
        }

        prepared("cooperative-stop").use { prepared ->
            prepared.rpc(this).use { rpc ->
                assertFailsWith<IllegalArgumentException> {
                    rpc.client.execution.execute(prepared.request.copy(runId = "wrong"), Channel<RunHostCommand>(1).receiveAsFlow()).toList()
                }
            }
        }

        prepared("invalid-request").use { prepared ->
            prepared.rpc(this).use { rpc ->
                assertFailsWith<IllegalArgumentException> {
                    rpc.client.execution.execute(
                        prepared.request.copy(request = OperationValueWire.StringValue("wrong-shape")),
                        Channel<RunHostCommand>(1).receiveAsFlow(),
                    ).toList()
                }
            }
        }

        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val closeWaitEntered = CountDownLatch(1)
        System.getProperties()[STOP_HANDLER_ENTERED_PROPERTY] = entered
        System.getProperties()[STOP_HANDLER_RELEASE_PROPERTY] = release
        prepared(
            "gated-stop-handler",
            RunExecutionSessionTestHooks(beforeSessionCloseTerminalAwait = closeWaitEntered::countDown),
        ).use { prepared ->
            val rpc = prepared.rpc(this)
            val commands = Channel<RunHostCommand>(Channel.UNLIMITED)
            val collection = async { rpc.client.execution.execute(prepared.request, commands.receiveAsFlow()).toList() }
            val closeReturned = CountDownLatch(1)
            var closer: Thread? = null
            try {
                prepared.awaitEvent("FIXTURE_RUN_WAITING gated-stop-handler")
                collection.cancel(kotlinx.coroutines.CancellationException("host collector gone"))
                runCatching { collection.await() }
                awaitLatch(entered, "stop handler did not enter")
                val stopper = thread { repeat(16) { prepared.service.requestStop() } }
                closer = thread {
                    prepared.closeExecutionService()
                    closeReturned.countDown()
                }
                stopper.join()
                awaitLatch(closeWaitEntered, "close did not enter the active-session wait path")
                assertEquals(1L, closeReturned.count, "close returned before the stop handler was released")
            } finally {
                release.countDown()
                closer?.let { settleThread(it) }
                collection.cancel()
                kotlinx.coroutines.withTimeoutOrNull(2_000) { collection.join() }
                runCatching { rpc.close() }
            }
            assertEquals(0L, closeReturned.count, "close did not return after the stop handler was released")
            assertEquals(1, prepared.messages().count { it == "FIXTURE_STOP_REQUESTED" })
        }

        val terminalReady = CountDownLatch(1)
        val allowTerminalPublish = kotlinx.coroutines.CompletableDeferred<Unit>()
        val unexpectedCloseWaitHook = CountDownLatch(1)
        val closeStarted = CountDownLatch(1)
        val closeReadyDecision = CountDownLatch(1)
        val closeSawReady = AtomicReference<Boolean>()
        val closeReturned = CountDownLatch(1)
        val readySession = AtomicReference<PluginRunSession>()
        prepared(
            "rpc-happy",
            RunExecutionSessionTestHooks(
                afterSessionOpenedBeforeStarted = { readySession.set(it) },
                beforeSessionCloseTerminalAwait = unexpectedCloseWaitHook::countDown,
                afterTerminalReadyBeforePublish = {
                    terminalReady.countDown()
                    allowTerminalPublish.await()
                },
                afterCloseReadyDecisionBeforeAwait = { ready ->
                    closeSawReady.set(ready)
                    closeReadyDecision.countDown()
                },
            ),
        ).use { prepared ->
            val rpc = prepared.rpc(this)
            val events = async {
                rpc.client.execution.execute(prepared.request, Channel<RunHostCommand>(1).receiveAsFlow()).toList()
            }
            var completionHeldMonitor: kotlinx.coroutines.Deferred<Boolean>? = null
            var closer: Thread? = null
            try {
                awaitLatch(terminalReady, "terminal did not enter the ready-before-publish window")
                val session = requireNotNull(readySession.get())
                completionHeldMonitor = async(
                    kotlinx.coroutines.Dispatchers.Unconfined,
                    start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED,
                ) {
                    session.await()
                    Thread.holdsLock(session)
                }
                closer = thread {
                    closeStarted.countDown()
                    prepared.closeExecutionService()
                    closeReturned.countDown()
                }
                awaitLatch(closeStarted, "ready-window close did not start")
                awaitLatch(closeReadyDecision, "close did not make its terminal-ready decision")
                assertEquals(true, closeSawReady.get(), "close did not observe the ready-before-publish terminal")
                assertEquals(1L, unexpectedCloseWaitHook.count, "ready terminal must not trigger the pre-ready close hook")
                assertEquals(1L, closeReturned.count, "close returned before terminal publication")
            } finally {
                allowTerminalPublish.complete(Unit)
                closer?.let { settleThread(it) }
                kotlinx.coroutines.withTimeoutOrNull(2_000) { events.join() }
                runCatching { rpc.close() }
            }
            assertEquals(0L, closeReturned.count, "close did not return after terminal publication")
            assertFalse(requireNotNull(completionHeldMonitor).await(), "terminal completion resumed an inline continuation while holding the session monitor")
            assertIs<WorkerEvent.Terminal>(events.await().last())
        }
        Unit
    }

    private suspend fun settleThread(thread: Thread) {
        val joined = kotlinx.coroutines.withTimeoutOrNull(2_000) {
            while (thread.isAlive) kotlinx.coroutines.delay(10)
        } != null
        if (!joined) {
            thread.interrupt()
            kotlinx.coroutines.withTimeoutOrNull(2_000) {
                while (thread.isAlive) kotlinx.coroutines.delay(10)
            }
        }
    }

    private suspend fun awaitLatch(latch: CountDownLatch, message: String) {
        withTimeout(2_000) {
            while (latch.count != 0L) {
                kotlinx.coroutines.delay(10)
            }
        }
        assertEquals(0L, latch.count, message)
    }

    private fun prepared(
        profile: String,
        testHooks: RunExecutionSessionTestHooks = RunExecutionSessionTestHooks(),
        includeNativeLibrary: Boolean = false,
        workerClassLoaders: ModuleClassLoaderFactory = JvmModuleClassLoaderFactory(),
        nativeLibrarySearchPathConfigurer: NativeLibrarySearchPathConfigurer? = null,
    ): PreparedExecution {
        System.setProperty(FIXTURE_PROFILE_PROPERTY, profile)
        val root = createTempDirectory("run-execution-rpc")
        val manager = PluginManager(root, ANDROID_ARM64_HOST)
        manager.installExternal(packageArchive(root.resolve("fixture.glplugin.zip"), includeNativeLibrary))
        val events = Collections.synchronizedList(mutableListOf<LogEvent>())
        Log4jRuntime.start(listOf(TestAppender(events)))
        val classLoaders = JvmModuleClassLoaderFactory()
        val environment = PluginRuntimeEnvironment(
            messages = object : PluginMessages {
                override val locale = kotlinx.coroutines.flow.MutableStateFlow("en")
                override fun message(key: String, arguments: Map<String, org.lsposed.lsprivilege.plugin.api.v2.PluginValue>) = key
            },
            loggerProvider = Log4jRuntime::getLogger,
        )
        val runtimeSet = assertNotNull(manager.buildRuntime(classLoaders, environment).runtime)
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
        val source = ui.openSource(consumer, slot, sourceEntry.exactRef, ExecutionDomain.APP_UID, TargetFingerprint("fixture", "target-a"))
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
        val parts = snapshot.split()
        val workspace = coordinator.materializer().materialize(parts.physical)
        val service = RunExecutionSessionService(
            workspace,
            workerClassLoaders,
            environment,
            testHooks,
            nativeLibrarySearchPathConfigurer ?: platformNativeLibrarySearchPathConfigurer(),
        )
        val request = org.lsposed.lsprivilege.plugin.host.v2.rpc.RunExecuteRequest(
            workspace.runId,
            RunExecutionWireCodec.caller(parts.invocation.caller),
            RunExecutionWireCodec.operationRef(parts.invocation.operation),
            RunExecutionWireCodec.operationValue(parts.invocation.request),
        )
        return PreparedExecution(snapshot, parts.invocation, workspace, service, request, runtimeSet, data, ui, consumer, events)
    }

    private fun packageArchive(path: Path, includeNativeLibrary: Boolean = false): Path {
        val codeRoot = Path.of(requireNotNull(System.getProperty("lsprivilege.host.fixture.jar")))
        val codeBytes = Files.readAllBytes(codeRoot)
        val nativePath = "lib/arm64-v8a/libfixture_native.so"
        val nativeBytes = "synthetic native payload".encodeToByteArray()
        val nativeFile = if (includeNativeLibrary) {
            ", {\"path\":\"$nativePath\",\"usage\":\"native-library\",\"sha256\":\"${sha256(nativeBytes)}\"}"
        } else ""
        val nativeDeclaration = if (includeNativeLibrary) {
            "{\"logicalName\":\"fixture_native\",\"path\":\"$nativePath\",\"platform\":\"ANDROID\",\"architecture\":\"ARM64\",\"elfClass\":64,\"elfMachine\":183}"
        } else ""
        val operationFragment = resourceText("META-INF/lsprivilege/operations/dev.lsprivilege.hostfixture_main_attack.json")
            .trim()
            .replaceFirst("{\"moduleId\":\"main\",", "{")
        val rootOperation = hostFixtureRootOperationJson()
        val descriptorPath = "META-INF/lsprivilege/operation-descriptors/dev.lsprivilege.hostfixture_main_attack.json"
        val descriptorBytes = resourceText(descriptorPath).encodeToByteArray()
        val manifest = """
            {"format":2,"apiVersion":2,"plugin":{"groupId":"dev.lsprivilege.hostfixture","pluginId":"dev.lsprivilege.hostfixture","versionCode":1,"versionName":"Host fixture"},
             "target":{"platform":"ANDROID","architecture":"ARM64","minimumPlatformVersion":31},"hostApi":{"major":2,"minMinor":0},
             "files":[{"path":"fixture.jar","usage":"code","sha256":"${sha256(codeBytes)}"},{"path":"$descriptorPath","usage":"module-registration","sha256":"${sha256(descriptorBytes)}"}$nativeFile],
             "main":{"id":"main","loading":"REQUIRED","dependencies":[],"codeRoots":["fixture.jar"],"extensionPoints":[],"extensions":[
               {"point":"lsprivilege.consumer","id":"fixture-consumer","properties":{"rootOperation":$rootOperation,"operationContracts":["attack"],"inputAssemblerClass":"dev.lsprivilege.hostfixture.HostFixtureConsumerAssembler","optionsFactoryClass":"dev.lsprivilege.hostfixture.HostFixtureConsumerUiFactory"}},
               {"point":"lsprivilege.configurationSource","id":"fixture-provider","implementationClass":"dev.lsprivilege.hostfixture.HostFixtureSourceFactory","properties":{"outputKind":"CONFIGURATION","configurationTypeId":{"owner":{"groupId":"dev.lsprivilege.hostfixture","pluginId":"dev.lsprivilege.hostfixture"},"localId":"profile"},"domains":["APP_UID"]}},
               {"point":"lsprivilege.configurationRepository","id":"profile","implementationClass":"dev.lsprivilege.hostfixture.HostFixtureRepositoryFactory","properties":{"documentClass":"dev.lsprivilege.hostfixture.HostFixtureProfile"}},
               $operationFragment
             ],"nativeLibraries":[$nativeDeclaration],"resources":[],"i18n":[]},"content":[]}
        """.trimIndent()
        ZipOutputStream(Files.newOutputStream(path)).use { zip ->
            zip.putNextEntry(ZipEntry("manifest.json")); zip.write(manifest.encodeToByteArray()); zip.closeEntry()
            zip.putNextEntry(ZipEntry("fixture.jar")); zip.write(codeBytes); zip.closeEntry()
            zip.putNextEntry(ZipEntry(descriptorPath)); zip.write(descriptorBytes); zip.closeEntry()
            if (includeNativeLibrary) {
                zip.putNextEntry(ZipEntry(nativePath)); zip.write(nativeBytes); zip.closeEntry()
            }
        }
        return path
    }

    private fun resourceText(name: String): String =
        requireNotNull(HostFixtureProfile::class.java.classLoader.getResourceAsStream(name)).use { it.readBytes() }.decodeToString()

    private fun hostFixtureOperationRef(): OperationRef<*, *> {
        val contract = java.util.ServiceLoader.load(org.lsposed.lsprivilege.plugin.api.v2.GeneratedOperationModule::class.java)
            .flatMap { it.contracts() }
            .single { it.contractId == "attack" }
        val descriptor = requireNotNull(contract.transportAdapter).descriptor
        val operation = descriptor.operations.single { it.displayNameKey == "fixture.run" }
        return operation.ref
    }

    private fun hostFixtureRootOperationJson(): String = hostFixtureOperationRef().let { ref ->
        "{\"contractId\":\"${ref.contractId}\",\"dispatchKey\":\"${ref.dispatchKey}\"}"
    }

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { "%02x".format(it) }

    private class PreparedExecution(
        val snapshot: FrozenRunSnapshot,
        val invocation: FrozenOperationInvocation,
        val workspace: MaterializedRunWorkspace,
        val service: RunExecutionSessionService,
        val request: org.lsposed.lsprivilege.plugin.host.v2.rpc.RunExecuteRequest,
        private val runtimeSet: PluginRuntimeSet,
        private val data: PluginDataRuntime,
        private val ui: PluginUiHost,
        private val consumer: ConsumerPluginUiSession,
        private val events: MutableList<LogEvent>,
    ) : AutoCloseable {
        val runId: String get() = workspace.runId

        fun rpc(scope: kotlinx.coroutines.CoroutineScope): RpcPair {
            val hostToWorker = Channel<KrpcTransportMessage>(Channel.UNLIMITED)
            val workerToHost = Channel<KrpcTransportMessage>(Channel.UNLIMITED)
            val hostTransport = ChannelKrpcTransport(workerToHost, hostToWorker, scope.coroutineContext)
            val workerTransport = ChannelKrpcTransport(hostToWorker, workerToHost, scope.coroutineContext)
            return RpcPair(
                RunExecutionKrpcClient(hostTransport),
                RunExecutionKrpcServer(workerTransport, service.rpc),
                hostTransport,
                workerTransport,
            )
        }

        fun compositeRpc(
            scope: kotlinx.coroutines.CoroutineScope,
            logging: RunHostLoggingSession,
        ): CompositeRpcPair {
            val hostToWorker = Channel<KrpcTransportMessage>(Channel.UNLIMITED)
            val workerToHost = Channel<KrpcTransportMessage>(Channel.UNLIMITED)
            val hostTransport = ChannelKrpcTransport(workerToHost, hostToWorker, scope.coroutineContext)
            val workerTransport = ChannelKrpcTransport(hostToWorker, workerToHost, scope.coroutineContext)
            return CompositeRpcPair(
                RunHostKrpcClient(hostTransport),
                RunHostKrpcServer(workerTransport, logging.service, service.rpc),
                hostTransport,
                workerTransport,
            )
        }

        fun messages(): List<String> = synchronized(events) { events.map { it.message.formattedMessage } }
        fun closeExecutionService() = service.close()
        suspend fun awaitEvent(message: String) = withTimeout(5_000) {
            while (message !in messages()) kotlinx.coroutines.delay(10)
        }
        fun workspaceFieldNames(): Set<String> = workspace.javaClass.declaredFields.mapTo(linkedSetOf()) { it.name }

        override fun close() {
            service.close()
            consumer.close()
            ui.close()
            data.close()
            runtimeSet.close()
            Log4jRuntime.stop(3, TimeUnit.SECONDS)
        }
    }

    private class RpcPair(
        val client: RunExecutionKrpcClient,
        private val server: RunExecutionKrpcServer,
        private val hostTransport: ChannelKrpcTransport,
        private val workerTransport: ChannelKrpcTransport,
    ) : AutoCloseable {
        override fun close() {
            client.close(); server.close(); hostTransport.close(); workerTransport.close()
        }
    }

    private class CompositeRpcPair(
        val client: RunHostKrpcClient,
        private val server: RunHostKrpcServer,
        private val hostTransport: ChannelKrpcTransport,
        private val workerTransport: ChannelKrpcTransport,
    ) : AutoCloseable {
        val connectorCount: Int = 1
        val serverCount: Int = 1

        override fun close() {
            client.close(); server.close(); hostTransport.close(); workerTransport.close()
        }
    }

    private class TestAppender(private val events: MutableList<LogEvent>) :
        AbstractAppender("run-execution-rpc", null, null, true, emptyArray()) {
        override fun append(event: LogEvent) { events += event.toImmutable() }
    }

    private companion object {
        const val FIXTURE_PROFILE_PROPERTY = "lsprivilege.host.fixture.profile"
        const val STOP_HANDLER_ENTERED_PROPERTY = "lsprivilege.host.fixture.stop.entered"
        const val STOP_HANDLER_RELEASE_PROPERTY = "lsprivilege.host.fixture.stop.release"
    }
}

private fun OperationOutcome<OperationValue>.effectForTest(): ExternalEffectState = when (this) {
    is OperationOutcome.Completed -> effect
    is OperationOutcome.Refused -> ExternalEffectState.NONE
    is OperationOutcome.Failed -> effect
    is OperationOutcome.Cancelled -> effect
    is OperationOutcome.Unknown -> effect
}
