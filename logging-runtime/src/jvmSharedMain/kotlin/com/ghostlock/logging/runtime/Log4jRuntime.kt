package com.ghostlock.logging.runtime

import java.util.Collections
import java.util.LinkedHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import org.apache.logging.log4j.Level
import org.apache.logging.log4j.ThreadContext
import org.apache.logging.log4j.core.LoggerContext
import org.apache.logging.log4j.core.LogEvent
import org.apache.logging.log4j.core.Appender
import org.apache.logging.log4j.core.appender.AsyncAppender
import org.apache.logging.log4j.core.appender.ConsoleAppender
import org.apache.logging.log4j.core.async.BlockingQueueFactory
import org.apache.logging.log4j.core.config.AppenderRef
import org.apache.logging.log4j.core.config.Configuration
import org.apache.logging.log4j.core.layout.PatternLayout
import org.apache.logging.log4j.message.Message

/** Immutable event values captured before logging admission. */
public class LogEventSnapshot(
    public val level: String,
    public val loggerName: String,
    public val message: String,
    fields: Map<String, String> = emptyMap(),
) {
    public val fields: Map<String, String> = Collections.unmodifiableMap(LinkedHashMap(fields))
}

/** Process-local Log4j2 entry point with finite admission and drain semantics. */
public object Log4jRuntime {
    private val lock = Object()
    @Volatile private var context: LoggerContext? = null
    private var accepting = false
    private var stopInProgress = false
    private var lastStopResult: Boolean? = null
    private var inFlight = 0

    /** Starts the fixed Log4j2 pipeline. */
    @JvmStatic
    public fun start() {
        startPipeline(null)
    }

    private fun startPipeline(testSinks: List<Appender>?) {
        synchronized(lock) {
            require(testSinks == null || (testSinks.isNotEmpty() && testSinks.map { it.name }.distinct().size == testSinks.size))
            if (context?.isStarted == true) {
                check(accepting) { "logging runtime is stopping" }
                return
            }
            check(!stopInProgress) { "logging runtime stop is in progress" }
            val loggerContext = LoggerContext("GhostLock")
            loggerContext.start()
            val runtimeConfiguration = createConfiguration(loggerContext.configuration, testSinks)
            loggerContext.configuration.appenders.values.toList().forEach { appender ->
                loggerContext.configuration.rootLogger.removeAppender(appender.name)
                appender.stop()
            }
            runtimeConfiguration.appenders.forEach(loggerContext.configuration::addAppender)
            runtimeConfiguration.sinks.forEach { it.startIfNeeded() }
            runtimeConfiguration.outputs.forEach { it.startIfNeeded() }
            runtimeConfiguration.sinkQueues.forEach { it.startIfNeeded() }
            runtimeConfiguration.central.startIfNeeded()
            loggerContext.configuration.rootLogger.level = Level.INFO
            loggerContext.configuration.rootLogger.addAppender(runtimeConfiguration.central, null, null)
            loggerContext.updateLoggers()
            context = loggerContext
            accepting = true
            lastStopResult = null
        }
    }

    internal fun startPipelineForTest(sinks: List<Appender>) {
        startPipeline(sinks)
    }

    internal fun resetForTest() {
        val previous = synchronized(lock) { context }
        previous?.stop(1, TimeUnit.SECONDS)
        synchronized(lock) {
            context = null
            accepting = false
            stopInProgress = false
            inFlight = 0
            lastStopResult = null
            lock.notifyAll()
        }
    }

    /** Returns true only when the event passes its logger level and enters the admitted prefix. */
    @JvmStatic
    public fun log(event: LogEventSnapshot): Boolean {
        val level = Level.getLevel(event.level.uppercase()) ?: return false
        val fields = try {
            event.fields.toMap()
        } catch (_: Throwable) {
            return false
        }
        try {
            start()
        } catch (_: Throwable) {
            return false
        }
        val (admittedContext, logger) = synchronized(lock) {
            if (!accepting) return false
            val active = context ?: return false
            val activeLogger = active.getLogger(event.loggerName)
            if (!activeLogger.isEnabled(level)) return false
            inFlight++
            active to activeLogger
        }
        try {
            val priorMap = ThreadContext.getImmutableContext()
            val priorStack = ThreadContext.getImmutableStack().asList()
            try {
                ThreadContext.clearAll()
                ThreadContext.putAll(fields)
                logger.log(level, event.message)
            } finally {
                ThreadContext.clearAll()
                ThreadContext.putAll(priorMap)
                ThreadContext.setStack(priorStack)
            }
            return true
        } catch (_: Throwable) {
            return false
        } finally {
            synchronized(lock) {
                inFlight--
                lock.notifyAll()
            }
        }
    }

