package org.lsposed.lsprivilege.data.logging

import android.content.ContentResolver
import android.net.Uri
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.lsposed.lsprivilege.core.log.RunIdentity
import org.lsposed.lsprivilege.core.log.RunSessionProjection
import org.lsposed.lsprivilege.core.log.RunLoggingRequest
import org.lsposed.lsprivilege.domain.run.LogOrigin
import org.lsposed.lsprivilege.domain.run.RunSessionState
import org.lsposed.lsprivilege.domain.settings.TerminalLogLevel
import org.lsposed.lsprivilege.logging.runtime.Log4jRuntime
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.apache.logging.log4j.Level
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** API 35 integration for same-event run-private and automatic MediaStore outputs. */
@RunWith(AndroidJUnit4::class)
class AndroidLogProductsIntegrationTest {
    @Test
    fun acceptedRunWritesLargeIdenticalPrivateAndMediaStoreStreams() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val resolver = context.contentResolver
        val runId = UUID.randomUUID().toString().replace("-", "")
        val generation = 1L
        val displayName = "lsprivilege-run-$runId-g$generation.log"
        val projection = RunSessionProjection()
        val products = AndroidLogProducts(context, projection)
        var stored: StoredDocument? = null
        var insertedUri: Uri? = null
        var stopped = false

        try {
            Log4jRuntime.start(products.appenders())
            val session = products.openRun(
                RunLoggingRequest(
                    identity = RunIdentity(runId, generation),
                    backendKey = "DIAGNOSE",
                    minimumLevel = TerminalLogLevel.Info,
                    showTimestamp = false,
                    automaticExport = true,
                    exportLocation = EXPORT_PATH,
                ),
                RunSessionState(backendKey = "DIAGNOSE", backendLabel = "Diagnostic"),
            )
            val logger = Log4jRuntime.getLogger("lsprivilege.runhost.native")
            repeat(INPUT_RECORD_COUNT) { index ->
                session.withContext(LogOrigin.Native.wireValue) {
                    logger.log(Level.INFO, messageFor(index))
                }
            }
            session.close()
            val prefix = requireNotNull(
                withTimeoutOrNull(WAIT_TIMEOUT_MS) { products.privatePrefix(session) },
            ) { "run-private prefix barrier timed out" }
            val privateBytes = File(prefix.file.absolutePath).readBytes().copyOf(prefix.byteLength.toInt())
            assertTrue(privateBytes.size > 10 * 1024 * 1024)
            val uiDrained = withTimeoutOrNull(WAIT_TIMEOUT_MS) {
                while (projection.state.value.entries.size < INPUT_RECORD_COUNT) delay(POLL_INTERVAL_MS)
                true
            }
            assertTrue("UI projection did not drain the accepted run events", uiDrained == true)

            val mediaCompletion = requireNotNull(
                withTimeoutOrNull(WAIT_TIMEOUT_MS) { products.awaitMediaStoreCompletion(session) },
            ) { "MediaStore appender did not complete or report failure" }
            val mediaOutput = mediaCompletion as? MediaStoreOutputCompletion.Completed
                ?: error("MediaStore appender failed: ${(mediaCompletion as MediaStoreOutputCompletion.Failed).reason}")
            insertedUri = mediaOutput.uri
            assertEquals(privateBytes.size.toLong(), mediaOutput.byteLength)
            assertTrue(Log4jRuntime.stop(30, TimeUnit.SECONDS))
            stopped = true
            stored = requireNotNull(readDocument(resolver, mediaOutput.uri)) {
                "MediaStore completed URI is not queryable"
            }

            val completed = requireNotNull(stored)
            assertArrayEquals(privateBytes, completed.bytes)
            val lines = privateBytes.toString(Charsets.UTF_8).lineSequence().filter(String::isNotEmpty).toList()
            assertEquals(INPUT_RECORD_COUNT, lines.size)
            assertTrue(lines.first().endsWith(messageFor(0)))
            assertTrue(lines.last().endsWith(messageFor(INPUT_RECORD_COUNT - 1)))
            assertEquals(1, resolver.delete(completed.uri, null, null))
            stored = null
        } finally {
            stored?.let { resolver.delete(it.uri, null, null) }
            insertedUri?.let { resolver.delete(it, null, null) }
            deleteRowsByDisplayName(resolver, displayName)
            if (!stopped) Log4jRuntime.stop(5, TimeUnit.SECONDS)
        }
    }

    private fun messageFor(index: Int): String =
        "bulk-${index.toString().padStart(5, '0')}-".padEnd(640, 'x')

    private fun readDocument(resolver: ContentResolver, uri: Uri): StoredDocument? =
        resolver.query(
            uri,
            arrayOf(MediaStore.MediaColumns.IS_PENDING),
            null,
            null,
            null,
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            if (cursor.getInt(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.IS_PENDING)) != 0) return@use null
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return@use null
            StoredDocument(uri, bytes)
        }

    private fun deleteRowsByDisplayName(resolver: ContentResolver, displayName: String) {
        resolver.delete(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            "${MediaStore.MediaColumns.DISPLAY_NAME} = ?",
            arrayOf(displayName),
        )
    }

    private data class StoredDocument(val uri: Uri, val bytes: ByteArray)

    private companion object {
        const val INPUT_RECORD_COUNT = 16_384
        const val EXPORT_PATH = "Download/lsprivilege-log"
        const val WAIT_TIMEOUT_MS = 60_000L
        const val POLL_INTERVAL_MS = 50L
    }
}
