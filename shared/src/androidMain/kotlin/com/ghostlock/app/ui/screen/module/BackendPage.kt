package com.ghostlock.app.ui.screen.module

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ghostlock.app.ui.LocalUiMode
import com.ghostlock.app.ui.UiMode
import com.ghostlock.app.ui.component.material.ExpressiveScaffold
import com.ghostlock.app.ui.component.material.expressiveTopAppBarColors
import com.ghostlock.app.ui.screen.module.finish.FinishSettingsCardMaterial
import com.ghostlock.app.ui.screen.module.finish.FinishSettingsCardMiuix
import com.ghostlock.app.ui.screen.module.finish.FinishSettingsUiState
import com.ghostlock.app.ui.screen.module.payload.PayloadCardMaterial
import com.ghostlock.app.ui.screen.module.payload.PayloadCardMiuix
import com.ghostlock.app.ui.screen.module.payload.PayloadUiState
import com.ghostlock.shared.R
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TopAppBar as MiuixTopAppBar

/** Application-wide attack inputs retained from the former backend settings page. */
@Composable
fun BackendPager(
    bottomInnerPadding: Dp,
    isCurrentPage: Boolean = true,
    onOpenPayload: () -> Unit,
    onOpenFinishSettings: () -> Unit,
) {
    val payloadState = rememberPayloadState(isCurrentPage)
    val finishState = rememberFinishState(isCurrentPage)
    val openPayload = rememberOpenPayload(onOpenPayload)
    when (LocalUiMode.current) {
        UiMode.Material -> BackendPageMaterial(
            payloadState,
            finishState,
            bottomInnerPadding,
            openPayload,
            onOpenFinishSettings,
        )
        UiMode.Miuix -> BackendPageMiuix(
            payloadState,
            finishState,
            bottomInnerPadding,
            openPayload,
            onOpenFinishSettings,
        )
    }
}

@Composable
private fun rememberOpenPayload(onOpenPayload: () -> Unit): () -> Unit {
    val context = androidx.compose.ui.platform.LocalContext.current
    val app = context.applicationContext as com.ghostlock.app.UiCompositionOwner
    val model = androidx.lifecycle.viewmodel.compose.viewModel<com.ghostlock.app.ui.viewmodel.PayloadViewModel>(
        factory = app.viewModelFactory,
    )
    return remember(model, onOpenPayload) {
        { model.openPayload(); onOpenPayload() }
    }
}

@Composable
private fun rememberPayloadState(isCurrentPage: Boolean): PayloadUiState {
    val context = androidx.compose.ui.platform.LocalContext.current
    val app = context.applicationContext as com.ghostlock.app.UiCompositionOwner
    val model = androidx.lifecycle.viewmodel.compose.viewModel<com.ghostlock.app.ui.viewmodel.PayloadViewModel>(
        factory = app.viewModelFactory,
    )
    val state by model.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(isCurrentPage) { if (isCurrentPage) model.refresh() }
    return state
}

@Composable
private fun rememberFinishState(isCurrentPage: Boolean): FinishSettingsUiState {
    val context = androidx.compose.ui.platform.LocalContext.current
    val app = context.applicationContext as com.ghostlock.app.UiCompositionOwner
    val model = androidx.lifecycle.viewmodel.compose.viewModel<com.ghostlock.app.ui.viewmodel.FinishSettingsViewModel>(
        factory = app.viewModelFactory,
    )
    val state by model.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(isCurrentPage) { if (isCurrentPage) model.refresh() }
    return state
}

@Composable
private fun BackendPageMaterial(
    payloadState: PayloadUiState,
    finishState: FinishSettingsUiState,
    bottomInnerPadding: Dp,
    onOpenPayload: () -> Unit,
    onOpenFinishSettings: () -> Unit,
) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    ExpressiveScaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.paths)) },
                colors = expressiveTopAppBarColors(),
                windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                scrollBehavior = scroll,
            )
        },
    ) { insets ->
        Column(
            Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).padding(top = 16.dp, bottom = bottomInnerPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PayloadCardMaterial(payloadState, onOpenPayload)
            FinishSettingsCardMaterial(finishState, onOpenFinishSettings)
        }
    }
}

@Composable
private fun BackendPageMiuix(
    payloadState: PayloadUiState,
    finishState: FinishSettingsUiState,
    bottomInnerPadding: Dp,
    onOpenPayload: () -> Unit,
    onOpenFinishSettings: () -> Unit,
) {
    MiuixScaffold(
        topBar = { MiuixTopAppBar(title = stringResource(R.string.paths), scrollBehavior = MiuixScrollBehavior()) },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
    ) { insets ->
        Column(
            Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).padding(top = 16.dp, bottom = bottomInnerPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PayloadCardMiuix(payloadState, onOpenPayload)
            FinishSettingsCardMiuix(finishState, onOpenFinishSettings)
        }
    }
}
