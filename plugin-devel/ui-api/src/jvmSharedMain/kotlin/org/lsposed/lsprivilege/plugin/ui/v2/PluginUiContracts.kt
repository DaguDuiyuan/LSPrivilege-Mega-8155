package org.lsposed.lsprivilege.plugin.ui.v2

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationSourceFactory
import org.lsposed.lsprivilege.plugin.api.v2.ConsumerOptions
import org.lsposed.lsprivilege.plugin.api.v2.ExactExtensionRef
import org.lsposed.lsprivilege.plugin.api.v2.PluginContext
import org.lsposed.lsprivilege.plugin.api.v2.SourceContext
import org.lsposed.lsprivilege.plugin.api.v2.SourceOpenInput
import org.lsposed.lsprivilege.plugin.api.v2.AttackSession
import org.lsposed.lsprivilege.plugin.api.v2.OperationOutcome
import org.lsposed.lsprivilege.plugin.api.v2.RunInfrastructureFailure
import org.lsposed.lsprivilege.plugin.api.v2.ResourceProviderScope
import org.lsposed.lsprivilege.plugin.api.v2.AttackInputException

interface PluginNavigation {
    fun open(route: String)

    fun back(): Boolean
}

interface PluginUiContext {
    val plugin: PluginContext
    val extension: ExactExtensionRef
    val navigation: PluginNavigation
}

interface AttackUiScope<Q : Any, R : Any> {
    val session: AttackSession<Q, R>
    val outcomeState: State<OperationOutcome<R>?>
    val infrastructureFailureState: State<RunInfrastructureFailure?>
    val inputFailureState: State<AttackInputException?>
    val outcome: OperationOutcome<R>?
    val infrastructureFailure: RunInfrastructureFailure?
    fun requestRun()
    suspend fun prepareProvider(pointId: String)
}

interface AttackUiProfile<Q : Any, R : Any> {
    val attackId: String
    @Composable fun Preparation(scope: AttackUiScope<Q, R>)
    @Composable fun Runtime(scope: AttackUiScope<Q, R>)
}

interface ResourceProviderScopeUi<T : Any> : ResourceProviderScope<T>

interface ConsumerUiContext : PluginUiContext

fun interface ConsumerUiFactory {
    fun create(context: ConsumerUiContext): ConsumerOptionsSession
}

interface ConsumerOptionsSession : AutoCloseable {
    @Composable
    fun Content()

    fun options(): ConsumerOptions

    override fun close()
}

fun interface ConsumerModalContentFactory {
    fun create(context: ConsumerUiContext): ConsumerModalContentSession
}

interface ConsumerModalContentSession : AutoCloseable {
    @Composable
    fun Content()

    override fun close()
}

interface InteractiveConfigurationSource<T : Any> : org.lsposed.lsprivilege.plugin.api.v2.ConfigurationSource<T> {
    @Composable
    fun Content()
}

interface InteractiveConfigurationSourceFactory<T : Any> : ConfigurationSourceFactory<T> {
    override fun open(input: SourceOpenInput, context: SourceContext): InteractiveConfigurationSource<T>
}
