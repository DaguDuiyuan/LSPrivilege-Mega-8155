package org.lsposed.lsprivilege.data.runhost

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class FixtureHostAcquisitionOrchestratorTest {
    @Test
    fun openEndpointFailureClosesTheRealOrchestrationPrefixInReverseOrderOnce() = verify("openEndpoint")

    @Test
    fun connectFailureClosesPeerBindingAndFixtureInReverseOrderOnce() = verify("connectPeer")

    @Test
    fun prepareFailureClosesEveryAcquiredInputAndOwnerExactlyOnce() = verify("prepare")

    private fun verify(failureBoundary: String) = runBlocking {
        val fixtureDirectory = Files.createTempDirectory("host-fixture-orchestration-").toFile()
        val closed = mutableListOf<String>()
        val port = RecordingPort(fixtureDirectory, closed, failureBoundary)
        val orchestrator = FixtureHostAcquisitionOrchestrator(port)

        try {
            orchestrator.acquire("loaded-profile")
            error("expected injected failure at $failureBoundary")
        } catch (expected: IllegalStateException) {
            assertEquals("injected $failureBoundary failure", expected.message)
        }

        val expected = when (failureBoundary) {
            "openEndpoint" -> listOf("peer", "remote", "binding", "fixture")
            "connectPeer" -> listOf("peer", "remote", "binding", "fixture")
            else -> listOf("input-2", "input-1", "client", "peer-owned-by-client", "scope", "remote", "binding", "fixture")
        }
        assertEquals(expected, closed)
        assertEquals(closed.size, closed.toSet().size)
        assertFalse(fixtureDirectory.exists())
    }

    private data class Fixture(val directory: File)
    private data class Binding(val active: Boolean = true)
    private data class Remote(val active: Boolean = true)
    private data class Peer(val active: Boolean = true)
    private data class Endpoint(val active: Boolean = true)
    private data class Scope(val active: Boolean = true)
    private data class Client(val active: Boolean = true)
    private data class Input(val id: String)

    private class RecordingPort(
        private val directory: File,
        private val closed: MutableList<String>,
        private val failureBoundary: String,
    ) : FixtureHostAcquisitionOrchestrator.Port<Fixture, Binding, Remote, Peer, Endpoint, Scope, Client, Input> {
        private fun fail(boundary: String) {
            if (failureBoundary == boundary) error("injected $boundary failure")
        }

        override fun createFixture(profileValue: String): Fixture {
            directory.resolve("manifest.json").writeText("test fixture")
            fail("createFixture")
            return Fixture(directory)
        }
        override fun closeFixture(fixture: Fixture) { closed += "fixture"; fixture.directory.deleteRecursively() }
        override fun bind(fixture: Fixture): Binding { fail("bind"); return Binding() }
        override fun unbind(binding: Binding) { closed += "binding" }
        override suspend fun awaitRemote(binding: Binding, fixture: Fixture): Remote = Remote()
        override fun closeRemote(remote: Remote, fixture: Fixture) { closed += "remote" }
        override fun setCallback(remote: Remote, fixture: Fixture) = Unit
        override fun openPeer(): Peer = Peer()
        override fun closePeer(peer: Peer) { closed += "peer" }
        override fun openEndpoint(remote: Remote, fixture: Fixture, peer: Peer): Endpoint {
            fail("openEndpoint")
            return Endpoint()
        }
        override fun connectPeer(peer: Peer, endpoint: Endpoint) { fail("connectPeer") }
        override fun createScope(): Scope = Scope()
        override fun cancelScope(scope: Scope) { closed += "scope" }
        override fun createClient(peer: Peer, scope: Scope): Client = Client()
        override fun closeClient(client: Client) {
            closed += "client"
            closed += "peer-owned-by-client"
        }
        override fun inputs(fixture: Fixture): Sequence<Input> = sequenceOf(Input("input-1"), Input("input-2"))
        override fun closeInput(input: Input) { closed += input.id }
        override suspend fun prepare(remote: Remote, fixture: Fixture, inputs: List<Input>) {
            fail("prepare")
        }
        override suspend fun workerPid(fixture: Fixture): Int = 42001
    }
}
