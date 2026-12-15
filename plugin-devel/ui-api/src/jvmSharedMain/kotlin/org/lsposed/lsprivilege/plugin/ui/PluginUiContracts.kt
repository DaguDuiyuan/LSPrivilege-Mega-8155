package org.lsposed.lsprivilege.plugin.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import org.lsposed.lsprivilege.plugin.api.AttackSession
import org.lsposed.lsprivilege.plugin.api.OperationOutcome
import org.lsposed.lsprivilege.plugin.api.RunInfrastructureFailure
import org.lsposed.lsprivilege.plugin.api.ResourceProviderScope
import org.lsposed.lsprivilege.plugin.api.AttackInputException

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
