package com.ghostlock.app.data.runhost.wire

import android.os.ParcelFileDescriptor
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.ghostlock.app.core.runhost.RunHostCode
import com.ghostlock.app.data.runhost.RunHostEvents
import com.ghostlock.app.core.runhost.RunHostIdentity
import com.ghostlock.app.core.runhost.RunHostRequestModel
import com.ghostlock.app.data.runhost.RunHostSession
import com.ghostlock.app.data.runhost.RunHostSessionSnapshotReply
import com.ghostlock.app.core.runhost.RunHostSnapshotModel
import com.ghostlock.app.data.runhost.OwnedRunHostRequestDescriptors
import com.ghostlock.app.data.runhost.ExecutionPreparationInput
import com.ghostlock.app.run.IRunHostCallback
import com.ghostlock.app.run.RunHostRequest
import com.ghostlock.app.run.RunHostSnapshot
import com.ghostlock.app.run.RunInputArtifactParcel
import com.ghostlock.app.run.RunExecutionInputParcel
import com.ghostlock.app.run.RunExecutionPreparation
import com.ghostlock.plugin.core.v2.PluginMetadataCodecV2
import com.ghostlock.plugin.host.v2.MaterializedRunWorkspace
import com.ghostlock.logging.rpc.AndroidKrpcPeer
import com.ghostlock.logging.rpc.AndroidKrpcPeerMessage
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** AIDL endpoint validation and wire conversion over the public shared-session boundary. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [RegularFileFstatShadow::class])
class RunHostBinderEndpointTest {
    private val identity = RunHostIdentity("2".repeat(32), 3L)

    @Test
    fun invalidIdentityAndBusinessActionsMapThroughSessionPort() {
        val session = FakeRunHostSession().apply { startResult = RunHostCode.BAD_STATE }
        val endpoint = RunHostBinderEndpoint(session)
        assertEquals(RunHostCode.INVALID_REQUEST.wireValue, endpoint.setCallback("bad", 0L, callback()))
        assertEquals(RunHostCode.INVALID_REQUEST.wireValue, endpoint.getSnapshot("bad", 0L).code)
        assertEquals(RunHostCode.BAD_STATE.wireValue, endpoint.start(identity.runId, identity.generation))
        assertEquals(identity, session.lastIdentity)
    }

    @Test
    fun actualRequestParcelBudgetRejectsBeforeSharedPreparationAndClosesDecodedDescriptors() {
        val fixture = wireRequest()
        fixture.request.backendKey = "x".repeat(300_000)
        val session = FakeRunHostSession()

        assertTrue(fixture.request.parcelDataSize() > com.ghostlock.app.core.runhost.RunHostProtocol.MAX_REQUEST_PARCEL_BYTES)
        assertEquals(RunHostCode.LIMIT_EXCEEDED.wireValue, RunHostBinderEndpoint(session).prepare(fixture.request))
        assertEquals(0, session.prepareCalls.get())
        assertDecodedDescriptorsClosed(fixture)
    }

    @Test
    fun malformedGeneratedModelRejectsBeforeCallingSharedPort() {
        val fixture = wireRequest()
        fixture.request.artifacts.single().kind = Int.MAX_VALUE
        val session = FakeRunHostSession()

        assertEquals(RunHostCode.INVALID_REQUEST.wireValue, RunHostBinderEndpoint(session).prepare(fixture.request))
        assertEquals(0, session.prepareCalls.get())
        assertDecodedDescriptorsClosed(fixture)
    }

    @Test
    fun validRequestDuplicatesOwnedDescriptorsAndAlwaysClosesBinderDescriptors() {
        val fixture = wireRequest()
        val session = FakeRunHostSession().apply { prepareResult = RunHostCode.NOT_READY }

        assertEquals(RunHostCode.NOT_READY.wireValue, RunHostBinderEndpoint(session).prepare(fixture.request))
        assertEquals(1, session.prepareCalls.get())
        assertEquals(identity.runId, session.preparedModel?.runId)
        assertDecodedDescriptorsClosed(fixture)
    }

    @Test
    fun executionPreparationDuplicatesCapabilityClosesBinderInputAndLocksOutLegacyMode() {
        val path = Files.writeString(Files.createTempFile("execution-input", ".bin"), "physical")
        val source = ParcelFileDescriptor.open(path.toFile(), ParcelFileDescriptor.MODE_READ_ONLY)
        val preparation = RunExecutionPreparation().also { wire ->
            wire.runId = identity.runId
            wire.generation = identity.generation
            wire.descriptor = "{}".encodeToByteArray()
            wire.inputs = listOf(RunExecutionInputParcel().also { input ->
                input.fileId = "manifest"
                input.byteCount = Files.size(path)
                input.sha256 = "0".repeat(64)
                input.fd = source
            })
        }
        val session = FakeRunHostSession()
        val endpoint = RunHostBinderEndpoint(session)

        assertEquals(RunHostCode.OK.wireValue, endpoint.prepareExecution(preparation))
        assertEquals(1, session.executionPrepareCalls.get())
        assertFalse(source.fileDescriptor.valid())
        assertEquals(RunHostCode.BAD_STATE.wireValue, endpoint.prepare(wireRequest().request))
    }

    @Test
    fun legacyModeRejectsExecutionPreparationAndStillClosesBinderInput() {
        val endpoint = RunHostBinderEndpoint(FakeRunHostSession())
        assertEquals(RunHostCode.OK.wireValue, endpoint.prepare(wireRequest().request))
        val path = Files.writeString(Files.createTempFile("execution-input", ".bin"), "physical")
        val source = ParcelFileDescriptor.open(path.toFile(), ParcelFileDescriptor.MODE_READ_ONLY)
        val preparation = RunExecutionPreparation().also { wire ->
            wire.runId = identity.runId
            wire.generation = identity.generation
            wire.descriptor = byteArrayOf()
            wire.inputs = listOf(RunExecutionInputParcel().also { it.fd = source })
        }
        assertEquals(RunHostCode.BAD_STATE.wireValue, endpoint.prepareExecution(preparation))
        assertFalse(source.fileDescriptor.valid())
    }

