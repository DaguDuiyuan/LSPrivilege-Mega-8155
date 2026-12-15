package org.lsposed.lsprivilege.plugin.host.v2

import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationRecordId
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationRef
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationTypeId
import org.lsposed.lsprivilege.plugin.api.v2.PluginCoordinate
import kotlin.test.Test
import kotlin.test.assertFailsWith

class RunConfigurationReadinessContractTest {
    @Test
    fun `only exact available ready record can enter a run`() {
        stored().requireRunEligible(ref)

        assertFailsWith<IllegalArgumentException> {
            stored(recordState = "DRAFT").requireRunEligible(ref)
        }
        assertFailsWith<IllegalArgumentException> {
            stored(available = false).requireRunEligible(ref)
        }
        assertFailsWith<IllegalArgumentException> {
            stored(deleted = true).requireRunEligible(ref)
        }
        assertFailsWith<IllegalArgumentException> {
            stored(revision = 2).requireRunEligible(ref)
        }
    }

    private fun stored(
        deleted: Boolean = false,
        recordState: String = "READY",
        available: Boolean = true,
        revision: Long = 1,
    ) = StoredConfiguration(
        recordId = "record",
        ownerGroupId = "dev.fixture",
        ownerPluginId = "fixture.sdk",
        typeLocalId = "profile",
        payloadDigest = DIGEST,
        displayName = "Profile",
        originKind = "created",
        deleted = deleted,
        revision = revision,
        recordState = recordState,
        available = available,
    )

    private companion object {
        val DIGEST = "a".repeat(64)
        val ref = ConfigurationRef<Any>(
            ConfigurationRecordId("record"),
            ConfigurationTypeId(PluginCoordinate("dev.fixture", "fixture.sdk"), "profile"),
            DIGEST,
            1,
        )
    }
}
