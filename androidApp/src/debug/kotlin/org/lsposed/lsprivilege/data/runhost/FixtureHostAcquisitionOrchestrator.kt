package org.lsposed.lsprivilege.data.runhost

/** The debug-only orchestration used by the real Host instrumentation caller and its JVM tests. */
internal class FixtureHostAcquisitionOrchestrator<F, B, R, P, E, S, C, I>(
    private val port: Port<F, B, R, P, E, S, C, I>,
    private val afterBoundary: (Boundary) -> Unit = {},
) {
    internal enum class Boundary {
        FIXTURE_CREATED,
        BOUND,
        REMOTE_CONNECTED,
        PEER_OPENED,
        ENDPOINT_OPENED,
        PEER_CONNECTED,
        SCOPE_OPENED,
        CLIENT_OPENED,
        INPUT_ACQUIRED,
        PREPARED,
    }

    internal interface Port<F, B, R, P, E, S, C, I> {
        fun createFixture(profileValue: String): F
        fun closeFixture(fixture: F)
        fun bind(fixture: F): B
        fun unbind(binding: B)
        suspend fun awaitRemote(binding: B, fixture: F): R
        fun closeRemote(remote: R, fixture: F)
        fun setCallback(remote: R, fixture: F)
        fun openPeer(): P
        fun closePeer(peer: P)
        fun openEndpoint(remote: R, fixture: F, peer: P): E
        fun connectPeer(peer: P, endpoint: E)
        fun createScope(): S
        fun cancelScope(scope: S)
        fun createClient(peer: P, scope: S): C
        fun closeClient(client: C)
        fun inputs(fixture: F): Sequence<I>
        fun closeInput(input: I)
        suspend fun prepare(remote: R, fixture: F, inputs: List<I>)
        suspend fun workerPid(fixture: F): Int
    }

    internal data class Acquired<F, B, R, P, S, C>(
        val fixture: F,
        val binding: B,
        val remote: R,
        val peer: P,
        val scope: S,
        val client: C,
        val workerPid: Int,
        val closeOwner: AutoCloseable,
    )

    suspend fun acquire(profileValue: String): Acquired<F, B, R, P, S, C> {
        val owner = FixtureAcquisitionOwner()
        try {
            val fixture = port.createFixture(profileValue)
            owner.own { port.closeFixture(fixture) }
            afterBoundary(Boundary.FIXTURE_CREATED)

            val binding = port.bind(fixture)
            owner.own { port.unbind(binding) }
            afterBoundary(Boundary.BOUND)

            val remote = port.awaitRemote(binding, fixture)
            owner.own { port.closeRemote(remote, fixture) }
            afterBoundary(Boundary.REMOTE_CONNECTED)
            port.setCallback(remote, fixture)

            val peer = port.openPeer()
            val peerLease = owner.own { port.closePeer(peer) }
            afterBoundary(Boundary.PEER_OPENED)
            val endpoint = port.openEndpoint(remote, fixture, peer)
            afterBoundary(Boundary.ENDPOINT_OPENED)
            port.connectPeer(peer, endpoint)
            afterBoundary(Boundary.PEER_CONNECTED)

            val scope = port.createScope()
            owner.own { port.cancelScope(scope) }
            afterBoundary(Boundary.SCOPE_OPENED)
            val client = port.createClient(peer, scope)
            owner.own { port.closeClient(client) }
            peerLease.detach() // the composite client is the peer's sole closer after construction.
            afterBoundary(Boundary.CLIENT_OPENED)

            val inputs = mutableListOf<I>()
            val inputLeases = mutableListOf<FixtureAcquisitionOwner.Lease>()
            try {
                for (input in port.inputs(fixture)) {
                    inputs += input
                    inputLeases += owner.own { port.closeInput(input) }
                    afterBoundary(Boundary.INPUT_ACQUIRED)
                }
                port.prepare(remote, fixture, inputs)
                afterBoundary(Boundary.PREPARED)
            } finally {
                inputLeases.asReversed().forEach(FixtureAcquisitionOwner.Lease::release)
            }

            val workerPid = port.workerPid(fixture)
            return Acquired(fixture, binding, remote, peer, scope, client, workerPid, owner.transfer())
        } catch (failure: Throwable) {
            try {
                owner.close()
            } catch (cleanup: Throwable) {
                failure.addSuppressed(cleanup)
            }
            throw failure
        }
    }
}
