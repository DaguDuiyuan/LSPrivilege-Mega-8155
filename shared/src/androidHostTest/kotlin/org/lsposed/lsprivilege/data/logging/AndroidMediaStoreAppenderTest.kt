package org.lsposed.lsprivilege.data.logging

import android.content.Context
import android.net.Uri
import org.lsposed.lsprivilege.core.log.RunIdentity
import org.lsposed.lsprivilege.core.log.RunLoggingRequest
import org.lsposed.lsprivilege.core.log.RunSessionProjection
import org.lsposed.lsprivilege.domain.run.LogOrigin
import org.lsposed.lsprivilege.domain.run.RunSessionState
import org.lsposed.lsprivilege.domain.settings.TerminalLogLevel
import org.lsposed.lsprivilege.logging.runtime.Log4jRuntime
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.apache.logging.log4j.Level
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Output-worker completion, pending-row publication, and orphan cleanup behavior. */
@RunWith(RobolectricTestRunner::class)
class AndroidMediaStoreAppenderTest {
    @Test
    fun completedMediaHandleSurvivesRegistrationOfANewerRun() = runBlocking {
        val registry = RunLogOutputRegistry()
        val firstIdentity = RunIdentity("first-run", 1L)
        val secondIdentity = RunIdentity("second-run", 2L)
        val firstHandle = requireNotNull(registry.register(config(firstIdentity)))
        val expected = MediaStoreOutputCompletion.Completed(Uri.parse("content://media/first"), 12L)
        registry.completeMedia(firstIdentity, expected)

        registry.register(config(secondIdentity))

        assertEquals(expected, firstHandle.await())
    }

    @Test
    fun closesStreamBeforePublishingPendingRowAndReportsCompletion() = runBlocking {
        val gateway = FakeMediaStoreGateway(openStream = true)
        val completion = execute(gateway)

        val result = completion as MediaStoreOutputCompletion.Completed
        assertEquals(gateway.uri, result.uri)
        assertEquals(gateway.bytes.size().toLong(), result.byteLength)
        assertTrue(gateway.streamClosed)
        assertTrue(gateway.published)
        assertFalse(gateway.pending)
        assertFalse(gateway.deleted)
    }

    @Test
    fun deletesInsertedPendingRowWhenOpeningItsStreamFails() = runBlocking {
        val gateway = FakeMediaStoreGateway(openStream = false)
        val completion = execute(gateway)

        assertTrue(completion is MediaStoreOutputCompletion.Failed)
        assertTrue(gateway.deleted)
        assertFalse(gateway.published)
    }

    private suspend fun execute(gateway: FakeMediaStoreGateway): MediaStoreOutputCompletion {
        val context = RuntimeEnvironment.getApplication()
        val products = AndroidLogProducts(context.applicationContext, RunSessionProjection(), gateway)
        Log4jRuntime.start(products.appenders())
        var stopped = false
        try {
            val session = products.openRun(
                RunLoggingRequest(
                    identity = RunIdentity("host-test-run", System.nanoTime().coerceAtLeast(1L)),
                    backendKey = "DIAGNOSE",
                    minimumLevel = TerminalLogLevel.Info,
                    showTimestamp = false,
                    automaticExport = true,
                    exportLocation = "Download/lsprivilege-log",
                ),
                RunSessionState(backendKey = "DIAGNOSE", backendLabel = "Diagnostic"),
            )
            session.withContext(LogOrigin.Kotlin.wireValue) {
                Log4jRuntime.getLogger("lsprivilege.run.execution").log(Level.INFO, "one-event")
            }
            session.close()
            val completion = requireNotNull(products.awaitMediaStoreCompletion(session))
            assertTrue(Log4jRuntime.stop(5, TimeUnit.SECONDS))
            stopped = true
            return completion
        } finally {
            if (!stopped) Log4jRuntime.stop(5, TimeUnit.SECONDS)
        }
    }

    private fun config(identity: RunIdentity) = RunLogOutputConfig(
        identity = identity,
        backendKey = "DIAGNOSE",
        minimumLevel = TerminalLogLevel.Info,
        showTimestamp = false,
        automaticExport = true,
        exportLocation = "Download/lsprivilege-log",
    )

    private class FakeMediaStoreGateway(private val openStream: Boolean) : MediaStoreGateway {
        val uri: Uri = Uri.parse("content://media/external/downloads/71")
        val bytes = ByteArrayOutputStream()
        var pending = false
            private set
        var deleted = false
            private set
        var published = false
            private set
        var streamClosed = false
            private set

        override fun insert(displayName: String, relativePath: String): Uri {
            assertEquals("Download/lsprivilege-log", relativePath)
            pending = true
            return uri
        }

        override fun openOutput(uri: Uri): OutputStream? {
            assertEquals(this.uri, uri)
            if (!openStream) return null
            return object : OutputStream() {
                override fun write(value: Int) = bytes.write(value)
                override fun write(data: ByteArray, offset: Int, length: Int) = bytes.write(data, offset, length)
                override fun close() { streamClosed = true }
            }
        }

        override fun publish(uri: Uri): Int {
            check(streamClosed) { "row published before stream close" }
            pending = false
            published = true
            return 1
        }

        override fun delete(uri: Uri): Int {
            deleted = true
            pending = false
            return 1
        }
    }
}
