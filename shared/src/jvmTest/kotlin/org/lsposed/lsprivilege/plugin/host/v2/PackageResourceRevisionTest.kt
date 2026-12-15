package org.lsposed.lsprivilege.plugin.host.v2

import org.lsposed.lsprivilege.plugin.api.v2.ArtifactRef
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationRecordId
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationRef
import org.lsposed.lsprivilege.plugin.api.v2.ConfigurationTypeId
import org.lsposed.lsprivilege.plugin.api.v2.PluginCoordinate
import org.lsposed.lsprivilege.plugin.api.v2.PluginArchitecture
import org.lsposed.lsprivilege.plugin.api.v2.PluginIdentity
import org.lsposed.lsprivilege.plugin.api.v2.PluginPlatform
import org.lsposed.lsprivilege.plugin.api.v2.PluginRuntimeTarget
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

class PackageResourceRevisionTest {
    @Test
    fun `same plugin version resources for distinct targets coexist and revise independently`() {
        val root = createTempDirectory("package-resource-targets")
        val catalog = newCatalog(root)
        val androidIdentity = PluginIdentity(
            org.lsposed.lsprivilege.plugin.api.v2.PluginCoordinate("dev.fixture", "multitarget"),
            4,
            PluginRuntimeTarget(PluginPlatform.ANDROID, PluginArchitecture.ARM64, 31),
        )
        val jvmIdentity = androidIdentity.copy(
            target = PluginRuntimeTarget(PluginPlatform.DESKTOP_LINUX, PluginArchitecture.X86_64, null),
        )
        val androidResource = StoredResourceRef(androidIdentity.toStoredIdentityForTest(), "main", "profile")
        val jvmResource = StoredResourceRef(jvmIdentity.toStoredIdentityForTest(), "main", "profile")
        val androidConfigId = packageResourceRecordId(androidIdentity, "main", "profile")
        val jvmConfigId = packageResourceRecordId(jvmIdentity, "main", "profile")
        val androidArtifactId = packageResourceRecordId(androidIdentity, "main", "payload")
        val jvmArtifactId = packageResourceRecordId(jvmIdentity, "main", "payload")
        assertNotEquals(androidConfigId, jvmConfigId)
        assertNotEquals(androidArtifactId, jvmArtifactId)

        val androidConfigA = configuration(androidConfigId, androidResource, "android-profile-A")
        val jvmConfigA = configuration(jvmConfigId, jvmResource, "jvm-profile-A")
        val androidArtifactA = artifact(androidArtifactId, androidResource, "android-payload-A")
        val jvmArtifactA = artifact(jvmArtifactId, jvmResource, "jvm-payload-A")
        catalog.reconcilePackageRecords(
            listOf(androidConfigA, jvmConfigA),
            listOf(androidArtifactA, jvmArtifactA),
        )
        val oldAndroidConfigRef = androidConfigA.configurationRefForTest()
        val oldJvmConfigRef = jvmConfigA.configurationRefForTest()
        val oldAndroidArtifactRef = androidArtifactA.artifactRefForTest()
        val oldJvmArtifactRef = jvmArtifactA.artifactRefForTest()

        val androidConfigB = androidConfigA.copy(payloadDigest = dataSha256("android-profile-B".encodeToByteArray()))
        val androidArtifactB = androidArtifactA.copy(payloadDigest = dataSha256("android-payload-B".encodeToByteArray()))
        assertEquals(androidConfigId, packageResourceRecordId(androidIdentity, "main", "profile"))
        assertEquals(androidArtifactId, packageResourceRecordId(androidIdentity, "main", "payload"))
        catalog.reconcilePackageRecords(
            listOf(androidConfigB, jvmConfigA),
            listOf(androidArtifactB, jvmArtifactA),
        )

        val revisedAndroidConfig = catalog.configuration(androidConfigId)!!
        val unchangedJvmConfig = catalog.configuration(jvmConfigId)!!
        val revisedAndroidArtifact = catalog.artifact(androidArtifactId)!!
        val unchangedJvmArtifact = catalog.artifact(jvmArtifactId)!!
        assertEquals(2L, revisedAndroidConfig.revision)
        assertEquals(1L, unchangedJvmConfig.revision)
        assertEquals(androidArtifactB.payloadDigest, revisedAndroidArtifact.payloadDigest)
        assertEquals(jvmArtifactA.payloadDigest, unchangedJvmArtifact.payloadDigest)
        assertFailsWith<IllegalArgumentException> { revisedAndroidConfig.requireRunEligible(oldAndroidConfigRef) }
        assertFailsWith<IllegalArgumentException> { revisedAndroidArtifact.requireRunEligible(oldAndroidArtifactRef) }
        unchangedJvmConfig.requireRunEligible(oldJvmConfigRef)
        unchangedJvmArtifact.requireRunEligible(oldJvmArtifactRef)

        val restarted = newCatalog(root)
        val restartedAndroidConfig = restarted.configuration(androidConfigId)!!
        val restartedJvmConfig = restarted.configuration(jvmConfigId)!!
        val restartedAndroidArtifact = restarted.artifact(androidArtifactId)!!
        val restartedJvmArtifact = restarted.artifact(jvmArtifactId)!!
        assertEquals(2L, restartedAndroidConfig.revision)
        assertEquals(1L, restartedJvmConfig.revision)
        assertEquals(androidArtifactB.payloadDigest, restartedAndroidArtifact.payloadDigest)
        assertEquals(jvmArtifactA.payloadDigest, restartedJvmArtifact.payloadDigest)
        assertFailsWith<IllegalArgumentException> { restartedAndroidConfig.requireRunEligible(oldAndroidConfigRef) }
        assertFailsWith<IllegalArgumentException> {
            restartedAndroidArtifact.requireRunEligible(oldAndroidArtifactRef)
        }
        restartedJvmConfig.requireRunEligible(oldJvmConfigRef)
        restartedJvmArtifact.requireRunEligible(oldJvmArtifactRef)
    }

