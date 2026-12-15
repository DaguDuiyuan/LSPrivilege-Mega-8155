package org.lsposed.lsprivilege.plugin.host.v2

import org.lsposed.lsprivilege.plugin.api.v2.ExactExtensionRef
import org.lsposed.lsprivilege.plugin.api.v2.PluginArchitecture
import org.lsposed.lsprivilege.plugin.api.v2.PluginIdentity
import org.lsposed.lsprivilege.plugin.api.v2.PluginPlatform
import org.lsposed.lsprivilege.plugin.api.v2.PluginRuntimeTarget
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class OperationBindingPlanTest {
    private val callerA = extension("dev.lsprivilege.backend", 1, "consumer-a")
    private val callerB = extension("dev.lsprivilege.backend", 1, "consumer-b")
    private val implementationV1 = extension("dev.lsprivilege.extractor", 1, "extractor")
    private val implementationV2 = extension("dev.lsprivilege.extractor", 2, "extractor")
    private val domain = OperationActivationDomain(callerA, "test-domain")

    @Test
    fun sameShapeImplementationsCoexistAndEachCallerUsesItsExactSelection() {
        val v1 = candidate(implementationV1, "same-shape")
        val v2 = candidate(implementationV2, "same-shape")
        val plan = OperationBindingPlan(
            listOf(
                OperationBindingSelection(callerA, CONTRACT, implementationV1),
                OperationBindingSelection(callerB, CONTRACT, implementationV2),
            ),
            domainEnabledInstallations = listOf(
                callerA.plugin.toPackageIdentity(),
                callerB.plugin.toPackageIdentity(),
                implementationV1.plugin.toPackageIdentity(),
                implementationV2.plugin.toPackageIdentity(),
            ),
        )

        assertSame(v1.value, resolveOperationBinding(domain, callerA, CONTRACT, listOf(v1, v2), plan).value)
        assertSame(v2.value, resolveOperationBinding(domain, callerB, CONTRACT, listOf(v1, v2), plan).value)
    }

    @Test
    fun aSingleCandidateIsSelectedWithoutAnExplicitPlan() {
        val only = candidate(implementationV1, "shape-v1")

        assertSame(
            only.value,
            resolveOperationBinding(domain, callerA, CONTRACT, listOf(only), OperationBindingPlan.EMPTY).value,
        )
    }

    @Test
    fun multipleCandidatesRequireAnExplicitCallerSelection() {
        val candidates = listOf(candidate(implementationV1, "same-shape"), candidate(implementationV2, "same-shape"))

        assertFailsWith<IllegalStateException> {
            resolveOperationBinding(domain, callerA, CONTRACT, candidates, OperationBindingPlan.EMPTY)
        }
    }

    @Test
    fun sameContractIdWithDifferentShapesConflictsEvenWhenOneImplementationWasSelected() {
        val candidates = listOf(candidate(implementationV1, "shape-one"), candidate(implementationV2, "shape-two"))
        val plan = OperationBindingPlan(listOf(OperationBindingSelection(callerA, CONTRACT, implementationV1)))

        assertFailsWith<IllegalArgumentException> {
            resolveOperationBinding(domain, callerA, CONTRACT, candidates, plan)
        }
    }

    @Test
    fun duplicateCallerContractSelectionIsRejected() {
        assertFailsWith<IllegalArgumentException> {
            OperationBindingPlan(
                listOf(
                    OperationBindingSelection(callerA, CONTRACT, implementationV1),
                    OperationBindingSelection(callerA, CONTRACT, implementationV2),
                ),
            )
        }
    }

    @Test
    fun selectedImplementationMustAlsoBeExplicitlyDomainEnabled() {
        val plan = OperationBindingPlan(
            selections = listOf(OperationBindingSelection(callerA, CONTRACT, implementationV2)),
            domainEnabledInstallations = listOf(callerA.plugin.toPackageIdentity()),
        )

        assertFailsWith<IllegalArgumentException> {
            plan.requireDomainEnabledSelections()
        }
    }

    @Test
    fun explicitDomainMembershipIsTheOnlyEnabledSource() {
        val plan = OperationBindingPlan(
            selections = listOf(OperationBindingSelection(callerA, CONTRACT, implementationV2)),
            domainEnabledInstallations = listOf(callerA.plugin.toPackageIdentity()),
        )

        assertFailsWith<IllegalArgumentException> { plan.requireDomainEnabledSelections() }
        kotlin.test.assertFalse(plan.isEnabled(implementationV2.plugin.toPackageIdentity(), callerA))
    }

    private fun candidate(identity: ExactExtensionRef, shape: String) =
        OperationBindingCandidate(identity, CONTRACT, shape, Any())

    private fun extension(pluginId: String, version: Long, extensionId: String) = ExactExtensionRef(
        plugin = PluginIdentity(
            org.lsposed.lsprivilege.plugin.api.v2.PluginCoordinate("dev.fixture", pluginId),
            version,
            PluginRuntimeTarget(PluginPlatform.ANDROID, PluginArchitecture.ARM64, 26),
        ),
        moduleId = "main",
        extensionPointId = "lsprivilege.operationSurface",
        extensionId = extensionId,
    )

    private companion object {
        const val CONTRACT = "dev.lsprivilege.contract.extractor"
    }
}
