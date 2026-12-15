package org.lsposed.lsprivilege.data.runhost.wire

import org.lsposed.lsprivilege.core.runhost.RunHostArtifactKind
import org.lsposed.lsprivilege.core.runhost.RunHostArtifactRequest
import org.lsposed.lsprivilege.core.runhost.RunHostRequestModel
import org.lsposed.lsprivilege.core.runhost.semanticFingerprint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Shared normalized request semantics used by both App and Shizuku clients. */
class RunHostSharedWireTest {
    /** Equivalent typed requests yield one fingerprint independent of transport. */
    @Test
    fun semanticFingerprintIsTransportNeutral() {
        val first = request()
        val second = request().copy()
        assertEquals(first.semanticFingerprint(), second.semanticFingerprint())
    }

    /** Ordered typed-field changes alter the idempotency authority. */
    @Test
    fun semanticFingerprintChangesWithRequestMeaning() {
        val first = request()
        val second = first.copy(generation = 2L)
        assertNotEquals(first.semanticFingerprint(), second.semanticFingerprint())
    }

    private fun request(): RunHostRequestModel = RunHostRequestModel(
        runId = "0".repeat(32),
        generation = 1L,
        backendKey = "DIAGNOSE",
        profileArtifactId = "profile",
        payloadItems = emptyList(),
        finishItems = emptyList(),
        artifacts = listOf(
            RunHostArtifactRequest(
                logicalId = "profile",
                kind = RunHostArtifactKind.PROFILE,
                byteCount = 3L,
                sha256 = "a".repeat(64),
            ),
        ),
    )
}
