package org.lsposed.lsprivilege.data.runhost.client

import org.lsposed.lsprivilege.core.runhost.RunHostCode
import org.lsposed.lsprivilege.core.runhost.RunHostSnapshotModel
import org.lsposed.lsprivilege.core.runhost.RunHostIdentity
import org.lsposed.lsprivilege.run.IRunHost
import kotlinx.coroutines.CoroutineScope

/** Shared typed client outcome for App and Shizuku transports. */
sealed interface RunHostClientOutcome {
    /** Host published a decoded immutable terminal snapshot. */
    data class Terminal(val snapshot: RunHostSnapshotModel) : RunHostClientOutcome

    /** A synchronous lifecycle method rejected the run. */
    data class Rejected(val code: RunHostCode) : RunHostClientOutcome

    /** Binder died or the typed wire violated its invariant. */
    data class TransportFailure(val code: RunHostCode) : RunHostClientOutcome
}

/** Internal-only device-test pauses; production constructors always use the no-op instance. */
internal data class RunHostClientTestLatches(
    val afterBindBeforeCallback: () -> Unit = {},
    val afterTerminalDrainBeforeClose: () -> Unit = {},
    val loggingOwnerFactory: (IRunHost, RunHostIdentity, CoroutineScope, (String) -> Unit) -> RunHostLoggingOwner =
        { host, identity, scope, onIncomplete -> RunHostLoggingClientOwner(host, identity, scope, onIncomplete) },
)

/** Client-owned seam so lifecycle tests can isolate business binder behavior from the RPC carrier. */
internal interface RunHostLoggingOwner : AutoCloseable {
    suspend fun awaitLoggingCallClosed()
}