    @Test
    fun executionWorkspaceLateBindsExactlyOnceForEndpointFirstAndPrepareFirst() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf(true, false).forEach { endpointFirst ->
            val session = testSession(context) {}
            val endpoint = RunHostBinderEndpoint(session)
            val fixture = validExecutionPreparation(context)
            val peer = NoopAndroidKrpcPeer()
            try {
                if (endpointFirst) assertEquals(RunHostCode.OK, session.openLogging(identity, peer))
                assertEquals(RunHostCode.OK.wireValue, endpoint.prepareExecution(fixture.first))
                if (!endpointFirst) assertEquals(RunHostCode.OK, session.openLogging(identity, peer))
                val boundService = boundExecutionService(session)
                assertTrue(boundService != null)
                assertEquals(RunHostCode.BAD_STATE, session.openLogging(identity, NoopAndroidKrpcPeer()))
                val duplicate = executionPreparation()
                try {
                    assertEquals(RunHostCode.BAD_STATE.wireValue, endpoint.prepareExecution(duplicate.first))
                } finally {
                    duplicate.second.close()
                }
                assertTrue(boundService === boundExecutionService(session))
            } finally {
                fixture.second.close()
            }
        }
    }

    @Test
    fun requestCloseWinningDuringLateBindPreventsServicePublication() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bindEntered = CountDownLatch(1)
        val releaseBind = CountDownLatch(1)
        val session = bindingGateSession(context, beforeBind = {
            bindEntered.countDown()
            check(releaseBind.await(5, TimeUnit.SECONDS))
        })
        val endpoint = RunHostBinderEndpoint(session)
        val fixture = validExecutionPreparation(context)
        val executor = Executors.newSingleThreadExecutor()
        try {
            assertEquals(RunHostCode.OK.wireValue, endpoint.prepareExecution(fixture.first))
            val opening = executor.submit<RunHostCode> { session.openLogging(identity, NoopAndroidKrpcPeer()) }
            assertTrue(bindEntered.await(5, TimeUnit.SECONDS))
            assertEquals(RunHostCode.OK, session.requestClose(identity))
            releaseBind.countDown()
            assertEquals(RunHostCode.IO_FAILURE, opening.get(20, TimeUnit.SECONDS))
            assertNull(boundExecutionService(session))
            assertTrue(session.frameworkDestroyAuthorized())
        } finally {
            releaseBind.countDown()
            executor.shutdownNow()
            fixture.second.close()
        }
    }

    @Test
    fun forcedExitWinningThenBindingConstructorFailureSettlesExactWorkspaceBeforeCallback() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bindEntered = CountDownLatch(1)
        val releaseBind = CountDownLatch(1)
        val workspaceCloses = AtomicInteger()
        val exitCompleted = CountDownLatch(1)
        val session = bindingGateSession(
            context,
            beforeBind = {
                bindEntered.countDown()
                check(releaseBind.await(5, TimeUnit.SECONDS))
                error("controlled binding construction failure")
            },
            closer = { workspaceCloses.incrementAndGet(); it.close() },
        )
        val fixture = validExecutionPreparation(context)
        val executor = Executors.newSingleThreadExecutor()
        try {
            assertEquals(RunHostCode.OK.wireValue, RunHostBinderEndpoint(session).prepareExecution(fixture.first))
            val opening = executor.submit<RunHostCode> { session.openLogging(identity, NoopAndroidKrpcPeer()) }
            assertTrue(bindEntered.await(5, TimeUnit.SECONDS))
            session.closeOwnedResources { exitCompleted.countDown() }
            assertEquals(1L, exitCompleted.count)
            releaseBind.countDown()
            assertEquals(RunHostCode.IO_FAILURE, opening.get(5, TimeUnit.SECONDS))
            assertTrue(exitCompleted.await(15, TimeUnit.SECONDS))
            assertEquals(1, workspaceCloses.get())
            assertTrue(session.frameworkDestroyAuthorized())
        } finally {
            releaseBind.countDown()
            executor.shutdownNow()
            fixture.second.close()
        }
    }

    @Test
    fun forcedExitBindingConstructorFailureRetainsWorkspaceAfterBoundedCleanupFailures() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bindEntered = CountDownLatch(1)
        val releaseBind = CountDownLatch(1)
        val twoCloseAttempts = CountDownLatch(2)
        val workspaceCloses = AtomicInteger()
        val callbackCount = AtomicInteger()
        val session = bindingGateSession(
            context,
            beforeBind = {
                bindEntered.countDown()
                check(releaseBind.await(5, TimeUnit.SECONDS))
                error("controlled binding construction failure")
            },
            closer = {
                workspaceCloses.incrementAndGet()
                twoCloseAttempts.countDown()
                error("controlled workspace close failure")
            },
        )
        val fixture = validExecutionPreparation(context)
        val executor = Executors.newSingleThreadExecutor()
        try {
            assertEquals(RunHostCode.OK.wireValue, RunHostBinderEndpoint(session).prepareExecution(fixture.first))
            val opening = executor.submit<RunHostCode> { session.openLogging(identity, NoopAndroidKrpcPeer()) }
            assertTrue(bindEntered.await(5, TimeUnit.SECONDS))
            session.closeOwnedResources { callbackCount.incrementAndGet() }
            releaseBind.countDown()
            assertEquals(RunHostCode.IO_FAILURE, opening.get(5, TimeUnit.SECONDS))
            assertTrue(twoCloseAttempts.await(5, TimeUnit.SECONDS))
            assertEquals(2, workspaceCloses.get())
            assertEquals(0, callbackCount.get())
            assertFalse(session.frameworkDestroyAuthorized())
        } finally {
            releaseBind.countDown()
            executor.shutdownNow()
            fixture.second.close()
        }
    }

    @Test
    fun mismatchedPreparedAndLoggingIdentitiesRejectBeforePhysicalIo() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val physicalIo = AtomicInteger()
        val session = testSession(context) { physicalIo.incrementAndGet() }
        val endpoint = RunHostBinderEndpoint(session)
        val other = RunHostIdentity("3".repeat(32), identity.generation)
        val fixture = validExecutionPreparation(context)
        try {
            assertEquals(RunHostCode.OK, session.openLogging(identity, NoopAndroidKrpcPeer()))
            fixture.first.runId = other.runId
            assertEquals(RunHostCode.RUN_MISMATCH.wireValue, endpoint.prepareExecution(fixture.first))
            assertEquals(0, physicalIo.get())
            assertNull(boundExecutionService(session))
        } finally {
            fixture.second.close()
        }

        val reverseSession = testSession(context) {}
        val reverseFixture = validExecutionPreparation(context)
        try {
            assertEquals(
                RunHostCode.OK.wireValue,
                RunHostBinderEndpoint(reverseSession).prepareExecution(reverseFixture.first),
            )
            assertEquals(RunHostCode.RUN_MISMATCH, reverseSession.openLogging(other, NoopAndroidKrpcPeer()))
            assertNull(boundExecutionService(reverseSession))
        } finally {
            reverseFixture.second.close()
        }
    }

    @Test
    fun executionReservationRejectsDifferentLoggingIdentityBeforeOwnerConstruction() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val executionReserved = CountDownLatch(1)
        val releaseExecution = CountDownLatch(1)
        val loggingConstructions = AtomicInteger()
        val session = identityReservationGateSession(
            context,
            beforeExecutionIo = {
                executionReserved.countDown()
                check(releaseExecution.await(5, TimeUnit.SECONDS))
            },
            beforeLoggingOwnerConstruct = { loggingConstructions.incrementAndGet() },
        )
        val fixture = validExecutionPreparation(context)
        val executor = Executors.newSingleThreadExecutor()
        val other = RunHostIdentity("3".repeat(32), identity.generation)
        try {
            val preparing = executor.submit<Int> {
                RunHostBinderEndpoint(session).prepareExecution(fixture.first)
            }
            assertTrue(executionReserved.await(5, TimeUnit.SECONDS))
            assertEquals(RunHostCode.RUN_MISMATCH, session.openLogging(other, NoopAndroidKrpcPeer()))
            assertEquals(0, loggingConstructions.get())
            releaseExecution.countDown()
            assertEquals(RunHostCode.OK.wireValue, preparing.get(20, TimeUnit.SECONDS))
            assertEquals(RunHostCode.OK, session.requestClose(identity))
        } finally {
            releaseExecution.countDown()
            executor.shutdownNow()
            fixture.second.close()
        }
    }

    @Test
    fun loggingReservationRejectsDifferentExecutionIdentityBeforePhysicalIo() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val loggingReserved = CountDownLatch(1)
        val releaseLogging = CountDownLatch(1)
        val physicalIo = AtomicInteger()
        val session = identityReservationGateSession(
            context,
            beforeExecutionIo = { physicalIo.incrementAndGet() },
            beforeLoggingOwnerConstruct = {
                loggingReserved.countDown()
                check(releaseLogging.await(5, TimeUnit.SECONDS))
            },
        )
        val fixture = validExecutionPreparation(context)
        fixture.first.runId = "3".repeat(32)
        val executor = Executors.newSingleThreadExecutor()
        try {
            val opening = executor.submit<RunHostCode> {
                session.openLogging(identity, NoopAndroidKrpcPeer())
            }
            assertTrue(loggingReserved.await(5, TimeUnit.SECONDS))
            assertEquals(
                RunHostCode.RUN_MISMATCH.wireValue,
                RunHostBinderEndpoint(session).prepareExecution(fixture.first),
            )
            assertEquals(0, physicalIo.get())
            releaseLogging.countDown()
            assertEquals(RunHostCode.OK, opening.get(20, TimeUnit.SECONDS))
        } finally {
            releaseLogging.countDown()
            executor.shutdownNow()
            fixture.second.close()
        }
    }

    @Test
    fun concurrentPrepareAndEndpointBindShareOneConstructionAndOutcome() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val ownerPublished = CountDownLatch(1)
        val releaseOwnerPublisher = CountDownLatch(1)
        val constructionEntered = CountDownLatch(1)
        val releaseConstruction = CountDownLatch(1)
        val constructions = AtomicInteger()
        val session = concurrentBindingGateSession(
            context,
            afterOwnerPublish = {
                ownerPublished.countDown()
                check(releaseOwnerPublisher.await(5, TimeUnit.SECONDS))
            },
            beforeBind = {
                constructions.incrementAndGet()
                constructionEntered.countDown()
                check(releaseConstruction.await(5, TimeUnit.SECONDS))
            },
        )
        val fixture = validExecutionPreparation(context)
        val endpoint = RunHostBinderEndpoint(session)
        val executor = Executors.newFixedThreadPool(2)
        try {
            val preparation = executor.submit<Int> { endpoint.prepareExecution(fixture.first) }
            assertTrue(ownerPublished.await(5, TimeUnit.SECONDS))
            val opening = executor.submit<RunHostCode> { session.openLogging(identity, NoopAndroidKrpcPeer()) }
            assertTrue(constructionEntered.await(5, TimeUnit.SECONDS))
            releaseOwnerPublisher.countDown()
            assertEquals(1, constructions.get())
            releaseConstruction.countDown()
            assertEquals(RunHostCode.OK.wireValue, preparation.get(5, TimeUnit.SECONDS))
            assertEquals(RunHostCode.OK, opening.get(5, TimeUnit.SECONDS))
            assertEquals(1, constructions.get())
            assertTrue(boundExecutionService(session) != null)
        } finally {
            releaseOwnerPublisher.countDown()
            releaseConstruction.countDown()
            executor.shutdownNow()
            fixture.second.close()
        }
    }

    @Test
    fun nonemptyI18nFailsClosedBeforeExecutionServiceBinding() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val session = testSession(context) {}
        val fixture = i18nExecutionPreparation(context)
        try {
            assertEquals(
                RunHostCode.OK.wireValue,
                RunHostBinderEndpoint(session).prepareExecution(fixture.first),
            )
            assertEquals(RunHostCode.IO_FAILURE, session.openLogging(identity, NoopAndroidKrpcPeer()))
            assertNull(boundExecutionService(session))
            assertEquals(RunHostCode.OK, session.requestClose(identity))
        } finally {
            fixture.second.forEach { descriptor -> runCatching { descriptor.close() } }
        }
    }

    @Test
    fun exitWinningAfterBinderAdmissionPreventsPublicationAndClosesBothDescriptorOwners() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val duplicate = arrayListOf<ParcelFileDescriptor>()
        val session = testSession(context) {
            entered.countDown()
            check(release.await(5, TimeUnit.SECONDS))
        }
        val fixture = executionPreparation()
        val endpoint = RunHostBinderEndpoint(
            session,
            afterExecutionDuplicate = { inputs -> duplicate += inputs.values.single().descriptor },
        )
        val executor = Executors.newSingleThreadExecutor()
        val exitCompleted = CountDownLatch(1)
        val completionCount = AtomicInteger(0)
        try {
            val result = executor.submit<Int> { endpoint.prepareExecution(fixture.first) }
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            session.closeOwnedResources {
                completionCount.incrementAndGet()
                exitCompleted.countDown()
            }
            assertEquals(1L, exitCompleted.count)
            release.countDown()
            assertEquals(RunHostCode.BAD_STATE.wireValue, result.get(5, TimeUnit.SECONDS))
            assertTrue(exitCompleted.await(5, TimeUnit.SECONDS))
            assertEquals(1, completionCount.get())
            assertFalse(fixture.second.fileDescriptor.valid())
            assertFalse(duplicate.single().fileDescriptor.valid())
            assertFalse(context.noBackupFilesDir.toPath().resolve("plugin-run-v2/sessions/${identity.runId}").toFile().exists())
        } finally {
            release.countDown()
            executor.shutdownNow()
        }
    }

    @Test
    fun exitWaitsForBothDetachedWorkspaceCloseAndBinderBorrowRelease() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val closeEntered = CountDownLatch(1)
        val releaseClose = CountDownLatch(1)
        val borrowCloseEntered = CountDownLatch(1)
        val releaseBorrowClose = CountDownLatch(1)
        val session = testSessionWithCloser(context) { workspace ->
            closeEntered.countDown()
            check(releaseClose.await(5, TimeUnit.SECONDS))
            workspace.close()
        }
        val fixture = validExecutionPreparation(context)
        val endpoint = RunHostBinderEndpoint(session, beforeExecutionBorrowClose = {
            borrowCloseEntered.countDown()
            check(releaseBorrowClose.await(5, TimeUnit.SECONDS))
        })
        val executor = Executors.newSingleThreadExecutor()
        val exitCompleted = CountDownLatch(1)
        try {
            val result = executor.submit<Int> { endpoint.prepareExecution(fixture.first) }
            assertTrue(borrowCloseEntered.await(5, TimeUnit.SECONDS))
            session.closeOwnedResources { exitCompleted.countDown() }
            assertTrue(closeEntered.await(5, TimeUnit.SECONDS))
            assertEquals(1L, exitCompleted.count)
            releaseBorrowClose.countDown()
            assertEquals(RunHostCode.OK.wireValue, result.get(5, TimeUnit.SECONDS))
            assertEquals(1L, exitCompleted.count)
            releaseClose.countDown()
            assertTrue(exitCompleted.await(5, TimeUnit.SECONDS))
        } finally {
            releaseBorrowClose.countDown()
            releaseClose.countDown()
            executor.shutdownNow()
            fixture.second.close()
        }
    }

    @Test
    fun closeInFlightDoesNotAuthorizeDestroyOrCompleteExit() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val closeEntered = CountDownLatch(1)
        val releaseClose = CountDownLatch(1)
        val session = testSessionWithCloser(context) { workspace ->
            closeEntered.countDown()
            check(releaseClose.await(5, TimeUnit.SECONDS))
            workspace.close()
        }
        val fixture = validExecutionPreparation(context)
        assertEquals(RunHostCode.OK.wireValue, RunHostBinderEndpoint(session).prepareExecution(fixture.first))
        val executor = Executors.newSingleThreadExecutor()
        val exitCompleted = CountDownLatch(1)
        try {
            val close = executor.submit<RunHostCode> { session.requestClose(identity) }
            assertTrue(closeEntered.await(5, TimeUnit.SECONDS))
            assertFalse(session.frameworkDestroyAuthorized())
            session.closeOwnedResources { exitCompleted.countDown() }
            assertEquals(1L, exitCompleted.count)
            releaseClose.countDown()
            assertEquals(RunHostCode.OK, close.get(5, TimeUnit.SECONDS))
            assertTrue(exitCompleted.await(5, TimeUnit.SECONDS))
            assertTrue(session.frameworkDestroyAuthorized())
        } finally {
            releaseClose.countDown()
            executor.shutdownNow()
            fixture.second.close()
        }
    }

    @Test
    fun failedWorkspaceCloseRemainsControlledUntilSameIdentityRetrySucceeds() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val attempts = AtomicInteger(0)
        val secondEntered = CountDownLatch(1)
        val releaseSecond = CountDownLatch(1)
        val exitCompleted = CountDownLatch(1)
        val session = testSessionWithCloser(context) { workspace ->
            if (attempts.incrementAndGet() == 1) error("close failure")
            secondEntered.countDown()
            check(releaseSecond.await(5, TimeUnit.SECONDS))
            workspace.close()
        }
        val fixture = validExecutionPreparation(context)
        assertEquals(RunHostCode.OK.wireValue, RunHostBinderEndpoint(session).prepareExecution(fixture.first))
        try {
            assertEquals(RunHostCode.IO_FAILURE, session.requestClose(identity))
            assertFalse(session.frameworkDestroyAuthorized())
            assertEquals(RunHostCode.RUN_MISMATCH, session.requestClose(identity.copy(runId = "8".repeat(32))))
            session.closeOwnedResources { exitCompleted.countDown() }
            assertTrue(secondEntered.await(5, TimeUnit.SECONDS))
            assertEquals(1L, exitCompleted.count)
            releaseSecond.countDown()
            assertTrue(exitCompleted.await(5, TimeUnit.SECONDS))
            assertEquals(2, attempts.get())
            assertTrue(session.frameworkDestroyAuthorized())
            assertEquals(RunHostCode.ALREADY_APPLIED, session.requestClose(identity))
        } finally {
            releaseSecond.countDown()
            fixture.second.close()
        }
    }

    @Test
    fun nonForcedFailedWorkspaceCloseCanStillBeRetriedBySameIdentity() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val attempts = AtomicInteger(0)
        val session = testSessionWithCloser(context) { workspace ->
            if (attempts.incrementAndGet() == 1) error("close failure")
            workspace.close()
        }
        val fixture = validExecutionPreparation(context)
        assertEquals(RunHostCode.OK.wireValue, RunHostBinderEndpoint(session).prepareExecution(fixture.first))
        try {
            assertEquals(RunHostCode.IO_FAILURE, session.requestClose(identity))
            assertFalse(session.frameworkDestroyAuthorized())
            assertEquals(RunHostCode.RUN_MISMATCH, session.requestClose(identity.copy(runId = "8".repeat(32))))
            assertEquals(RunHostCode.OK, session.requestClose(identity))
            assertEquals(2, attempts.get())
            assertTrue(session.frameworkDestroyAuthorized())
            assertEquals(RunHostCode.ALREADY_APPLIED, session.requestClose(identity))
        } finally {
            fixture.second.close()
        }
    }

    @Test
    fun forcedExitRetriesOnceWithoutReleasingOwnerOrCompletingEarly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val firstFailed = CountDownLatch(1)
        val secondEntered = CountDownLatch(1)
        val releaseSecond = CountDownLatch(1)
        val exitCompleted = CountDownLatch(1)
        val callbackCount = AtomicInteger(0)
        val attempts = AtomicInteger(0)
        val session = testSessionWithCloser(context) { workspace ->
            if (attempts.incrementAndGet() == 1) {
                firstFailed.countDown()
                error("close failure")
            }
            secondEntered.countDown()
            check(releaseSecond.await(5, TimeUnit.SECONDS))
            workspace.close()
        }
        val fixture = validExecutionPreparation(context)
        assertEquals(RunHostCode.OK.wireValue, RunHostBinderEndpoint(session).prepareExecution(fixture.first))
        try {
            session.closeOwnedResources {
                callbackCount.incrementAndGet()
                exitCompleted.countDown()
            }
            assertTrue(firstFailed.await(5, TimeUnit.SECONDS))
            assertTrue(secondEntered.await(5, TimeUnit.SECONDS))
            assertEquals(1L, exitCompleted.count)
            assertEquals(0, callbackCount.get())
            assertFalse(session.frameworkDestroyAuthorized())
            releaseSecond.countDown()
            assertTrue(exitCompleted.await(5, TimeUnit.SECONDS))
            assertEquals(1, callbackCount.get())
            assertEquals(2, attempts.get())
            assertTrue(session.frameworkDestroyAuthorized())
        } finally {
            releaseSecond.countDown()
            fixture.second.close()
        }
    }

    @Test
    fun preparingCloseKeepsIdentityTombstoneUntilBorrowQuiesces() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val session = testSession(context) {
            entered.countDown()
            check(release.await(5, TimeUnit.SECONDS))
        }
        val fixture = executionPreparation()
        val executor = Executors.newSingleThreadExecutor()
        try {
            val result = executor.submit<Int> { RunHostBinderEndpoint(session).prepareExecution(fixture.first) }
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            assertEquals(RunHostCode.RUN_MISMATCH, session.requestClose(identity.copy(runId = "8".repeat(32))))
            assertFalse(session.frameworkDestroyAuthorized())
            assertEquals(RunHostCode.OK, session.requestClose(identity))
            assertFalse(session.frameworkDestroyAuthorized())
            release.countDown()
            assertEquals(RunHostCode.BAD_STATE.wireValue, result.get(5, TimeUnit.SECONDS))
            assertEquals(RunHostCode.ALREADY_APPLIED, session.requestClose(identity))
            assertTrue(session.frameworkDestroyAuthorized())
        } finally {
            release.countDown()
            executor.shutdownNow()
            fixture.second.close()
        }
    }

    @Test
    fun stopWinningAfterMaterializationRetainsFailedUnpublishedWorkspaceForRetry() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val exitCompleted = CountDownLatch(1)
        val attempts = AtomicInteger(0)
        val secondEntered = CountDownLatch(1)
        val releaseSecond = CountDownLatch(1)
        val session = testSessionWithCloser(context, beforeExecutionPublish = {
            entered.countDown()
            check(release.await(5, TimeUnit.SECONDS))
        }) { workspace ->
            if (attempts.incrementAndGet() == 1) error("close failure")
            secondEntered.countDown()
            check(releaseSecond.await(5, TimeUnit.SECONDS))
            workspace.close()
        }
        val fixture = validExecutionPreparation(context)
        val executor = Executors.newSingleThreadExecutor()
        try {
            val result = executor.submit<Int> { RunHostBinderEndpoint(session).prepareExecution(fixture.first) }
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            session.closeOwnedResources { exitCompleted.countDown() }
            release.countDown()
            assertEquals(RunHostCode.BAD_STATE.wireValue, result.get(5, TimeUnit.SECONDS))
            assertTrue(secondEntered.await(5, TimeUnit.SECONDS))
            assertEquals(1L, exitCompleted.count)
            assertFalse(session.frameworkDestroyAuthorized())
            releaseSecond.countDown()
            assertTrue(exitCompleted.await(5, TimeUnit.SECONDS))
            assertTrue(session.frameworkDestroyAuthorized())
        } finally {
            release.countDown()
            releaseSecond.countDown()
            executor.shutdownNow()
            fixture.second.close()
        }
    }

    @Test
    fun forcedExitJoiningRequestCloseInFlightRetriesAfterItsFailure() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val firstEntered = CountDownLatch(1)
        val releaseFirst = CountDownLatch(1)
        val secondEntered = CountDownLatch(1)
        val releaseSecond = CountDownLatch(1)
        val exitCompleted = CountDownLatch(1)
        val attempts = AtomicInteger(0)
        val session = testSessionWithCloser(context) { workspace ->
            when (attempts.incrementAndGet()) {
                1 -> {
                    firstEntered.countDown()
                    check(releaseFirst.await(5, TimeUnit.SECONDS))
                    error("request close failure")
                }
                else -> {
                    secondEntered.countDown()
                    check(releaseSecond.await(5, TimeUnit.SECONDS))
                    workspace.close()
                }
            }
        }
        val fixture = validExecutionPreparation(context)
        assertEquals(RunHostCode.OK.wireValue, RunHostBinderEndpoint(session).prepareExecution(fixture.first))
        val executor = Executors.newSingleThreadExecutor()
        try {
            val requestClose = executor.submit<RunHostCode> { session.requestClose(identity) }
            assertTrue(firstEntered.await(5, TimeUnit.SECONDS))
            session.closeOwnedResources { exitCompleted.countDown() }
            releaseFirst.countDown()
            assertEquals(RunHostCode.IO_FAILURE, requestClose.get(5, TimeUnit.SECONDS))
            assertTrue(secondEntered.await(5, TimeUnit.SECONDS))
            assertEquals(1L, exitCompleted.count)
            assertFalse(session.frameworkDestroyAuthorized())
            releaseSecond.countDown()
            assertTrue(exitCompleted.await(5, TimeUnit.SECONDS))
            assertEquals(2, attempts.get())
            assertTrue(session.frameworkDestroyAuthorized())
        } finally {
            releaseFirst.countDown()
            releaseSecond.countDown()
            executor.shutdownNow()
            fixture.second.close()
        }
    }

    @Test
    fun forcedExitStopsFailedAfterTwoCloseFailures() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val attempts = AtomicInteger(0)
        val bothFailed = CountDownLatch(2)
        val callbackCount = AtomicInteger(0)
        val session = testSessionWithCloser(context) {
            attempts.incrementAndGet()
            bothFailed.countDown()
            error("persistent close failure")
        }
        val fixture = validExecutionPreparation(context)
        assertEquals(RunHostCode.OK.wireValue, RunHostBinderEndpoint(session).prepareExecution(fixture.first))

        session.closeOwnedResources { callbackCount.incrementAndGet() }
        assertTrue(bothFailed.await(5, TimeUnit.SECONDS))
        assertEquals(2, attempts.get())
        assertEquals(0, callbackCount.get())
        assertFalse(session.frameworkDestroyAuthorized())
        assertEquals(RunHostCode.RUN_MISMATCH, session.requestClose(identity.copy(runId = "8".repeat(32))))
        fixture.second.close()
    }

    @Test
    fun requestCloseThatPassedWrapperCannotStealForcedFailedOwnerOrBudget() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val requestPassedWrapper = CountDownLatch(1)
        val releaseRequest = CountDownLatch(1)
        val forcedReadyBeforeSchedule = CountDownLatch(1)
        val releaseForcedSchedule = CountDownLatch(1)
        val delayedRetryReady = CountDownLatch(1)
        val releaseDelayedRetry = CountDownLatch(1)
        val bothFailed = CountDownLatch(2)
        val attempts = AtomicInteger(0)
        val callbackCount = AtomicInteger(0)
        val session = testSessionWithCloser(
            context,
            beforeForcedCleanupSchedule = {
                forcedReadyBeforeSchedule.countDown()
                check(releaseForcedSchedule.await(5, TimeUnit.SECONDS))
            },
            beforeDelayedForcedClose = {
                delayedRetryReady.countDown()
                check(releaseDelayedRetry.await(5, TimeUnit.SECONDS))
            },
        ) {
            attempts.incrementAndGet()
            bothFailed.countDown()
            error("forced close failure")
        }
        val fixture = validExecutionPreparation(context)
        assertEquals(RunHostCode.OK.wireValue, RunHostBinderEndpoint(session).prepareExecution(fixture.first))
        val executor = Executors.newFixedThreadPool(2)
        try {
            val oldRequestClose = executor.submit<RunHostCode> {
                requestPassedWrapper.countDown()
                check(releaseRequest.await(5, TimeUnit.SECONDS))
                session.requestClose(identity)
            }
            assertTrue(requestPassedWrapper.await(5, TimeUnit.SECONDS))
            val forcedExit = executor.submit<Unit> {
                session.closeOwnedResources { callbackCount.incrementAndGet() }
            }
            assertTrue(forcedReadyBeforeSchedule.await(5, TimeUnit.SECONDS))
            releaseRequest.countDown()
            assertEquals(RunHostCode.IO_FAILURE, oldRequestClose.get(5, TimeUnit.SECONDS))
            assertEquals(0, attempts.get())
            releaseForcedSchedule.countDown()
            forcedExit.get(5, TimeUnit.SECONDS)
            assertTrue(delayedRetryReady.await(5, TimeUnit.SECONDS))
            assertEquals(1, attempts.get())
            assertEquals(0, callbackCount.get())
            assertFalse(session.frameworkDestroyAuthorized())
            releaseDelayedRetry.countDown()
            assertTrue(bothFailed.await(5, TimeUnit.SECONDS))
            assertEquals(2, attempts.get())
            assertEquals(0, callbackCount.get())
            assertFalse(session.frameworkDestroyAuthorized())
        } finally {
            releaseRequest.countDown()
            releaseForcedSchedule.countDown()
            releaseDelayedRetry.countDown()
            executor.shutdownNow()
            fixture.second.close()
        }
    }

    @Test
    fun endpointOwnsDuplicateWhenSessionUsesDefaultBadStateOrThrows() {
        listOf<RunHostSession>(DefaultExecutionSession(), ThrowingExecutionSession()).forEachIndexed { index, session ->
            val captured = arrayListOf<ParcelFileDescriptor>()
            val fixture = executionPreparation()
            val endpoint = RunHostBinderEndpoint(
                session,
                afterExecutionDuplicate = { inputs -> captured += inputs.values.single().descriptor },
            )
            val expected = if (index == 0) RunHostCode.BAD_STATE else RunHostCode.INTERNAL_CONTRACT_FAILURE
            assertEquals(expected.wireValue, endpoint.prepareExecution(fixture.first))
            assertFalse(fixture.second.fileDescriptor.valid())
            assertFalse(captured.single().fileDescriptor.valid())
        }
    }

    @Test
    fun invalidPhysicalClosureReturnsInvalidRequestWithoutPublishingSessionWorkspace() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sessionRoot = context.noBackupFilesDir.toPath().resolve("plugin-run-v2/sessions/${identity.runId}")
        sessionRoot.toFile().deleteRecursively()
        val request = RunExecutionPreparation().also { wire ->
            wire.runId = identity.runId
            wire.generation = identity.generation
            wire.descriptor = minimalPhysicalDescriptor().encodeToByteArray()
            wire.inputs = emptyList()
        }

        assertEquals(
            RunHostCode.INVALID_REQUEST.wireValue,
            RunHostBinderEndpoint(RunHostSession.forApp(contextProvider = { context })).prepareExecution(request),
        )
        assertFalse(Files.exists(sessionRoot))
    }

    @Test
    fun snapshotReplyPreservesPortFailureCode() {
        val session = FakeRunHostSession().apply { snapshotReply = RunHostSessionSnapshotReply(RunHostCode.NOT_READY, null) }
        val reply = RunHostBinderEndpoint(session).getSnapshot(identity.runId, identity.generation)
        assertEquals(RunHostCode.NOT_READY.wireValue, reply.code)
        assertNull(reply.snapshot)
    }

    private fun callback(): IRunHostCallback =
        object : IRunHostCallback.Stub() {
            override fun onTerminal(snapshot: RunHostSnapshot) = Unit
        }

    private fun wireRequest(): WireRequestFixture {
        val pluginPath = Files.writeString(Files.createTempFile("endpoint-plugin", ".zip"), "plugin")
        val artifactPath = Files.writeString(Files.createTempFile("endpoint-artifact", ".bin"), "{}")
        val plugin = ParcelFileDescriptor.open(pluginPath.toFile(), ParcelFileDescriptor.MODE_READ_ONLY)
        val artifact = ParcelFileDescriptor.open(artifactPath.toFile(), ParcelFileDescriptor.MODE_READ_ONLY)
        val request = RunHostRequest().also { wire ->
            wire.runId = identity.runId
            wire.generation = identity.generation
            wire.backendKey = "diagnose"
            wire.pluginArchiveFd = plugin
            wire.pluginContentSha256 = "a".repeat(64)
            wire.profileArtifactId = "profile"
            wire.artifacts = listOf(RunInputArtifactParcel().also { item ->
                item.logicalId = "profile"
                item.kind = com.ghostlock.app.core.runhost.RunHostArtifactKind.PROFILE.wireValue
                item.byteCount = 2L
                item.sha256 = "0".repeat(64)
                item.fd = artifact
            })
            wire.payloadItems = emptyList()
            wire.finishItems = emptyList()
        }
        return WireRequestFixture(request, plugin, artifact)
    }

    private fun executionPreparation(): Pair<RunExecutionPreparation, ParcelFileDescriptor> {
        val path = Files.writeString(Files.createTempFile("execution-input", ".bin"), "physical")
        val source = ParcelFileDescriptor.open(path.toFile(), ParcelFileDescriptor.MODE_READ_ONLY)
        return RunExecutionPreparation().also { wire ->
            wire.runId = identity.runId
            wire.generation = identity.generation
            wire.descriptor = "{}".encodeToByteArray()
            wire.inputs = listOf(RunExecutionInputParcel().also { input ->
                input.fileId = "manifest"
                input.byteCount = Files.size(path)
                input.sha256 = "0".repeat(64)
                input.fd = source
            })
        } to source
    }

    private fun validExecutionPreparation(context: Context): Pair<RunExecutionPreparation, ParcelFileDescriptor> {
        Files.createDirectories(context.noBackupFilesDir.toPath())
        val manifest = """
            {"format":{"major":2,"minor":0},"plugin":{"id":"dev.ghostlock.preparefixture","versionCode":1,"versionName":"1"},
             "target":{"platform":"ANDROID","architecture":"ARM64","minimumPlatformVersion":31},"hostApi":{"major":2,"minMinor":0},"files":[],
             "main":{"id":"main","loading":"REQUIRED","dependencies":[],"codeRoots":[],"extensionPoints":[],"extensions":[],"services":[],"stateComponents":[],"nativeLibraries":[],"resources":[],"i18n":[]},"content":[]}
        """.trimIndent()
        val admitted = PluginMetadataCodecV2.admitManifestClosure(manifest, setOf("main")) { _, _ -> null }
        val root = PluginMetadataCodecV2.exactPackageObject(admitted.manifest).semanticContentRoot
        val bytes = manifest.encodeToByteArray()
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        val manifestFileId = "dev.ghostlock.preparefixture:1:$root:manifest.json"
        val descriptor = """
            {"format":2,"hostApiMajor":2,"hostApiMinor":0,"kind":"CONSUMER_ROOT","executionDomain":"HOST","locale":"en",
             "modules":[{"pluginId":"dev.ghostlock.preparefixture","moduleId":"main","semanticContentRoot":"$root"}],
             "files":[{"id":"$manifestFileId","pluginId":"dev.ghostlock.preparefixture","relativePath":"manifest.json","role":"MANIFEST","size":${bytes.size},"sha256":"$digest"}],
             "configurations":[],"artifacts":[]}
        """.trimIndent().encodeToByteArray()
        val path = Files.write(Files.createTempFile(context.cacheDir.toPath(), "physical", ".json"), bytes)
        context.noBackupFilesDir.toPath().resolve("plugin-run-v2/sessions/${identity.runId}").toFile().deleteRecursively()
        val source = ParcelFileDescriptor.open(path.toFile(), ParcelFileDescriptor.MODE_READ_ONLY)
        return RunExecutionPreparation().also { wire ->
            wire.runId = identity.runId
            wire.generation = identity.generation
            wire.descriptor = descriptor
            wire.inputs = listOf(RunExecutionInputParcel().also { input ->
                input.fileId = manifestFileId
                input.byteCount = bytes.size.toLong()
                input.sha256 = digest
                input.fd = source
            })
        } to source
    }

    private fun i18nExecutionPreparation(context: Context): Pair<RunExecutionPreparation, List<ParcelFileDescriptor>> {
        Files.createDirectories(context.noBackupFilesDir.toPath())
        val i18nBytes = "{}".encodeToByteArray()
        val i18nDigest = MessageDigest.getInstance("SHA-256").digest(i18nBytes)
            .joinToString("") { "%02x".format(it) }
        val manifest = """
            {"format":{"major":2,"minor":0},"plugin":{"id":"dev.ghostlock.preparefixture","versionCode":1,"versionName":"1"},
             "target":{"platform":"ANDROID","architecture":"ARM64","minimumPlatformVersion":31},"hostApi":{"major":2,"minMinor":0},
             "files":[{"path":"i18n/en.json","sha256":"$i18nDigest"}],
             "main":{"id":"main","loading":"REQUIRED","dependencies":[],"codeRoots":[],"extensionPoints":[],"extensions":[],"services":[],"stateComponents":[],"nativeLibraries":[],"resources":[],"i18n":[{"namespace":"dev.ghostlock.preparefixture","path":"i18n/en.json"}]},"content":[]}
        """.trimIndent()
        val admitted = PluginMetadataCodecV2.admitManifestClosure(manifest, setOf("main")) { _, _ -> null }
        val root = PluginMetadataCodecV2.exactPackageObject(admitted.manifest).semanticContentRoot
        val manifestBytes = manifest.encodeToByteArray()
        val manifestDigest = MessageDigest.getInstance("SHA-256").digest(manifestBytes)
            .joinToString("") { "%02x".format(it) }
        val manifestId = "dev.ghostlock.preparefixture:1:$root:manifest.json"
        val i18nId = "dev.ghostlock.preparefixture:1:$root:i18n/en.json"
        val descriptor = """
            {"format":2,"hostApiMajor":2,"hostApiMinor":0,"kind":"CONSUMER_ROOT","executionDomain":"HOST","locale":"en-CA",
             "modules":[{"pluginId":"dev.ghostlock.preparefixture","moduleId":"main","semanticContentRoot":"$root"}],
             "files":[
               {"id":"$manifestId","pluginId":"dev.ghostlock.preparefixture","relativePath":"manifest.json","role":"MANIFEST","size":${manifestBytes.size},"sha256":"$manifestDigest"},
               {"id":"$i18nId","pluginId":"dev.ghostlock.preparefixture","relativePath":"i18n/en.json","role":"I18N","size":${i18nBytes.size},"sha256":"$i18nDigest"}],
             "configurations":[],"artifacts":[]}
        """.trimIndent().encodeToByteArray()
        val values = listOf(manifestId to manifestBytes, i18nId to i18nBytes)
        val sources = values.mapIndexed { index, (_, bytes) ->
            val path = Files.write(Files.createTempFile(context.cacheDir.toPath(), "physical-i18n-$index", ".bin"), bytes)
            ParcelFileDescriptor.open(path.toFile(), ParcelFileDescriptor.MODE_READ_ONLY)
        }
        return RunExecutionPreparation().also { wire ->
            wire.runId = identity.runId
            wire.generation = identity.generation
            wire.descriptor = descriptor
            wire.inputs = values.mapIndexed { index, (fileId, bytes) ->
                RunExecutionInputParcel().also { input ->
                    input.fileId = fileId
                    input.byteCount = bytes.size.toLong()
                    input.sha256 = if (index == 0) manifestDigest else i18nDigest
                    input.fd = sources[index]
                }
            }
        } to sources
    }

    private fun minimalPhysicalDescriptor(): String = """
        {"format":2,"hostApiMajor":2,"hostApiMinor":0,"kind":"CONSUMER_ROOT","executionDomain":"HOST","locale":"en",
         "modules":[],"files":[],"configurations":[],"artifacts":[]}
    """.trimIndent()

    private fun assertDecodedDescriptorsClosed(fixture: WireRequestFixture) {
        assertFalse(fixture.plugin.fileDescriptor.valid())
        assertFalse(fixture.artifact.fileDescriptor.valid())
        assertNull(fixture.request.pluginArchiveFd)
        assertNull(fixture.request.artifacts.single().fd)
    }

    private fun boundExecutionService(session: RunHostSession): Any? {
        val ownerField = session.javaClass.getDeclaredField("executionOwner").apply { isAccessible = true }
        val owner = ownerField.get(session) ?: return null
        return owner.javaClass.getDeclaredField("service").apply { isAccessible = true }.get(owner)
    }

    private class NoopAndroidKrpcPeer : AndroidKrpcPeer {
        override fun send(message: AndroidKrpcPeerMessage) = Unit
        override fun receiveWith(receiver: (AndroidKrpcPeerMessage) -> Unit) = Unit
        override fun onDeath(handler: (Throwable?) -> Unit) = Unit
        override fun onFailure(handler: (Throwable) -> Unit) = Unit
        override fun onClose(handler: () -> Unit) = Unit
        override fun close(cause: Throwable?, failureCode: Int) = Unit
        override fun closeRemote() = Unit
        override fun parcelSize(message: AndroidKrpcPeerMessage): Int = 1
    }

    private data class WireRequestFixture(
        val request: RunHostRequest,
        val plugin: ParcelFileDescriptor,
        val artifact: ParcelFileDescriptor,
    )

    private class FakeRunHostSession : RunHostSession {
        val prepareCalls = AtomicInteger(0)
        val executionPrepareCalls = AtomicInteger(0)
        var lastIdentity: RunHostIdentity? = null
        var preparedModel: RunHostRequestModel? = null
        var prepareResult = RunHostCode.OK
        var startResult = RunHostCode.OK
        var snapshotReply = RunHostSessionSnapshotReply(RunHostCode.BAD_STATE, null)
        var events: RunHostEvents? = null

        override fun setCallback(identity: RunHostIdentity, events: RunHostEvents): RunHostCode {
            lastIdentity = identity
            this.events = events
            return RunHostCode.OK
        }

        override fun prepare(
            model: RunHostRequestModel,
            duplicateDescriptors: () -> OwnedRunHostRequestDescriptors,
        ): RunHostCode {
            prepareCalls.incrementAndGet()
            preparedModel = model
            duplicateDescriptors().close()
            return prepareResult
        }

        override fun prepareExecution(
            identity: RunHostIdentity,
            descriptor: ByteArray,
            inputs: List<ExecutionPreparationInput>,
        ): RunHostCode {
            executionPrepareCalls.incrementAndGet()
            return RunHostCode.OK
        }

        override fun start(identity: RunHostIdentity): RunHostCode {
            lastIdentity = identity
            return startResult
        }

        override fun snapshot(identity: RunHostIdentity): RunHostSessionSnapshotReply = snapshotReply

        override fun cancel(identity: RunHostIdentity): RunHostCode = RunHostCode.OK

        override fun requestClose(identity: RunHostIdentity): RunHostCode = RunHostCode.OK

        override fun frameworkDestroyAuthorized(): Boolean = true
    }

    private open class DefaultExecutionSession : RunHostSession {
        override fun setCallback(identity: RunHostIdentity, events: RunHostEvents) = RunHostCode.OK
        override fun prepare(model: RunHostRequestModel, duplicateDescriptors: () -> OwnedRunHostRequestDescriptors) =
            RunHostCode.BAD_STATE
        override fun start(identity: RunHostIdentity) = RunHostCode.BAD_STATE
        override fun snapshot(identity: RunHostIdentity) = RunHostSessionSnapshotReply(RunHostCode.BAD_STATE, null)
        override fun cancel(identity: RunHostIdentity) = RunHostCode.BAD_STATE
        override fun requestClose(identity: RunHostIdentity) = RunHostCode.BAD_STATE
        override fun frameworkDestroyAuthorized() = false
    }

    private class ThrowingExecutionSession : DefaultExecutionSession() {
        override fun prepareExecution(
            identity: RunHostIdentity,
            descriptor: ByteArray,
            inputs: List<ExecutionPreparationInput>,
        ): RunHostCode = error("fixture failure")
    }

    private fun testSession(
        context: Context,
        beforeExecutionIo: (List<ExecutionPreparationInput>) -> Unit,
    ): RunHostSession {
        val type = Class.forName("com.ghostlock.app.data.runhost.RunHostSessionTestAccess")
        val instance = type.getDeclaredField("INSTANCE").get(null)
        val factory = type.declaredMethods.single { it.name.startsWith("createAppSession") && it.parameterCount == 2 }
        factory.isAccessible = true
        return factory.invoke(instance, { context }, beforeExecutionIo) as RunHostSession
    }

    private fun testSessionWithCloser(
        context: Context,
        beforeExecutionIo: (List<ExecutionPreparationInput>) -> Unit = {},
        beforeExecutionPublish: (MaterializedRunWorkspace) -> Unit = {},
        beforeForcedCleanupSchedule: () -> Unit = {},
        beforeDelayedForcedClose: () -> Unit = {},
        closer: (MaterializedRunWorkspace) -> Unit,
    ): RunHostSession {
        val type = Class.forName("com.ghostlock.app.data.runhost.RunHostSessionTestAccess")
        val instance = type.getDeclaredField("INSTANCE").get(null)
        val factory = type.declaredMethods.single {
            it.name.startsWith("createAppSessionWithCloser") && it.parameterCount == 6
        }
        factory.isAccessible = true
        return factory.invoke(
            instance,
            { context },
            beforeExecutionIo,
            beforeExecutionPublish,
            closer,
            beforeForcedCleanupSchedule,
            beforeDelayedForcedClose,
        ) as RunHostSession
    }

    private fun bindingGateSession(
        context: Context,
        beforeBind: () -> Unit,
        closer: (MaterializedRunWorkspace) -> Unit = { it.close() },
    ): RunHostSession {
        val type = Class.forName("com.ghostlock.app.data.runhost.RunHostSessionTestAccess")
        val instance = type.getDeclaredField("INSTANCE").get(null)
        val factory = type.declaredMethods.single { it.name.startsWith("createAppSessionWithBindingGate") }
        factory.isAccessible = true
        return factory.invoke(instance, { context }, beforeBind, closer)
            as RunHostSession
    }

    private fun concurrentBindingGateSession(
        context: Context,
        afterOwnerPublish: () -> Unit,
        beforeBind: () -> Unit,
    ): RunHostSession {
        val type = Class.forName("com.ghostlock.app.data.runhost.RunHostSessionTestAccess")
        val instance = type.getDeclaredField("INSTANCE").get(null)
        val factory = type.declaredMethods.single { it.name.startsWith("createAppSessionWithConcurrentBindingGates") }
        factory.isAccessible = true
        return factory.invoke(instance, { context }, afterOwnerPublish, beforeBind) as RunHostSession
    }

    private fun identityReservationGateSession(
        context: Context,
        beforeExecutionIo: (List<ExecutionPreparationInput>) -> Unit,
        beforeLoggingOwnerConstruct: () -> Unit,
    ): RunHostSession {
        val type = Class.forName("com.ghostlock.app.data.runhost.RunHostSessionTestAccess")
        val instance = type.getDeclaredField("INSTANCE").get(null)
        val factory = type.declaredMethods.single {
            it.name.startsWith("createAppSessionWithIdentityReservationGates")
        }
        factory.isAccessible = true
        return factory.invoke(instance, { context }, beforeExecutionIo, beforeLoggingOwnerConstruct)
            as RunHostSession
    }
}
