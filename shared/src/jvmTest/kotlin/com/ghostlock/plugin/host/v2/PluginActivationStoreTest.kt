package com.ghostlock.plugin.host.v2

import com.ghostlock.plugin.api.v2.ExecutionDomain
import com.ghostlock.plugin.api.v2.ExactExtensionRef
import com.ghostlock.plugin.api.v2.PluginCoordinate
import com.ghostlock.plugin.core.v2.ArchitectureModel
import com.ghostlock.plugin.core.v2.PlatformModel
import com.ghostlock.plugin.core.v2.TargetModel
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class PluginActivationStoreTest {
    @Test
    fun recordRoundTripsExactInstallationAndBindings() {
        val root = Files.createTempDirectory("activation-store-")
        val installation = identity()
        val ref = reference(installation)
        val record = PluginActivationRecord(
            hostDomainId = "domain-a",
            executionDomain = ExecutionDomain.APP_UID,
            domainEnabledInstallations = setOf(installation),
            attack = ref,
            operationSelections = listOf(OperationBindingSelection(ref, "contract.attack", ref)),
            extensionSelections = listOf(ExtensionBindingSelection(ref, "ghostlock.attack", listOf(ref))),
        )
        val store = PluginActivationStore(root)

        store.write(record)

        assertEquals(record, store.read("domain-a"))
        assertNull(store.read("another-domain"))
    }

    @Test
    fun corruptRecordFailsInsteadOfSelectingAnotherAttack() {
        val root = Files.createTempDirectory("activation-store-corrupt-")
        val path = root.resolve("plugin-activations-v2/domain-a.json")
        Files.createDirectories(path.parent)
        Files.writeString(path, "{broken")

        assertFailsWith<IllegalStateException> { PluginActivationStore(root).read("domain-a") }
    }

    @Test
    fun recordCannotSelectAnAttackOutsideItsEnabledInstallations() {
        val identity = identity()
        assertFailsWith<IllegalArgumentException> {
            PluginActivationRecord(
                "domain-a", ExecutionDomain.APP_UID, emptySet(), reference(identity), emptyList(), emptyList(),
            )
        }
    }

    @Test
    fun freshActivationSeedsOnlyWhenExactlyOneAttackIsEligible() {
        val only = AttackRuntimeEntry("attack", reference(identity()))
        assertNull(initialAttackCandidate(emptyList()))
        assertEquals(only, initialAttackCandidate(listOf(only)))
        assertNull(initialAttackCandidate(listOf(only, only.copy(id = "another"))))
    }

    @Test
    fun unavailableExactAttackFailsExplicitly() {
        val record = PluginActivationRecord(
            "domain-a", ExecutionDomain.APP_UID, setOf(identity()), reference(identity()), emptyList(), emptyList(),
        )
        val failure = assertFailsWith<IllegalArgumentException> {
            record.requireAvailableAttack(emptyList())
        }
        kotlin.test.assertTrue(failure.message.orEmpty().contains("missing exact Attack"))
    }

    private fun identity() = PluginPackageIdentity(
        PluginCoordinate("example", "backend"), 1,
        TargetModel(PlatformModel.ANDROID, ArchitectureModel.ARM64, null),
    )

    private fun reference(identity: PluginPackageIdentity) = ExactExtensionRef(
        identity.toApiIdentity(), "main", "ghostlock.attack", "attack",
    )
}
