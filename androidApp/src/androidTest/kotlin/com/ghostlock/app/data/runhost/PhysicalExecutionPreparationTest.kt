package com.ghostlock.app.data.runhost

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ghostlock.app.core.runhost.RunHostCode
import com.ghostlock.app.run.IRunHost
import com.ghostlock.app.run.RunExecutionInputParcel
import com.ghostlock.app.run.RunExecutionPreparation
import com.ghostlock.app.runhost.appuid.AppUidRunHostService
import com.ghostlock.plugin.core.v2.PluginMetadataCodecV2
import java.nio.file.Files
import java.security.MessageDigest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhysicalExecutionPreparationTest {
    @Test
    fun appUidBinderCommitsPhysicalWorkspaceAndCloseDestroysItWithoutExecutingPlugin() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val runId = "7".repeat(32)
        val generation = 5L
        val manifest = """
            {"format":{"major":2,"minor":0},"plugin":{"id":"dev.ghostlock.preparefixture","versionCode":1,"versionName":"1"},
             "target":{"platform":"ANDROID","architecture":"ARM64","minimumPlatformVersion":31},"hostApi":{"major":2,"minMinor":0},"files":[],
             "main":{"id":"main","loading":"REQUIRED","dependencies":[],"codeRoots":[],"extensionPoints":[],"extensions":[],"services":[],"stateComponents":[],"nativeLibraries":[],"resources":[],"i18n":[]},"content":[]}
        """.trimIndent()
        val admitted = PluginMetadataCodecV2.admitManifestClosure(manifest, setOf("main")) { _, _ -> null }
        val root = PluginMetadataCodecV2.exactPackageObject(admitted.manifest).semanticContentRoot
        val manifestBytes = manifest.encodeToByteArray()
        val digest = sha256(manifestBytes)
        val manifestFileId = "dev.ghostlock.preparefixture:1:$root:manifest.json"
        val descriptor = """
            {"format":2,"hostApiMajor":2,"hostApiMinor":0,"kind":"CONSUMER_ROOT","executionDomain":"HOST","locale":"en",
             "modules":[{"pluginId":"dev.ghostlock.preparefixture","moduleId":"main","semanticContentRoot":"$root"}],
             "files":[{"id":"$manifestFileId","pluginId":"dev.ghostlock.preparefixture","relativePath":"manifest.json","role":"MANIFEST","size":${manifestBytes.size},"sha256":"$digest"}],
             "configurations":[],"artifacts":[]}
        """.trimIndent().encodeToByteArray()
        val source = Files.write(context.cacheDir.toPath().resolve("physical-$runId.json"), manifestBytes)
        val workspace = context.noBackupFilesDir.toPath().resolve("plugin-run-v2/sessions/$runId")
        workspace.toFile().deleteRecursively()

        val connected = CompletableDeferred<IRunHost>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, service: IBinder) {
                connected.complete(IRunHost.Stub.asInterface(service))
            }
            override fun onServiceDisconnected(name: ComponentName) = Unit
        }
        assertTrue(context.bindService(Intent(context, AppUidRunHostService::class.java), connection, Context.BIND_AUTO_CREATE))
        try {
            val host = withTimeout(10_000L) { connected.await() }
            ParcelFileDescriptor.open(source.toFile(), ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                val request = RunExecutionPreparation().also { preparation ->
                    preparation.runId = runId
                    preparation.generation = generation
                    preparation.descriptor = descriptor
                    preparation.inputs = listOf(RunExecutionInputParcel().also { input ->
                        input.fileId = manifestFileId
                        input.byteCount = manifestBytes.size.toLong()
                        input.sha256 = digest
                        input.fd = fd
                    })
                }
                assertEquals(RunHostCode.OK.wireValue, host.prepareExecution(request))
            }
            assertTrue(Files.isRegularFile(workspace.resolve("plugins/dev.ghostlock.preparefixture/1-android-arm64-31/manifest.json")))
            assertEquals(RunHostCode.OK.wireValue, host.requestClose(runId, generation))
            assertFalse(Files.exists(workspace))
            host.destroy()
        } finally {
            runCatching { context.unbindService(connection) }
            Files.deleteIfExists(source)
            workspace.toFile().deleteRecursively()
        }
    }

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { "%02x".format(it) }
}
