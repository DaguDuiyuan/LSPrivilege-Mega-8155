package com.ghostlock.app

import kotlin.test.Test
import kotlin.test.assertEquals

class HostRunActionAdapterTest {
    @Test
    fun activeAttackV2RequestRunOwnsTheSharedPrimaryButton() {
        val calls = mutableListOf<String>()
        val button = HostRunActionAdapter.primaryAction(
            v2RequestRun = { calls += "attack-v2-scope" },
            legacyAction = { calls += "legacy-run-view-model" },
        )

        button()

        assertEquals(listOf("attack-v2-scope"), calls)
    }

    @Test
    fun legacyRunViewModelIsUsedOnlyWhenNoAttackV2ControllerIsActive() {
        val calls = mutableListOf<String>()
        val button = HostRunActionAdapter.primaryAction(
            v2RequestRun = null,
            legacyAction = { calls += "legacy-run-view-model" },
        )

        button()

        assertEquals(listOf("legacy-run-view-model"), calls)
    }
}
