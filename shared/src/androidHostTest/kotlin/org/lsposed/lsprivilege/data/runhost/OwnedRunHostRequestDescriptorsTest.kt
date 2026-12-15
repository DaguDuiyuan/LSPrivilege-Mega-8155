package org.lsposed.lsprivilege.data.runhost

import android.os.ParcelFileDescriptor
import org.lsposed.lsprivilege.core.runhost.RunHostArtifactKind
import org.lsposed.lsprivilege.core.runhost.RunHostArtifactRequest
import org.lsposed.lsprivilege.data.run.OpenedRunInputArtifact
import java.nio.file.Files
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Internal descriptor transfers stay testable in the shared owner module. */
@RunWith(RobolectricTestRunner::class)
class OwnedRunHostRequestDescriptorsTest {
    @Test
    fun transfersEachDescriptorOnceAndClosesOnlyUntransferredOwnership() {
        val source = Files.writeString(Files.createTempFile("owned-request", ".bin"), "data")
        val plugin = ParcelFileDescriptor.open(source.toFile(), ParcelFileDescriptor.MODE_READ_ONLY)
        val artifact = ParcelFileDescriptor.open(source.toFile(), ParcelFileDescriptor.MODE_READ_ONLY)
        val model = RunHostArtifactRequest("profile", RunHostArtifactKind.PROFILE, 4L, "0".repeat(64))
        val holder = OwnedRunHostRequestDescriptors(
            plugin,
            listOf(OpenedRunInputArtifact(model, artifact)),
        )

        val movedArtifacts = holder.takeArtifacts()
        val movedPlugin = holder.takePluginArchive()
        holder.close()

        assertTrue(movedArtifacts.single().descriptor.fileDescriptor.valid())
        assertTrue(movedPlugin.fileDescriptor.valid())
        assertThrows(IllegalStateException::class.java) { holder.takeArtifacts() }
        assertThrows(IllegalStateException::class.java) { holder.takePluginArchive() }
        movedArtifacts.single().descriptor.close()
        movedPlugin.close()
        assertFalse(artifact.fileDescriptor.valid())
        assertFalse(plugin.fileDescriptor.valid())
    }

    @Test
    fun closeIsIdempotentAndClosesUntransferredDescriptors() {
        val source = Files.writeString(Files.createTempFile("owned-request-close", ".bin"), "data")
        val plugin = ParcelFileDescriptor.open(source.toFile(), ParcelFileDescriptor.MODE_READ_ONLY)
        val artifact = ParcelFileDescriptor.open(source.toFile(), ParcelFileDescriptor.MODE_READ_ONLY)
        val model = RunHostArtifactRequest("profile", RunHostArtifactKind.PROFILE, 4L, "0".repeat(64))
        val holder = OwnedRunHostRequestDescriptors(
            plugin,
            listOf(OpenedRunInputArtifact(model, artifact)),
        )

        holder.close()
        holder.close()

        assertFalse(plugin.fileDescriptor.valid())
        assertFalse(artifact.fileDescriptor.valid())
    }
}
