package org.lsposed.lsprivilege.logging.runtime

import java.util.concurrent.TimeUnit
import org.apache.logging.log4j.Logger
import org.apache.logging.log4j.Level
import org.apache.logging.log4j.core.Appender
import org.apache.logging.log4j.core.LoggerContext

/** A process-local Log4j2 context that never replaces the App product context. */
public class IsolatedLog4jContext private constructor(
    private val context: LoggerContext,
    private val appenders: List<Appender>,
) : AutoCloseable {
    @Volatile private var accepting: Boolean = true

    public fun logger(name: String): Logger {
        require(name.isNotBlank()) { "logger name must not be blank" }
        check(accepting && context.isStarted) { "isolated logging context is closed" }
        return context.getLogger(name)
    }

    /** Stops accepting logger acquisition, then drains and closes this private context. */
    public fun close(timeout: Long, unit: TimeUnit): Boolean {
        require(timeout > 0) { "timeout must be positive" }
        accepting = false
        val stopped = runCatching { context.stop(timeout, unit) }.getOrDefault(false)
        return stopped && context.isStopped && appenders.all(Appender::isStopped)
    }

    override fun close() {
        close(10, TimeUnit.SECONDS)
    }

    public companion object {
        /** Creates an independent LoggerContext and installs only the supplied process sinks. */
        @JvmStatic
        public fun start(contextName: String, appenders: List<Appender>): IsolatedLog4jContext {
            require(contextName.isNotBlank()) { "context name must not be blank" }
            require(appenders.isNotEmpty()) { "at least one appender is required" }
            require(appenders.map(Appender::getName).distinct().size == appenders.size) {
                "appender names must be unique"
            }
            val context = LoggerContext(contextName)
            try {
                context.start()
                val configuration = context.configuration
                configuration.appenders.values.toList().forEach { current ->
                    configuration.rootLogger.removeAppender(current.name)
                    current.stop()
                }
                appenders.forEach { appender ->
                    if (!appender.isStarted) appender.start()
                    configuration.addAppender(appender)
                    configuration.rootLogger.addAppender(appender, Level.ALL, null)
                }
                configuration.rootLogger.level = Level.ALL
                context.updateLoggers()
                return IsolatedLog4jContext(context, appenders.toList())
            } catch (failure: Throwable) {
                runCatching { context.stop(1, TimeUnit.SECONDS) }
                appenders.filter(Appender::isStarted).forEach { runCatching { it.stop() } }
                throw failure
            }
        }
    }
}