    @Test
    fun `package configuration and artifact revisions invalidate old refs across restart`() {
        val root = createTempDirectory("package-resource-revision")
        val catalog = newCatalog(root)
        val owner = StoredPluginIdentity("dev.fixture", "resources", 1, "ANDROID", "ARM64", 31)
        val resource = StoredResourceRef(owner, "main", "profile")
        val configA = StoredConfiguration(
            recordId = "pkg-profile",
            ownerGroupId = owner.groupId,
            ownerPluginId = owner.pluginId,
            typeLocalId = "profile",
            payloadDigest = dataSha256("profile-A".encodeToByteArray()),
            displayName = "profile",
            originKind = "package",
            originResource = resource,
        )
        val artifactA = StoredArtifact(
            artifactId = "pkg-payload",
            kind = "payload",
            payloadDigest = dataSha256("payload-A".encodeToByteArray()),
            displayName = "payload",
            mediaType = "application/octet-stream",
            originKind = "package",
            originResource = resource,
        )
        catalog.reconcilePackageRecords(listOf(configA), listOf(artifactA))
        val oldConfigurationRef = configA.configurationRefForTest()
        val oldArtifactRef = artifactA.artifactRefForTest()
        catalog.configuration(configA.recordId)!!.requireRunEligible(oldConfigurationRef)
        catalog.artifact(artifactA.artifactId)!!.requireRunEligible(oldArtifactRef)

        val configB = configA.copy(payloadDigest = dataSha256("profile-B".encodeToByteArray()))
        val artifactB = artifactA.copy(payloadDigest = dataSha256("payload-B".encodeToByteArray()))
        catalog.reconcilePackageRecords(listOf(configB), listOf(artifactB))

        val currentConfiguration = catalog.configuration(configA.recordId)!!
        val currentArtifact = catalog.artifact(artifactA.artifactId)!!
        assertEquals(2L, currentConfiguration.revision)
        assertEquals(configB.payloadDigest, currentConfiguration.payloadDigest)
        assertEquals(artifactB.payloadDigest, currentArtifact.payloadDigest)
        assertFailsWith<IllegalArgumentException> { currentConfiguration.requireRunEligible(oldConfigurationRef) }
        assertFailsWith<IllegalArgumentException> { currentArtifact.requireRunEligible(oldArtifactRef) }

        val restarted = newCatalog(root)
        val afterRestartConfiguration = restarted.configuration(configA.recordId)!!
        val afterRestartArtifact = restarted.artifact(artifactA.artifactId)!!
        assertEquals(2L, afterRestartConfiguration.revision)
        assertEquals(configB.payloadDigest, afterRestartConfiguration.payloadDigest)
        assertEquals(artifactB.payloadDigest, afterRestartArtifact.payloadDigest)
        assertFailsWith<IllegalArgumentException> {
            afterRestartConfiguration.requireRunEligible(oldConfigurationRef)
        }
        assertFailsWith<IllegalArgumentException> { afterRestartArtifact.requireRunEligible(oldArtifactRef) }
        afterRestartConfiguration.requireRunEligible(currentConfiguration.configurationRefForTest())
        afterRestartArtifact.requireRunEligible(currentArtifact.artifactRefForTest())
    }

    private fun newCatalog(root: java.nio.file.Path) = PluginDataCatalog(
        root,
        validateConfiguration = { require(it.originKind == "package") },
        validateArtifact = { require(it.originKind == "package") },
    )

    private fun StoredConfiguration.configurationRefForTest() = ConfigurationRef<Any>(
        ConfigurationRecordId(recordId),
        ConfigurationTypeId(PluginCoordinate(ownerGroupId, ownerPluginId), typeLocalId),
        payloadDigest,
        revision,
    )

    private fun StoredArtifact.artifactRefForTest() = ArtifactRef(artifactId, kind, payloadDigest)

    private fun configuration(id: String, resource: StoredResourceRef, bytes: String) = StoredConfiguration(
        recordId = id,
        ownerGroupId = resource.plugin.groupId,
        ownerPluginId = resource.plugin.pluginId,
        typeLocalId = "profile",
        payloadDigest = dataSha256(bytes.encodeToByteArray()),
        displayName = "profile",
        originKind = "package",
        originResource = resource,
    )

    private fun artifact(id: String, resource: StoredResourceRef, bytes: String) = StoredArtifact(
        artifactId = id,
        kind = "payload",
        payloadDigest = dataSha256(bytes.encodeToByteArray()),
        displayName = "payload",
        mediaType = "application/octet-stream",
        originKind = "package",
        originResource = resource,
    )

    private fun PluginIdentity.toStoredIdentityForTest() = StoredPluginIdentity(
        coordinate.groupId,
        coordinate.pluginId,
        versionCode,
        target.platform.name,
        target.architecture.name,
        target.minimumPlatformVersion,
    )
}