    /**
     * Closes admission, waits for admitted logger calls, then waits for a FIFO marker at every
     * output appender, requests context shutdown, and reports the context's stopped state. This
     * does not claim that every underlying dispatcher thread was joined.
     */
    @JvmStatic
    public fun stop(timeout: Long, unit: TimeUnit): Boolean {
        require(timeout > 0) { "timeout must be finite and positive" }
        val budgetNanos = unit.toNanos(timeout)
        val startedAt = System.nanoTime()
        fun remainingNanos(): Long = (budgetNanos - (System.nanoTime() - startedAt)).coerceAtLeast(0L)
        fun awaitChange(): Boolean {
            val remaining = remainingNanos()
            if (remaining <= 0L) return false
            val millis = remaining / 1_000_000L
            val nanos = (remaining % 1_000_000L).toInt()
            return try {
                lock.wait(millis, nanos)
                remainingNanos() > 0L
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                false
            }
        }

        val active = synchronized(lock) {
            while (stopInProgress) if (!awaitChange()) return false
            val current = context ?: return lastStopResult ?: true
            accepting = false
            stopInProgress = true
            while (inFlight > 0) {
                if (!awaitChange()) {
                    stopInProgress = false
                    lock.notifyAll()
                    return false
                }
            }
            current
        }

        var markerCompleted = false
        var shutdownObserved = false
        var result = false
        try {
            val expected = active.configuration.appenders.values
                .filterIsInstance<DrainAwareAppender>()
                .map { it.name }
                .toSet()
            val token = DrainToken(expected)
            active.getLogger("ghostlock.logging.lifecycle").log(Level.INFO, token as Message)
            markerCompleted = token.await(remainingNanos())
            if (!markerCompleted) return false

            try {
                active.stop(remainingNanos(), TimeUnit.NANOSECONDS)
            } catch (_: Throwable) {
                // The observable lifecycle state below decides whether the runtime can be released.
            }
            shutdownObserved = active.isStopped && active.configuration.appenders.values.all { it.isStopped }
            val withinDeadline = remainingNanos() > 0L
            result = token.succeeded && shutdownObserved && withinDeadline
            return result
        } finally {
            synchronized(lock) {
                if (shutdownObserved) {
                    context = null
                    lastStopResult = result
                }
                stopInProgress = false
                lock.notifyAll()
            }
        }
    }

    private fun createConfiguration(configuration: Configuration, testSinks: List<Appender>?): RuntimeConfiguration {
        val layout = PatternLayout.newBuilder()
            .withPattern("%d{ISO8601} %-5level %logger - %message %X%n")
            .withConfiguration(configuration)
            .build()
        val sinks = testSinks ?: listOf(ConsoleAppender.newBuilder()
            .setName("HOST_CONSOLE")
            .setTarget(ConsoleAppender.Target.SYSTEM_OUT)
            .setFollow(true)
            .setLayout(layout)
            .build())
        val outputs = sinks.mapIndexed { index, sink ->
            val name = if (testSinks == null) "HOST_CONSOLE_DRAIN" else "${sink.name}_DRAIN_$index"
            DrainAwareAppender(name, sink)
        }
        val sinkQueues = outputs.mapIndexed { index, output ->
            val name = if (testSinks == null) "HOST_CONSOLE_QUEUE" else "${sinks[index].name}_QUEUE_$index"
            asyncAppender(configuration, name, listOf(output.name))
        }
        val central = asyncAppender(configuration, "CENTRAL_ASYNC", sinkQueues.map { it.name })
        return RuntimeConfiguration(sinks, outputs, sinkQueues, central)
    }

    private fun asyncAppender(configuration: Configuration, name: String, downstream: List<String>): AsyncAppender =
        AsyncAppender.newBuilder()
            .setName(name)
            .setConfiguration(configuration)
            .setAppenderRefs(downstream.map { AppenderRef.createAppenderRef(it, null, null) }.toTypedArray())
            .setBlocking(true)
            .setShutdownTimeout(10)
            .setBlockingQueueFactory(UnlimitedLinkedBlockingQueueFactory<LogEvent>())
            .build()
}

private data class RuntimeConfiguration(
    val sinks: List<Appender>,
    val outputs: List<DrainAwareAppender>,
    val sinkQueues: List<AsyncAppender>,
    val central: AsyncAppender,
) {
    val appenders: List<Appender> = sinks + outputs + sinkQueues + central
}

internal object Log4jRuntimeTestSupport {
    fun startWithSinks(sinks: List<Appender>) {
        Log4jRuntime.startPipelineForTest(sinks)
    }

    fun reset() {
        Log4jRuntime.resetForTest()
    }
}

private fun <T : org.apache.logging.log4j.core.Appender> T.startIfNeeded(): T {
    if (!isStarted) start()
    return this
}

internal class DrainToken(private val expected: Set<String>) : Message {
    private val completed = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val failed = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val completion = CountDownLatch(expected.size)

    fun acknowledge(appenderName: String) {
        if (appenderName in expected && completed.add(appenderName)) completion.countDown()
    }

    fun fail(appenderName: String) {
        if (appenderName in expected && completed.add(appenderName)) {
            failed.add(appenderName)
            completion.countDown()
        }
    }

    val succeeded: Boolean get() = failed.isEmpty() && completed.containsAll(expected)

    fun await(timeoutNanos: Long): Boolean {
        if (timeoutNanos <= 0L) return false
        return try {
            completion.await(timeoutNanos, TimeUnit.NANOSECONDS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }
    }

    override fun getFormattedMessage(): String = ""
    override fun getFormat(): String = ""
    override fun getParameters(): Array<Any> = emptyArray()
    override fun getThrowable(): Throwable? = null
}

internal class DrainAwareAppender(
    name: String,
    private val delegate: Appender,
) : org.apache.logging.log4j.core.appender.AbstractAppender(name, null, null, true, emptyArray()) {
    private val failed = AtomicBoolean(false)

    override fun append(event: LogEvent) {
        val token = event.message as? DrainToken
        if (token != null) {
            if (failed.get()) token.fail(name) else token.acknowledge(name)
            return
        }
        if (failed.get()) return
        try {
            delegate.append(event)
        } catch (_: Throwable) {
            failed.set(true)
        }
    }

    override fun start() {
        super.start()
    }

}

/** An unbounded non-transfer queue avoids AsyncAppender's caller-runs fallback on busy consumers. */
internal class UnlimitedLinkedBlockingQueueFactory<E> : BlockingQueueFactory<E> {
    override fun create(capacity: Int): java.util.concurrent.BlockingQueue<E> =
        java.util.concurrent.LinkedBlockingQueue()
}
