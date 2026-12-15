package org.lsposed.lsprivilege.plugin.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import org.lsposed.lsprivilege.plugin.api.ConfigurationSourceFactory
import org.lsposed.lsprivilege.plugin.api.ConsumerOptions
import org.lsposed.lsprivilege.plugin.api.ExactExtensionRef
import org.lsposed.lsprivilege.plugin.api.PluginContext
import org.lsposed.lsprivilege.plugin.api.SourceContext
import org.lsposed.lsprivilege.plugin.api.SourceOpenInput
import org.lsposed.lsprivilege.plugin.api.AttackSession
import org.lsposed.lsprivilege.plugin.api.OperationOutcome
import org.lsposed.lsprivilege.plugin.api.RunInfrastructureFailure
import org.lsposed.lsprivilege.plugin.api.ResourceProviderScope
import org.lsposed.lsprivilege.plugin.api.AttackInputException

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

interface InteractiveConfigurationSource<T : Any> : org.lsposed.lsprivilege.plugin.api.ConfigurationSource<T> {
    @Composable
    fun Content()
}

interface InteractiveConfigurationSourceFactory<T : Any> : ConfigurationSourceFactory<T> {
    override fun open(input: SourceOpenInput, context: SourceContext): InteractiveConfigurationSource<T>
}
