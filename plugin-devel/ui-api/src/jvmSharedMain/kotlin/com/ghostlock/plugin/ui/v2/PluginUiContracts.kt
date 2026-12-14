package com.ghostlock.plugin.ui.v2

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import com.ghostlock.plugin.api.v2.ConfigurationSourceFactory
import com.ghostlock.plugin.api.v2.ConsumerOptions
import com.ghostlock.plugin.api.v2.ExactExtensionRef
import com.ghostlock.plugin.api.v2.PluginContext
import com.ghostlock.plugin.api.v2.SourceContext
import com.ghostlock.plugin.api.v2.SourceOpenInput
import com.ghostlock.plugin.api.v2.AttackSession
import com.ghostlock.plugin.api.v2.OperationOutcome
import com.ghostlock.plugin.api.v2.RunInfrastructureFailure
import com.ghostlock.plugin.api.v2.ResourceProviderScope
import com.ghostlock.plugin.api.v2.AttackInputException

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

interface InteractiveConfigurationSource<T : Any> : com.ghostlock.plugin.api.v2.ConfigurationSource<T> {
    @Composable
    fun Content()
}

interface InteractiveConfigurationSourceFactory<T : Any> : ConfigurationSourceFactory<T> {
    override fun open(input: SourceOpenInput, context: SourceContext): InteractiveConfigurationSource<T>
}
