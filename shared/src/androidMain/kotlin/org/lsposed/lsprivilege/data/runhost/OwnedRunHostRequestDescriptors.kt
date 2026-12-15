package org.lsposed.lsprivilege.data.runhost

import android.os.ParcelFileDescriptor
import org.lsposed.lsprivilege.data.run.OpenedRunInputArtifact

/** RunHost-owned descriptor batch. Untransferred descriptors close in reverse acquisition order. */
class OwnedRunHostRequestDescriptors(
    pluginArchive: ParcelFileDescriptor,
    artifacts: List<OpenedRunInputArtifact>,
) : AutoCloseable {
    private var pluginArchive: ParcelFileDescriptor? = pluginArchive
    private var artifacts: List<OpenedRunInputArtifact>? = artifacts.toList()

    /** Transfers the archive descriptor exactly once to the plugin loader. */
    @Synchronized
    internal fun takePluginArchive(): ParcelFileDescriptor =
        checkNotNull(pluginArchive) { "plugin archive descriptor was already transferred or closed" }
            .also { pluginArchive = null }

    /** Transfers ordinary descriptors exactly once to the staging adapter. */
    @Synchronized
    internal fun takeArtifacts(): List<OpenedRunInputArtifact> =
        checkNotNull(artifacts) { "artifact descriptors were already transferred or closed" }
            .also { artifacts = null }

    /** Closes descriptors that have not already moved to their single consumer. */
    @Synchronized
    override fun close() {
        val remainingArtifacts = artifacts
        artifacts = null
        remainingArtifacts.orEmpty().asReversed().forEach { artifact ->
            runCatching { artifact.descriptor.close() }
        }
        val remainingPlugin = pluginArchive
        pluginArchive = null
        runCatching { remainingPlugin?.close() }
    }
}
