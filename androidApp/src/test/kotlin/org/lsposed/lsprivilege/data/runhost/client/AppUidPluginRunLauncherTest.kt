package org.lsposed.lsprivilege.data.runhost.client

import android.content.Context
import android.os.Binder
import android.os.IBinder
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import org.lsposed.lsprivilege.core.runhost.RunHostCode
import org.lsposed.lsprivilege.core.runhost.RunHostIdentity
import org.lsposed.lsprivilege.logging.rpc.PluginRunRemoteCommand
import org.lsposed.lsprivilege.logging.rpc.PluginRunRemoteEvent
import org.lsposed.lsprivilege.plugin.api.v2.ArtifactReader
import org.lsposed.lsprivilege.plugin.api.v2.ExactExtensionRef
import org.lsposed.lsprivilege.plugin.api.v2.OperationRef
import org.lsposed.lsprivilege.plugin.api.v2.OperationValue
import org.lsposed.lsprivilege.plugin.api.v2.OperationOutcome
import org.lsposed.lsprivilege.plugin.api.v2.ExternalEffectState
import org.lsposed.lsprivilege.plugin.api.v2.PluginArchitecture
import org.lsposed.lsprivilege.plugin.api.v2.PluginCoordinate
import org.lsposed.lsprivilege.plugin.api.v2.PluginIdentity
import org.lsposed.lsprivilege.plugin.api.v2.PluginPlatform
import org.lsposed.lsprivilege.plugin.api.v2.PluginRuntimeTarget
import org.lsposed.lsprivilege.plugin.api.v2.ReadablePayload
import org.lsposed.lsprivilege.run.IRunHost
import org.lsposed.lsprivilege.run.IRunHostCallback
import org.lsposed.lsprivilege.run.IRunHostKrpcEndpoint
import org.lsposed.lsprivilege.run.RunExecutionInputParcel
import org.lsposed.lsprivilege.run.RunExecutionPreparation
import org.lsposed.lsprivilege.run.RunHostRequest
import org.lsposed.lsprivilege.run.RunHostSnapshotReply
import org.lsposed.lsprivilege.plugin.host.v2.PreparedPluginRun
import org.lsposed.lsprivilege.plugin.host.v2.PreparedPluginRunInput
import org.lsposed.lsprivilege.plugin.host.v2.PreparedPluginRunInvocation
import org.lsposed.lsprivilege.plugin.host.v2.PluginRunTerminal
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppUidPluginRunLauncherTest {
    @Test
    fun physicalInputsExecutionCancelAndCloseUseOneFreshHostLifecycle() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val runId = "a".repeat(32)
        val payload = "prepared-input".encodeToByteArray()
        val events = CopyOnWriteArrayList<String>()
        val readerClosed = AtomicBoolean(false)
        val prepared = preparedRun(runId, payload, readerClosed) { events += "prepared-close" }
        val binder = Binder()
        val host = object : IRunHost.Stub() {
            var oldStartCalled = false
            var receivedRunId: String? = null
            var receivedDescriptor: ByteArray? = null
            var receivedBytes: ByteArray? = null
            var receivedInputFd: ParcelFileDescriptor? = null

            override fun setCallback(runId: String, generation: Long, callback: IRunHostCallback): Int =
                error("callback transport is not used by v2 execution")

            override fun prepare(request: RunHostRequest): Int = error("legacy prepare must not be called")

            override fun start(runId: String, generation: Long): Int {
                oldStartCalled = true
                return RunHostCode.OK.wireValue
            }

            override fun getSnapshot(runId: String, generation: Long): RunHostSnapshotReply =
                error("snapshot polling must not be used by v2 execution")

            override fun cancel(runId: String, generation: Long): Int =
                error("cancel is carried on the composite KRPC stream")

            override fun requestClose(runId: String, generation: Long): Int {
                events += "request-close"
                return RunHostCode.OK.wireValue
            }

            override fun openKrpcEndpoint(
                runId: String,
                generation: Long,
                appEndpoint: IRunHostKrpcEndpoint,
            ): IRunHostKrpcEndpoint = error("the injected execution/logging owner supplies its own fake transport")

            override fun prepareExecution(preparation: RunExecutionPreparation): Int {
                events += "prepare-execution"
                receivedRunId = preparation.runId
                receivedDescriptor = preparation.descriptor
                val input = preparation.inputs.single()
                receivedInputFd = input.fd
                val duplicate = ParcelFileDescriptor.dup(requireNotNull(input.fd).fileDescriptor)
                receivedBytes = ParcelFileDescriptor.AutoCloseInputStream(duplicate).use { it.readBytes() }
                return RunHostCode.OK.wireValue
            }

            override fun destroy() {
                events += "destroy"
            }

            override fun asBinder(): IBinder = binder
        }
        val sessionFactory = AppUidRunSessionOwnerFactory { _, _, _, _ ->
            object : AppUidRunSessionOwner {
                override val failureCause: Throwable? = null

                override fun execute(
                    run: PreparedPluginRun,
                    commands: Flow<PluginRunRemoteCommand>,
                ): Flow<PluginRunRemoteEvent> = flow {
                    assertEquals(runId, run.runId)
                    assertEquals("test.request", run.invocation.operation.contractId)
                    events += "execute"
                    emit(PluginRunRemoteEvent.Started(runId))
                    assertEquals(PluginRunRemoteCommand.Cancel, commands.first())
                    events += "cancel"
                    emit(
                        PluginRunRemoteEvent.Terminal(
                            PluginRunTerminal(
                                runId,
                                OperationOutcome.Completed(OperationValue.StringValue("result"), ExternalEffectState.NONE),
                                emptyList(),
                                null,
                            ),
                        ),
                    )
                }

                override suspend fun awaitLoggingCallClosed() {
                    events += "log-drain"
                }

                override fun close() {
                    events += "transport-close"
                }
            }
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val handle = AppUidPluginRunHandle(
            context,
            scope,
            kotlinx.coroutines.sync.Mutex(),
            AtomicReference(null),
            AppUidRunHostBinding { BoundAppUidRunHost(host, { events += "unbind" }) },
            sessionFactory,
            prepared,
            processDeathTimeoutMillis = 0,
        )

        handle.requestStop()
        val terminal = handle.await()
        handle.close()
        scope.cancel()

        assertEquals(runId, terminal.runId)
        assertEquals(null, terminal.runtimeFailure)
        assertEquals(
            OperationOutcome.Completed(OperationValue.StringValue("result"), ExternalEffectState.NONE),
            terminal.primaryOutcome,
        )
        assertEquals(runId, host.receivedRunId)
        assertEquals("descriptor".encodeToByteArray().toList(), host.receivedDescriptor?.toList())
        assertEquals(payload.toList(), host.receivedBytes?.toList())
        assertFalse(requireNotNull(host.receivedInputFd).fileDescriptor.valid())
        assertFalse(host.oldStartCalled)
        assertTrue(readerClosed.get())
        assertEquals(
            listOf(
                "prepare-execution",
                "prepared-close",
                "execute",
                "cancel",
                "request-close",
                "log-drain",
                "transport-close",
                "destroy",
                "unbind",
            ),
            events,
        )
    }

    @Test
    fun cancelledLauncherScopeStillClosesResourcesAndCompletesInfrastructureTerminal() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val runId = "b".repeat(32)
        val events = CopyOnWriteArrayList<String>()
        val readerClosed = AtomicBoolean(false)
        val prepared = preparedRun(runId, "input".encodeToByteArray(), readerClosed) { events += "prepared-close" }
        val host = object : IRunHost.Stub() {
            override fun setCallback(runId: String, generation: Long, callback: IRunHostCallback) = -1
            override fun prepare(request: RunHostRequest) = error("legacy prepare must not be called")
            override fun start(runId: String, generation: Long) = error("legacy start must not be called")
            override fun getSnapshot(runId: String, generation: Long) = error("snapshot polling must not be called")
            override fun cancel(runId: String, generation: Long) = error("legacy cancel must not be called")
            override fun requestClose(runId: String, generation: Long): Int {
                events += "request-close"
                return RunHostCode.OK.wireValue
            }
            override fun openKrpcEndpoint(
                runId: String,
                generation: Long,
                appEndpoint: IRunHostKrpcEndpoint,
            ) = error("test owner injects fake execution transport")
            override fun prepareExecution(preparation: RunExecutionPreparation): Int = RunHostCode.OK.wireValue
            override fun destroy() { events += "destroy" }
        }
        val executionEntered = CompletableDeferred<Unit>()
        val ownerFactory = AppUidRunSessionOwnerFactory { _, _, _, _ ->
            object : AppUidRunSessionOwner {
                override val failureCause: Throwable? = null
                override fun execute(
                    run: PreparedPluginRun,
                    commands: Flow<PluginRunRemoteCommand>,
                ): Flow<PluginRunRemoteEvent> = flow {
                    emit(PluginRunRemoteEvent.Started(runId))
                    executionEntered.complete(Unit)
                    awaitCancellation()
                }
                override suspend fun awaitLoggingCallClosed() { events += "log-drain" }
                override fun close() { events += "transport-close" }
            }
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val handle = AppUidPluginRunHandle(
            context,
            scope,
            kotlinx.coroutines.sync.Mutex(),
            AtomicReference(null),
            AppUidRunHostBinding { BoundAppUidRunHost(host, { events += "unbind" }) },
            ownerFactory,
            prepared,
            processDeathTimeoutMillis = 0,
        )

        executionEntered.await()
        scope.cancel()
        val terminal = kotlinx.coroutines.withTimeout(5_000L) { handle.await() }

        assertEquals(runId, terminal.runId)
        assertTrue(terminal.runtimeFailure != null)
        assertTrue(readerClosed.get())
        assertEquals(
            listOf("prepared-close", "request-close", "log-drain", "transport-close", "destroy", "unbind"),
            events,
        )
    }

    private fun preparedRun(
        runId: String,
        bytes: ByteArray,
        readerClosed: AtomicBoolean,
        closePrepared: () -> Unit,
    ): PreparedPluginRun {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        val reader = object : ArtifactReader {
            private var offset = 0
            override val size: Long = bytes.size.toLong()
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                if (this.offset >= bytes.size) return -1
                val count = minOf(length, bytes.size - this.offset)
                bytes.copyInto(buffer, offset, this.offset, this.offset + count)
                this.offset += count
                return count
            }
            override fun close() { readerClosed.set(true) }
        }
        val input = PreparedPluginRunInput(
            "config:test",
            bytes.size.toLong(),
            digest,
            object : ReadablePayload {
                override fun open(): ArtifactReader = reader
            },
        )
        val invocation = PreparedPluginRunInvocation(
            ExactExtensionRef(
                PluginIdentity(
                    PluginCoordinate("org.example", "caller"),
                    1L,
                    PluginRuntimeTarget(PluginPlatform.ANDROID, PluginArchitecture.ARM64, 31),
                ),
                "main",
                "test.point",
                "test-extension",
            ),
            OperationRef<Any, Any>("test.request", "dispatch"),
            OperationValue.StringValue("request"),
        )
        val constructor = PreparedPluginRun::class.java.declaredConstructors
            .single { it.parameterCount == 5 }
            .also { it.isAccessible = true }
        return constructor.newInstance(
            runId,
            "descriptor".encodeToByteArray(),
            invocation,
            listOf(input),
            AutoCloseable(closePrepared),
        ) as PreparedPluginRun
    }
}
