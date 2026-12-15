package org.lsposed.lsprivilege.plugin.testkit.v2

import androidx.compose.runtime.DisposableEffect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ClassloaderAndComposeFixturesTest {
    @Test
    fun protectedNamespacesRejectSdkAndComposeDefinitionsWithoutGenericJetbrainsBan() {
        assertEquals(
            listOf(
                "java.",
                "javax.",
                "kotlin.",
                "kotlinx.coroutines.",
                "androidx.compose.",
                "org.lsposed.lsprivilege.plugin.api.",
                "org.lsposed.lsprivilege.plugin.ui.",
            ),
            ProtectedNamespaceFixtures.protectedPrefixes(),
        )
        val classes = listOf(
            "java.lang.Injected",
            "javax.crypto.Injected",
            "kotlin.Injected",
            "kotlinx.coroutines.Injected",
            "org.lsposed.lsprivilege.plugin.api.v2.Injected",
            "org.lsposed.lsprivilege.plugin.ui.v2.Injected",
            "androidx.compose.runtime.Injected",
            "org.jetbrains.example.PluginPrivate",
        )
        assertEquals(
            classes.dropLast(1),
            ProtectedNamespaceFixtures.violations(classes),
        )
        assertFailsWith<IllegalStateException> { ProtectedNamespaceFixtures.requirePluginPrivate(classes) }
        ProtectedNamespaceFixtures.requirePluginPrivate(listOf("org.jetbrains.example.PluginPrivate"))
    }

    @Test
    fun payloadBoundariesKeepHostJnaIdentityAndPluginNativeOwnership() {
        val sharedPrivateClass = "dev.lsprivilege.PrivateHelper"
        val ui = PayloadDefinitionFixture(FixturePayloadSide.UI, listOf(sharedPrivateClass), emptyList())
        val runtime = PayloadDefinitionFixture(
            FixturePayloadSide.RUNTIME,
            listOf(sharedPrivateClass, "com.sun.jna.PluginBundled"),
            listOf("lib/x86_64/libbackend.so"),
        )
        ClassloaderBoundaryFixtures.requireValid(
            ui,
            runtime,
            RuntimeNativeOwnershipFixture(
                FixtureNativeOwner.HOST,
                FixtureNativeOwner.PLUGIN_RUNTIME_CHILD,
            ),
        )

        assertFailsWith<IllegalArgumentException> {
            ClassloaderBoundaryFixtures.requireValid(
                PayloadDefinitionFixture(FixturePayloadSide.UI, listOf("a.A", "a.A"), emptyList()),
                runtime,
                RuntimeNativeOwnershipFixture(
                    FixtureNativeOwner.HOST,
                    FixtureNativeOwner.PLUGIN_RUNTIME_CHILD,
                ),
            )
        }
        assertFailsWith<IllegalArgumentException> {
            ClassloaderBoundaryFixtures.requireValid(
                PayloadDefinitionFixture(FixturePayloadSide.UI, listOf("a.A"), listOf("libbad.so")),
                runtime,
                RuntimeNativeOwnershipFixture(
                    FixtureNativeOwner.HOST,
                    FixtureNativeOwner.PLUGIN_RUNTIME_CHILD,
                ),
            )
        }
        assertFailsWith<IllegalArgumentException> {
            ClassloaderBoundaryFixtures.requireValid(
                ui,
                runtime,
                RuntimeNativeOwnershipFixture(FixtureNativeOwner.PLUGIN_RUNTIME_CHILD, FixtureNativeOwner.PLUGIN_RUNTIME_CHILD),
            )
        }
        assertFailsWith<IllegalArgumentException> {
            ClassloaderBoundaryFixtures.requireValid(
                ui,
                runtime,
                RuntimeNativeOwnershipFixture(FixtureNativeOwner.HOST, FixtureNativeOwner.HOST),
            )
        }
    }

    @Test
    fun composeHostDisposesContentAndCloseIsIdempotent() {
        var disposed = false
        val host = ComposeFixtureHost()
        host.setContent {
            DisposableEffect(Unit) {
                onDispose { disposed = true }
            }
        }
        host.close()
        host.close()
        assertTrue(disposed)
        assertFailsWith<IllegalStateException> { host.setContent { } }
        assertFailsWith<IllegalStateException> { host.awaitIdle() }
    }
}
