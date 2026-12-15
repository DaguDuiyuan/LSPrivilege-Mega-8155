package org.lsposed.lsprivilege.data.runhost.wire

import android.os.IBinder
import org.lsposed.lsprivilege.core.runhost.RunHostCode
import org.lsposed.lsprivilege.core.runhost.RunHostIdentity
import org.lsposed.lsprivilege.data.runhost.client.RunHostLoggingClientOwner
import org.lsposed.lsprivilege.data.runhost.client.RunHostLoggingOwner
import org.lsposed.lsprivilege.data.runhost.client.RunHostLogConnector
import org.lsposed.lsprivilege.run.IRunHost
import org.lsposed.lsprivilege.run.IRunHostCallback
import org.lsposed.lsprivilege.run.IRunHostKrpcEndpoint
import org.lsposed.lsprivilege.run.RunHostKrpcMessage
import org.lsposed.lsprivilege.run.RunHostRequest
import org.lsposed.lsprivilege.run.RunHostSnapshotReply
import org.lsposed.lsprivilege.logging.rpc.AndroidKrpcTransport
import org.lsposed.lsprivilege.logging.rpc.AndroidKrpcFailureCode
import org.lsposed.lsprivilege.logging.rpc.AndroidKrpcPeer
import org.lsposed.lsprivilege.logging.rpc.AndroidKrpcPeerMessage
import org.lsposed.lsprivilege.logging.rpc.WorkerLogItem
import org.lsposed.lsprivilege.domain.run.LogConnectorEnd
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.channels.ClosedReceiveChannelException
import kotlinx.coroutines.flow.flow
import kotlinx.rpc.krpc.KrpcTransportMessage
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowBinder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext

