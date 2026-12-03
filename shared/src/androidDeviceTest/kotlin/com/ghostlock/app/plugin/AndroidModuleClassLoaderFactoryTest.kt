package com.ghostlock.app.plugin

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ghostlock.plugin.api.v2.PluginContext
import com.ghostlock.plugin.host.v2.AndroidModuleClassLoaderFactory
import com.ghostlock.plugin.host.v2.ModuleCodeSource
import com.ghostlock.plugin.host.v2.RuntimeModuleId
import java.nio.file.Path
import java.lang.reflect.Proxy
import java.util.Collections
import org.apache.logging.log4j.Level
import org.apache.logging.log4j.Logger
import org.apache.logging.log4j.core.LogEvent
import org.apache.logging.log4j.core.LoggerContext
import org.apache.logging.log4j.core.appender.AbstractAppender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidModuleClassLoaderFactoryTest {
    @Test
    fun loadsClassFromTestApkWithAnIndependentDexClassLoader() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val testApk = Path.of(instrumentation.context.applicationInfo.sourceDir)
        val optimizedDirectory = instrumentation.targetContext.cacheDir.resolve("h2-dex").toPath()
        val loader = AndroidModuleClassLoaderFactory(optimizedDirectory).open(
            source = ModuleCodeSource(RuntimeModuleId("dev.ghostlock.h2.avd", "main"), listOf(testApk)),
            dependencies = emptyList(),
            platformLoader = requireNotNull(PluginContext::class.java.classLoader),
        )

        loader.use {
            val loaded = it.classLoader.loadClass(DexFixture::class.java.name)
            assertNotSame(DexFixture::class.java, loaded)
            assertSame(Logger::class.java, it.classLoader.loadClass(Logger::class.java.name))
            val instance = loaded.getDeclaredConstructor().newInstance()
            assertEquals("avd", loaded.getMethod("value").invoke(instance))
        }
    }

    @Test
    fun isolatedPluginContextLoggerUsesSharedApiAndConfiguredAppenderOnce() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val testApk = Path.of(instrumentation.context.applicationInfo.sourceDir)
        val optimizedDirectory = instrumentation.targetContext.cacheDir.resolve("h2-logger-dex").toPath()
        val loader = AndroidModuleClassLoaderFactory(optimizedDirectory).open(
            source = ModuleCodeSource(RuntimeModuleId("dev.ghostlock.logger.avd", "main"), listOf(testApk)),
            dependencies = emptyList(),
            platformLoader = requireNotNull(PluginContext::class.java.classLoader),
        )
        val events = Collections.synchronizedList(mutableListOf<LogEvent>())
        val context = LoggerContext("android-isolated-plugin-logger-test")
        val appender = CapturingAppender(events)
        try {
            context.configuration.appenders.values.toList().forEach { current ->
                context.configuration.rootLogger.removeAppender(current.name)
                current.stop()
            }
            appender.start()
            context.configuration.addAppender(appender)
            context.configuration.rootLogger.level = Level.ALL
            context.configuration.rootLogger.addAppender(appender, null, null)
            context.updateLoggers()
            val pluginContext = Proxy.newProxyInstance(
                PluginContext::class.java.classLoader,
                arrayOf(PluginContext::class.java),
            ) { _, method, arguments ->
                when (method.name) {
                    "logger" -> context.getLogger(arguments?.single() as String)
                    else -> error("unexpected PluginContext call ${method.name}")
                }
            } as PluginContext
            loader.use {
                val fixture = it.classLoader.loadClass(DexPluginLoggerFixture::class.java.name)
                assertNotSame(DexPluginLoggerFixture::class.java, fixture)
                assertSame(Logger::class.java, it.classLoader.loadClass(Logger::class.java.name))
                fixture.getDeclaredConstructor().newInstance().let { instance ->
                    fixture.getMethod("emit", PluginContext::class.java).invoke(instance, pluginContext)
                }
            }
            assertTrue(events.singleOrNull()?.message?.formattedMessage == "ANDROID_PLUGIN_CONTEXT_LOGGER")
        } finally {
            context.stop()
            loader.close()
        }
    }
}

class DexFixture {
    fun value(): String = "avd"
}

class DexPluginLoggerFixture {
    fun emit(context: PluginContext) {
        context.logger("dev.ghostlock.android.fixture").info("ANDROID_PLUGIN_CONTEXT_LOGGER")
    }
}

private class CapturingAppender(
    private val events: MutableList<LogEvent>,
) : AbstractAppender("android-isolated-plugin-capture", null, null, true, emptyArray()) {
    override fun append(event: LogEvent) {
        events += event.toImmutable()
    }
}
