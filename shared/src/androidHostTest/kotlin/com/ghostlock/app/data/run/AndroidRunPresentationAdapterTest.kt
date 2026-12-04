package com.ghostlock.app.data.run

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.ghostlock.shared.R
import com.ghostlock.app.core.log.RunIdentity
import com.ghostlock.app.core.log.RunSessionProjection
import com.ghostlock.app.data.logging.AndroidLogProducts
import com.ghostlock.app.core.log.RunLoggingRequest
import com.ghostlock.app.domain.run.LogOrigin
import com.ghostlock.app.domain.run.RunSessionState
import com.ghostlock.app.domain.settings.TerminalLogLevel
import com.ghostlock.logging.runtime.Log4jRuntime
import java.io.File
import java.util.UUID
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

/** Android share, chooser failure, font confinement, and localized abort-text tests. */
@RunWith(RobolectricTestRunner::class)
class AndroidRunPresentationAdapterTest {
    @Test
    fun noPrefixShareCreatesGreetingDocument() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        clearShareFiles(context)
        val products = AndroidLogProducts(context, RunSessionProjection())
        val adapter = adapter(context, products) { }

        assertTrue(adapter.shareTerminal("Share terminal"))
        val created = shareFiles(context).single()
        assertEquals("GhostLock terminal\nwaiting for execution\n", created.readText())
    }

    @Test
    fun shareCopiesStablePrivateRunPrefixOnly() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        clearShareFiles(context)
        val products = AndroidLogProducts(context, RunSessionProjection())
        val runId = UUID.randomUUID().toString()
        val session = try {
            Log4jRuntime.start(products.appenders())
            products.openRun(
                RunLoggingRequest(
                    RunIdentity(runId, 1L), "DIAGNOSE", TerminalLogLevel.Info,
                    false, false, "Download/ghostlock-log",
                ),
                RunSessionState(backendKey = "DIAGNOSE", backendLabel = "Diagnose"),
            ).also { run ->
                run.withContext(LogOrigin.Kotlin.wireValue) {
                    Log4jRuntime.getLogger("ghostlock.run.execution").log(Level.INFO, "first-complete-line")
                }
                run.close()
            }
        } catch (failure: Throwable) {
            Log4jRuntime.stop(5, TimeUnit.SECONDS)
            throw failure
        }
        try {
            val adapter = adapter(context, products) { }
            assertTrue(adapter.shareTerminal("Share prefix"))
            val created = shareFiles(context).single()
            assertEquals("INFO ghostlock.run.execution - first-complete-line\n", created.readText())
        } finally {
            Log4jRuntime.stop(5, TimeUnit.SECONDS)
        }
    }

    @Test
    fun chooserFailureReturnsFalseAndFontResolutionIsConfined() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val adapter = adapter(context, AndroidLogProducts(context)) { error("chooser") }
        val font = File(context.filesDir, "fonts/test.ttf")
        assertTrue(font.parentFile?.mkdirs() == true || font.parentFile?.isDirectory == true)
        font.writeText("font")

        assertFalse(adapter.shareTerminal("Share"))
        assertEquals(font.canonicalPath, adapter.resolveTerminalFont("fonts/test.ttf"))
        assertEquals(null, adapter.resolveTerminalFont(font.absolutePath))
        assertEquals(null, adapter.resolveTerminalFont("../outside.ttf"))
        assertEquals(null, adapter.resolveTerminalFont("fonts/missing.ttf"))
        assertEquals(context.getString(R.string.run_abort_disabled), adapter.abortDisabledMessage())
    }

    private fun shareFiles(context: Context): List<File> =
        File(context.cacheDir, "logs").listFiles().orEmpty().toList()

    private fun clearShareFiles(context: Context) {
        File(context.cacheDir, "logs").deleteRecursively()
    }

    private fun adapter(context: Context, products: AndroidLogProducts, launch: (Intent) -> Unit) =
        AndroidRunPresentationAdapter(
            context = context,
            logProducts = products,
            uriProvider = { _, file -> Uri.parse("content://ghostlock.test/" + file.name) },
            intentLauncher = { _, intent -> launch(intent) },
        )
}