/** Robolectric exercises local AIDL Stub dispatch only; it does not prove cross-process delivery or peer death. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidKrpcTransportTest {
    @Test
    fun aidlCarrierPreservesStringBinaryOrderAndCloses() = runBlocking {
        val (left, right) = pair(coroutineContext, IBinder.getSuggestedMaxIpcSizeBytes())
        left.send(KrpcTransportMessage.StringMessage("rpc-string"))
        left.send(KrpcTransportMessage.BinaryMessage(byteArrayOf(0, 1, -1, 7)))

        assertEquals("rpc-string", (right.receive() as KrpcTransportMessage.StringMessage).value)
        assertArrayEquals(byteArrayOf(0, 1, -1, 7), (right.receive() as KrpcTransportMessage.BinaryMessage).value)

        left.close()
        signalRpcSendQueueDrained(left)
        val closed = runCatching { withTimeout(500L) { right.receive() } }.exceptionOrNull()
        assertTrue(closed is ClosedReceiveChannelException)

        val leftJob = requireNotNull(left.coroutineContext[Job])
        val rightJob = requireNotNull(right.coroutineContext[Job])
        withTimeout(500L) { leftJob.join() }
        withTimeout(500L) { rightJob.join() }
        assertTrue(!leftJob.isActive)
        assertTrue(!rightJob.isActive)
    }

    @Test
    fun remoteOrderlyEosAbsorbsRpcTailSendAndCompletesCarrier() = runBlocking {
        val abnormalCloses = AtomicInteger()
        val (appTransport, workerTransport) = pair(
            coroutineContext,
            IBinder.getSuggestedMaxIpcSizeBytes(),
            leftAbnormalClose = { abnormalCloses.incrementAndGet() },
        )
        val appJob = requireNotNull(appTransport.coroutineContext[Job])
        val workerJob = requireNotNull(workerTransport.coroutineContext[Job])

        workerTransport.close()
        signalRpcSendQueueDrained(workerTransport)
        assertNull(withTimeout(500L) { appTransport.awaitCloseCause() })
        runCatching { withTimeout(500L) { appTransport.receive() } }
            .also { assertTrue(it.exceptionOrNull() is ClosedReceiveChannelException) }

        // KrpcClient.close() can enqueue its endpoint cancellation after peer EOS.
        withTimeout(500L) {
            appTransport.send(KrpcTransportMessage.StringMessage("rpc-final-cancellation"))
        }
        withTimeout(500L) {
            appJob.join()
            workerJob.join()
        }
        assertTrue(!appJob.isActive)
        assertTrue(!workerJob.isActive)
        assertEquals(0, abnormalCloses.get())
        appTransport.abort()
    }

    @Test
    fun localCancellationAfterNormalCloseDoesNotReportPeerFailure() = runBlocking {
        val sendEntered = CountDownLatch(1)
        val releaseSend = CountDownLatch(1)
        val cancellationRequested = AtomicBoolean(false)
        val peer = ControlledKrpcPeer {
            sendEntered.countDown()
            check(releaseSend.await(2L, TimeUnit.SECONDS))
            if (cancellationRequested.get()) throw CancellationException("controlled local cancellation")
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val transport = AndroidKrpcTransport(
            peer,
            scope.coroutineContext,
            IBinder.getSuggestedMaxIpcSizeBytes(),
        )
        try {
            transport.send(KrpcTransportMessage.StringMessage("in-flight"))
            assertTrue(sendEntered.await(2L, TimeUnit.SECONDS))
            transport.close()
            cancellationRequested.set(true)
            scope.cancel()
            releaseSend.countDown()
            withTimeout(2_000L) { transport.coroutineContext[Job]?.join() }

            assertTrue("local cancellation was sent as peer failure: ${peer.failureCodes}", peer.failureCodes.isEmpty())
        } finally {
            releaseSend.countDown()
            scope.cancel()
        }
    }

    @Test
    fun orderlyCloseWaitsForSenderBeforeParentScopeCancellation() = runBlocking {
        val sendEntered = CountDownLatch(1)
        val releaseSend = CountDownLatch(1)
        val peer = ControlledKrpcPeer {
            sendEntered.countDown()
            check(releaseSend.await(2L, TimeUnit.SECONDS))
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val transport = AndroidKrpcTransport(
            peer,
            scope.coroutineContext,
            IBinder.getSuggestedMaxIpcSizeBytes(),
        )
        try {
            transport.send(KrpcTransportMessage.StringMessage("in-flight"))
            assertTrue(sendEntered.await(2L, TimeUnit.SECONDS))
            transport.close()
            transport.send(KrpcTransportMessage.StringMessage("rpc-tail-after-close-request"))
            signalRpcSendQueueDrained(transport)
            releaseSend.countDown()
            withTimeout(2_000L) { transport.awaitCarrierClosed() }
            scope.cancel()

            assertEquals(2, peer.sentMessages.get())
            assertEquals(1, peer.orderlyCloses.get())
            assertTrue("orderly close reported failure: ${peer.failureCodes}", peer.failureCodes.isEmpty())
        } finally {
            releaseSend.countDown()
            scope.cancel()
        }
    }

    @Test
    fun realSenderFailureStillReportsTransportFailure() = runBlocking {
        val sendFailure = IllegalStateException("controlled sender failure")
        val peer = ControlledKrpcPeer { throw sendFailure }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val abnormalCloses = AtomicInteger()
        val transport = AndroidKrpcTransport(
            peer,
            scope.coroutineContext,
            IBinder.getSuggestedMaxIpcSizeBytes(),
            onAbnormalClose = { abnormalCloses.incrementAndGet() },
        )
        try {
            transport.send(KrpcTransportMessage.StringMessage("fails-in-sender"))

            assertTrue(withTimeout(2_000L) { transport.awaitCloseCause() } === sendFailure)
            assertEquals(AndroidKrpcFailureCode.TRANSPORT_FAILURE, withTimeout(2_000L) {
                peer.failureNotice.await()
            })
            assertEquals(listOf(AndroidKrpcFailureCode.TRANSPORT_FAILURE), peer.failureCodes)
            transport.abort(IllegalStateException("duplicate terminal"))
            assertEquals(1, abnormalCloses.get())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun explicitAbortReportsIncompleteInsteadOfOrderlyEos() = runBlocking {
        val (appTransport, workerTransport) = pair(coroutineContext, IBinder.getSuggestedMaxIpcSizeBytes())
        try {
            workerTransport.abort(IllegalStateException("controlled close deadline"))

            val remoteFailure = withTimeout(2_000L) { appTransport.awaitCloseCause() }
            assertTrue(remoteFailure?.message?.contains("code=${AndroidKrpcFailureCode.TRANSPORT_FAILURE}") == true)
            val receiveFailure = runCatching { withTimeout(500L) { appTransport.receive() } }.exceptionOrNull()
            assertTrue(receiveFailure is CancellationException)
        } finally {
            appTransport.abort()
            workerTransport.abort()
        }
    }

    @Test
    fun remoteOrderlyEosCompletesOwnerAndDrainsTerminalConnector() = runBlocking {
        val host = OrderlyClosingLoggingHost()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val identity = RunHostIdentity("d".repeat(32), 4)
        val connector = RunHostLogConnector(identity)
        connector.receiveTerminal(testTerminalSnapshot(identity))
        val collection = async(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            connector.collect { }
        }
        val incomplete = mutableListOf<String>()
        // The seam drains transport input directly; production uses the typed kRPC Flow.
        val owner = RunHostLoggingClientOwner(
            host,
            identity,
            scope,
            onIncomplete = { reason ->
                incomplete += reason
                connector.finishIncomplete(reason)
            },
            loggingFlow = { transport, _, _, _ ->
                flow<WorkerLogItem> {
                    try {
                        while (true) transport.receive()
                    } catch (_: ClosedReceiveChannelException) {
                        // A transport EOS ends the injected reader normally.
                    }
                }
            },
        )
        try {
            host.closeWorkerEndpointNormally()
            withTimeout(2_000L) { owner.awaitLoggingCallClosed() }
            connector.finishDrained()

            assertEquals(LogConnectorEnd.Drained, collection.await())
            assertTrue(incomplete.isEmpty())
        } finally {
            owner.close()
            scope.cancel()
        }
    }

    @Test
    fun remoteTransportFailureMarksOwnerIncompleteWithoutEcho() = runBlocking {
        val host = OrderlyClosingLoggingHost()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val identity = RunHostIdentity("e".repeat(32), 5)
        val connector = RunHostLogConnector(identity)
        connector.receiveTerminal(testTerminalSnapshot(identity))
        val collection = async(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            connector.collect { }
        }
        val incomplete = mutableListOf<String>()
        val owner = RunHostLoggingClientOwner(
            host,
            identity,
            scope,
            onIncomplete = { reason ->
                incomplete += reason
                connector.finishIncomplete(reason)
            },
            loggingFlow = { transport, _, _, _ ->
                flow<WorkerLogItem> {
                    try {
                        while (true) transport.receive()
                    } catch (_: ClosedReceiveChannelException) {
                        // Transport failure ends the injected reader; owner records the cause.
                    }
                }
            },
        )
        try {
            host.failWorkerEndpoint(AndroidKrpcFailureCode.OVERSIZE)
            withTimeout(2_000L) { owner.awaitLoggingCallClosed() }

            assertEquals(1, incomplete.size)
            assertTrue(incomplete.single().startsWith("runhost-logging-rpc-"))
            assertTrue(owner.failureCause?.message?.contains("code=${AndroidKrpcFailureCode.OVERSIZE}") == true)
            assertTrue(collection.await() is LogConnectorEnd.Incomplete)
            assertEquals(0, host.remoteFailureNotices)
        } finally {
            owner.close()
            scope.cancel()
        }
    }

    @Test
    fun outboundOversizeClosesCarrierInsteadOfSilentlyDropping() = runBlocking {
        val (sender, receiver) = pair(coroutineContext, maximumBytes = 128)
        sender.send(KrpcTransportMessage.BinaryMessage(ByteArray(2_048) { 0x5a }))

        assertTrue(withTimeout(2_000L) { sender.awaitCloseCause() } is IllegalArgumentException)
        val closed = runCatching { withTimeout(2_000L) { sender.receive() } }.exceptionOrNull()
        assertTrue("oversize parcel did not close sender: $closed", closed is CancellationException)
        sender.close()
        receiver.close()
    }

    @Test
    fun inboundOversizeAndIllegalTagCloseReceiverTransport() = runBlocking {
        assertInboundFailureClosesTransport(
            RunHostKrpcMessage.from(org.lsposed.lsprivilege.logging.rpc.AndroidKrpcPeerMessage.Bytes(ByteArray(2_048))),
            maximumBytes = 128,
        )
        assertInboundFailureClosesTransport(RunHostKrpcMessage(tag = 99), maximumBytes = 128)
    }

    @Test
    fun inboundOversizeAndIllegalTagMarkLoggingOwnerIncomplete() = runBlocking {
        assertOwnerMarksIncomplete(
            RunHostKrpcMessage.from(
                org.lsposed.lsprivilege.logging.rpc.AndroidKrpcPeerMessage.Bytes(ByteArray(2 * 1024 * 1024)),
            ),
        )
        assertOwnerMarksIncomplete(RunHostKrpcMessage(tag = 99))
    }

    @Test
    fun remotePeerDeathLatchesIncompleteAndJoinsWithoutUncaughtFailure() = runBlocking {
        val host = DeathNotifyingLoggingHost()
        val uncaught = CompletableDeferred<Throwable>()
        val scope = CoroutineScope(
            SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, failure ->
                uncaught.complete(failure)
            },
        )
        val incomplete = mutableListOf<String>()
        val owner = RunHostLoggingClientOwner(
            host = host,
            identity = RunHostIdentity("b".repeat(32), 2),
            scope = scope,
            onIncomplete = incomplete::add,
        )
        try {
            val binderShadow = Shadow.extract<ShadowBinder>(host.workerEndpoint.asBinder())
            val deathRecipient = binderShadow.deathRecipients.single()
            deathRecipient.binderDied()

            withTimeout(2_000L) { owner.awaitLoggingCallClosed() }

            assertEquals(1, incomplete.size)
            assertTrue(incomplete.single().startsWith("runhost-logging-rpc-"))
            assertTrue(owner.failureCause is IllegalStateException)
            assertNull(withTimeoutOrNull(100L) { uncaught.await() })
        } finally {
            owner.close()
            scope.cancel()
        }
    }

    @Test
    fun localOwnerCancellationDoesNotReportRemotePeerFailure() = runBlocking {
        val host = DeathNotifyingLoggingHost()
        val uncaught = CompletableDeferred<Throwable>()
        val scope = CoroutineScope(
            SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, failure ->
                uncaught.complete(failure)
            },
        )
        val incomplete = mutableListOf<String>()
        val owner = RunHostLoggingClientOwner(
            host = host,
            identity = RunHostIdentity("c".repeat(32), 3),
            scope = scope,
            onIncomplete = incomplete::add,
        )
        try {
            scope.cancel()
            withTimeout(2_000L) { owner.awaitLoggingCallClosed() }

            assertTrue(incomplete.isEmpty())
            assertNull(owner.failureCause)
            assertNull(withTimeoutOrNull(100L) { uncaught.await() })
        } finally {
            owner.close()
        }
    }

    private suspend fun assertInboundFailureClosesTransport(
        malformed: RunHostKrpcMessage,
        maximumBytes: Int,
    ) {
        val receivingPeer = RunHostKrpcBinderEndpoint()
        val sendingPeer = RunHostKrpcBinderEndpoint(receivingPeer.binder)
        receivingPeer.connect(sendingPeer.binder)
        val receiver = AndroidKrpcTransport(receivingPeer, currentCoroutineContext(), maximumBytes)

        receivingPeer.binder.send(malformed)
        assertTrue(withTimeout(500L) { receiver.awaitCloseCause() } != null)
        val receiveFailure = runCatching { withTimeout(500L) { receiver.receive() } }.exceptionOrNull()
        assertTrue("inbound failure did not close receive: $receiveFailure", receiveFailure is CancellationException)
        val sendFailure = runCatching {
            receiver.send(KrpcTransportMessage.StringMessage("after-close"))
        }.exceptionOrNull()
        assertTrue("inbound failure left sender open: $sendFailure", sendFailure is CancellationException)
        receiver.close()
        sendingPeer.close()
    }

    private suspend fun assertOwnerMarksIncomplete(malformed: RunHostKrpcMessage) {
        val host = MalformedLoggingHost()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val incomplete = CompletableDeferred<String>()
        val owner: RunHostLoggingOwner = RunHostLoggingClientOwner(
            host = host,
            identity = RunHostIdentity("a".repeat(32), 1),
            scope = scope,
            onIncomplete = { incomplete.complete(it) },
        )
        try {
            host.inject(malformed)
            val reason = withTimeout(2_000L) { incomplete.await() }
            assertTrue("failure did not reach the logging owner: $reason", reason.startsWith("runhost-logging-rpc-"))
            withTimeout(2_000L) { owner.awaitLoggingCallClosed() }
        } finally {
            owner.close()
            scope.cancel()
        }
    }

    private class ControlledKrpcPeer(
        private val onSend: () -> Unit,
    ) : AndroidKrpcPeer {
        val failureCodes = CopyOnWriteArrayList<Int>()
        val orderlyCloses = java.util.concurrent.atomic.AtomicInteger()
        val sentMessages = java.util.concurrent.atomic.AtomicInteger()
        val failureNotice = CompletableDeferred<Int>()

        override fun send(message: AndroidKrpcPeerMessage) {
            sentMessages.incrementAndGet()
            onSend()
        }
        override fun receiveWith(receiver: (AndroidKrpcPeerMessage) -> Unit) = Unit
        override fun onDeath(handler: (Throwable?) -> Unit) = Unit
        override fun onFailure(handler: (Throwable) -> Unit) = Unit
        override fun onClose(handler: () -> Unit) = Unit
        override fun close(cause: Throwable?, failureCode: Int) {
            if (cause != null) {
                failureCodes += failureCode
                failureNotice.complete(failureCode)
            } else {
                orderlyCloses.incrementAndGet()
            }
        }
        override fun closeRemote() = Unit
        override fun parcelSize(message: AndroidKrpcPeerMessage): Int = 1
    }

    private class MalformedLoggingHost : IRunHost.Stub() {
        private lateinit var appEndpoint: IRunHostKrpcEndpoint
        private val workerEndpoint = object : IRunHostKrpcEndpoint.Stub() {
            override fun send(message: RunHostKrpcMessage) = Unit
            override fun closeTransport() = Unit
            override fun failTransport(stableCode: Int) = Unit
        }

        override fun openKrpcEndpoint(
            runId: String,
            generation: Long,
            appEndpoint: IRunHostKrpcEndpoint,
        ): IRunHostKrpcEndpoint {
            this.appEndpoint = appEndpoint
            return workerEndpoint
        }

        fun inject(message: RunHostKrpcMessage) = appEndpoint.send(message)

        override fun setCallback(runId: String, generation: Long, callback: IRunHostCallback): Int =
            RunHostCode.BAD_STATE.wireValue

        override fun prepare(request: RunHostRequest): Int = RunHostCode.BAD_STATE.wireValue
        override fun start(runId: String, generation: Long): Int = RunHostCode.BAD_STATE.wireValue
        override fun getSnapshot(runId: String, generation: Long): RunHostSnapshotReply =
            RunHostSnapshotReply().also { it.code = RunHostCode.BAD_STATE.wireValue }
        override fun cancel(runId: String, generation: Long): Int = RunHostCode.BAD_STATE.wireValue
        override fun requestClose(runId: String, generation: Long): Int = RunHostCode.BAD_STATE.wireValue
        override fun prepareExecution(preparation: org.lsposed.lsprivilege.run.RunExecutionPreparation): Int = -1
        override fun destroy() = Unit
    }

    private class DeathNotifyingLoggingHost : IRunHost.Stub() {
        val workerEndpoint = object : IRunHostKrpcEndpoint.Stub() {
            override fun send(message: RunHostKrpcMessage) = Unit
            override fun closeTransport() = Unit
            override fun failTransport(stableCode: Int) = Unit
        }

        override fun openKrpcEndpoint(
            runId: String,
            generation: Long,
            appEndpoint: IRunHostKrpcEndpoint,
        ): IRunHostKrpcEndpoint = workerEndpoint

        override fun setCallback(runId: String, generation: Long, callback: IRunHostCallback): Int =
            RunHostCode.BAD_STATE.wireValue

        override fun prepare(request: RunHostRequest): Int = RunHostCode.BAD_STATE.wireValue
        override fun start(runId: String, generation: Long): Int = RunHostCode.BAD_STATE.wireValue
        override fun getSnapshot(runId: String, generation: Long): RunHostSnapshotReply =
            RunHostSnapshotReply().also { it.code = RunHostCode.BAD_STATE.wireValue }
        override fun cancel(runId: String, generation: Long): Int = RunHostCode.BAD_STATE.wireValue
        override fun requestClose(runId: String, generation: Long): Int = RunHostCode.BAD_STATE.wireValue
        override fun prepareExecution(preparation: org.lsposed.lsprivilege.run.RunExecutionPreparation): Int = -1
        override fun destroy() = Unit
    }

    private class OrderlyClosingLoggingHost : IRunHost.Stub() {
        private lateinit var workerPeer: RunHostKrpcBinderEndpoint
        var remoteFailureNotices = 0
            private set
        private val workerEndpoint = object : IRunHostKrpcEndpoint.Stub() {
            override fun send(message: RunHostKrpcMessage) = Unit
            override fun closeTransport() = Unit
            override fun failTransport(stableCode: Int) {
                remoteFailureNotices++
            }
        }

        override fun openKrpcEndpoint(
            runId: String,
            generation: Long,
            appEndpoint: IRunHostKrpcEndpoint,
        ): IRunHostKrpcEndpoint {
            workerPeer = RunHostKrpcBinderEndpoint(appEndpoint)
            workerPeer.onFailure { remoteFailureNotices++ }
            return workerPeer.binder
        }

        fun closeWorkerEndpointNormally() = workerPeer.close()
        fun failWorkerEndpoint(stableCode: Int) = workerPeer.close(
            IllegalStateException("test worker transport failure"),
            stableCode,
        )

        override fun setCallback(runId: String, generation: Long, callback: IRunHostCallback): Int =
            RunHostCode.BAD_STATE.wireValue
        override fun prepare(request: RunHostRequest): Int = RunHostCode.BAD_STATE.wireValue
        override fun start(runId: String, generation: Long): Int = RunHostCode.BAD_STATE.wireValue
        override fun getSnapshot(runId: String, generation: Long): RunHostSnapshotReply =
            RunHostSnapshotReply().also { it.code = RunHostCode.BAD_STATE.wireValue }
        override fun cancel(runId: String, generation: Long): Int = RunHostCode.BAD_STATE.wireValue
        override fun requestClose(runId: String, generation: Long): Int = RunHostCode.BAD_STATE.wireValue
        override fun prepareExecution(preparation: org.lsposed.lsprivilege.run.RunExecutionPreparation): Int = -1
        override fun destroy() = Unit
    }

    private fun testTerminalSnapshot(identity: RunHostIdentity) =
        org.lsposed.lsprivilege.core.runhost.RunHostSnapshotModel(
            identity = identity,
            state = org.lsposed.lsprivilege.core.runhost.RunHostState.TERMINAL,
            lastCode = RunHostCode.OK,
            runCapability = org.lsposed.lsprivilege.domain.run.RunCapability.DIAGNOSTIC_ONLY,
            diagnosticOutcome = org.lsposed.lsprivilege.domain.run.DiagnosticOutcome.PASS,
            backendPrimitive = org.lsposed.lsprivilege.domain.run.StageResult.SUCCESS,
            scriptDispatch = org.lsposed.lsprivilege.domain.run.StageResult.SKIPPED,
            payloadItems = emptyList(),
            payloadOverall = org.lsposed.lsprivilege.domain.run.StageResult.SKIPPED,
            finishItems = emptyList(),
            finishOverall = org.lsposed.lsprivilege.domain.run.StageResult.SKIPPED,
            backendCleanup = org.lsposed.lsprivilege.domain.run.StageResult.SUCCESS,
            terminal = org.lsposed.lsprivilege.domain.run.RunTerminal.DIAGNOSTIC_COMPLETE,
        )

    private fun pair(
        parentContext: CoroutineContext,
        maximumBytes: Int,
        leftAbnormalClose: (Throwable) -> Unit = {},
    ): Pair<AndroidKrpcTransport, AndroidKrpcTransport> {
        val leftPeer = RunHostKrpcBinderEndpoint()
        val rightPeer = RunHostKrpcBinderEndpoint()
        leftPeer.connect(rightPeer.binder)
        rightPeer.connect(leftPeer.binder)
        return AndroidKrpcTransport(leftPeer, parentContext, maximumBytes, leftAbnormalClose) to
            AndroidKrpcTransport(rightPeer, parentContext, maximumBytes)
    }

    private fun signalRpcSendQueueDrained(transport: AndroidKrpcTransport) {
        transport.coroutineContext[Job]?.cancel(CancellationException("Transport finished"))
    }
}
