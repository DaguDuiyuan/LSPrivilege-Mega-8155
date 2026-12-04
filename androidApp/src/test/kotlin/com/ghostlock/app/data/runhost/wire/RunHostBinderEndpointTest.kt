package com.ghostlock.app.data.runhost.wire

import android.os.ParcelFileDescriptor
import com.ghostlock.app.core.runhost.RunHostCode
import com.ghostlock.app.data.runhost.RunHostEvents
import com.ghostlock.app.core.runhost.RunHostIdentity
import com.ghostlock.app.core.runhost.RunHostRequestModel
import com.ghostlock.app.data.runhost.RunHostSession
import com.ghostlock.app.data.runhost.RunHostSessionSnapshotReply
import com.ghostlock.app.core.runhost.RunHostSnapshotModel
import com.ghostlock.app.data.runhost.OwnedRunHostRequestDescriptors
import com.ghostlock.app.domain.run.LogDraft
import com.ghostlock.app.run.IRunHostCallback
import com.ghostlock.app.run.RunHostLogRecord
import com.ghostlock.app.run.RunHostRequest
import com.ghostlock.app.run.RunHostSnapshot
import com.ghostlock.app.run.RunInputArtifactParcel
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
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
    fun callbackAdapterConvertsLogAndContainsBinderFailure() {
        val session = FakeRunHostSession()
        val endpoint = RunHostBinderEndpoint(session)
        val calls = AtomicInteger(0)
        val callback = callback(onLog = { calls.incrementAndGet(); error("binder failure") })
        assertEquals(RunHostCode.OK.wireValue, endpoint.setCallback(identity.runId, identity.generation, callback))

        val accepted = requireNotNull(session.events).onLog(
            identity,
            9L,
            LogDraft(com.ghostlock.app.domain.run.LogOrigin.Kotlin, com.ghostlock.app.domain.run.LogLevel.Info, "endpoint"),
        )

        assertFalse(accepted)
        assertEquals(1, calls.get())
    }

    @Test
    fun snapshotReplyPreservesPortFailureCode() {
        val session = FakeRunHostSession().apply { snapshotReply = RunHostSessionSnapshotReply(RunHostCode.NOT_READY, null) }
        val reply = RunHostBinderEndpoint(session).getSnapshot(identity.runId, identity.generation)
        assertEquals(RunHostCode.NOT_READY.wireValue, reply.code)
        assertNull(reply.snapshot)
    }

    private fun callback(onLog: (RunHostLogRecord) -> Unit = {}): IRunHostCallback =
        object : IRunHostCallback.Stub() {
            override fun onLog(record: RunHostLogRecord) = onLog.invoke(record)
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

    private fun assertDecodedDescriptorsClosed(fixture: WireRequestFixture) {
        assertFalse(fixture.plugin.fileDescriptor.valid())
        assertFalse(fixture.artifact.fileDescriptor.valid())
        assertNull(fixture.request.pluginArchiveFd)
        assertNull(fixture.request.artifacts.single().fd)
    }

    private data class WireRequestFixture(
        val request: RunHostRequest,
        val plugin: ParcelFileDescriptor,
        val artifact: ParcelFileDescriptor,
    )

    private class FakeRunHostSession : RunHostSession {
        val prepareCalls = AtomicInteger(0)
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

        override fun start(identity: RunHostIdentity): RunHostCode {
            lastIdentity = identity
            return startResult
        }

        override fun snapshot(identity: RunHostIdentity): RunHostSessionSnapshotReply = snapshotReply

        override fun cancel(identity: RunHostIdentity): RunHostCode = RunHostCode.OK

        override fun requestClose(identity: RunHostIdentity): RunHostCode = RunHostCode.OK

        override fun frameworkDestroyAuthorized(): Boolean = true
    }
}
