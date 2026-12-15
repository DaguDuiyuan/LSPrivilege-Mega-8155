package dev.lsprivilege.hostfixture

import kotlinx.coroutines.flow.Flow
import org.lsposed.lsprivilege.plugin.api.Contribution
import org.lsposed.lsprivilege.plugin.api.ExecutionDomain
import org.lsposed.lsprivilege.plugin.api.Operation
import org.lsposed.lsprivilege.plugin.api.OperationOutcome
import org.lsposed.lsprivilege.plugin.api.PluginContext
import org.lsposed.lsprivilege.plugin.api.RunSessionStopHandler
import org.lsposed.lsprivilege.plugin.api.ExternalEffectState
import org.lsposed.lsprivilege.plugin.api.OperationOutcome.Completed
import java.util.concurrent.CountDownLatch
import kotlinx.serialization.Serializable

private const val PLUGIN_ID = "dev.lsprivilege.hostfixture"

@Serializable
data class HostFixtureRequest(val value: String)

@Operation(id = "attack", displayNameKey = "fixture.attack")
interface HostFixtureOperations {
    @Operation(id = "run", displayNameKey = "fixture.run", domains = [ExecutionDomain.APP_UID])
    suspend fun run(request: HostFixtureRequest): OperationOutcome<String>
}

@Contribution
class HostFixtureRunService(private val plugin: PluginContext) : HostFixtureOperations, RunSessionStopHandler, AutoCloseable {
    private val logger = plugin.logger("$PLUGIN_ID.run")
    @Volatile private var stopGate: CountDownLatch? = null
    @Volatile private var activeRunId = "unknown"

    override suspend fun run(request: HostFixtureRequest): OperationOutcome<String> {
        val mode = request.value.substringBefore(':')
        activeRunId = request.value.substringAfter(':', "unknown")
        if (mode == "cooperative-stop" || mode == "gated-stop-handler") {
            val gate = CountDownLatch(1)
            stopGate = gate
            logger.info("FIXTURE_RUN_WAITING $mode")
            gate.await()
        }
        logger.info("FIXTURE_RUN $mode")
        return Completed("ran:$mode", ExternalEffectState.NONE)
    }

    override fun requestStop() {
        logger.info("STOP_HANDLER_ENTERED $activeRunId")
        stopGate?.countDown()
    }

    override fun close() {
        logger.info("FIXTURE_CLOSED")
    }
}
