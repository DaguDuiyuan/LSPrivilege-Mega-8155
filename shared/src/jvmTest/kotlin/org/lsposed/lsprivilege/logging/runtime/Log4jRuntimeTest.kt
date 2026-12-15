package org.lsposed.lsprivilege.logging.runtime

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import org.junit.After
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.apache.logging.log4j.ThreadContext
import org.apache.logging.log4j.core.LogEvent
import org.apache.logging.log4j.core.LoggerContext
import org.apache.logging.log4j.core.appender.AbstractAppender
import org.apache.logging.log4j.core.appender.AsyncAppender

class Log4jRuntimeTest {
    @After
    fun resetRuntime() {
        Log4jRuntimeTestSupport.reset()
    }

    @Test
    fun `host native logger is returned from the configured context and delivered once`() {
        val messages = java.util.Collections.synchronizedList(mutableListOf<String>())
        val sink = RecordingAppender("native-logger-sink") { messages += it.message.formattedMessage }
        Log4jRuntime.start(listOf(sink))
        val logger = Log4jRuntime.getLogger("lsprivilege.host.component")
        assertSame(logger, runtimeContext().getLogger("lsprivilege.host.component"))

        logger.info("native-event")
        assertTrue(Log4jRuntime.stop(3, TimeUnit.SECONDS))
        assertEquals(listOf("native-event"), messages)
    }

    @Test
    fun `logger retained from a stopped context does not enter a restarted context`() {
        val previousMessages = java.util.Collections.synchronizedList(mutableListOf<String>())
        val nextMessages = java.util.Collections.synchronizedList(mutableListOf<String>())
        val previous = RecordingAppender("previous-context-sink") { previousMessages += it.message.formattedMessage }
        Log4jRuntimeTestSupport.startWithSinks(listOf(previous))
        val retained = Log4jRuntime.getLogger("lsprivilege.host.retained")
        retained.info("before-stop")
        assertTrue(Log4jRuntime.stop(3, TimeUnit.SECONDS))

        val next = RecordingAppender("next-context-sink") { nextMessages += it.message.formattedMessage }
        Log4jRuntimeTestSupport.startWithSinks(listOf(next))
        retained.info("stale-context")
        Log4jRuntime.getLogger("lsprivilege.host.current").info("current-context")
        assertTrue(Log4jRuntime.stop(3, TimeUnit.SECONDS))

        assertEquals(listOf("before-stop"), previousMessages)
        assertEquals(listOf("current-context"), nextMessages)
    }

    @Test
    fun `runtime logger keeps slow sink isolated from healthy sibling`() {
        val slowEntered = CountDownLatch(1)
        val releaseSlow = CountDownLatch(1)
        val fastDone = CountDownLatch(1)
        val slow = RecordingAppender("slow") {
            slowEntered.countDown()
            releaseSlow.await(5, TimeUnit.SECONDS)
        }
        val fast = RecordingAppender("fast") { fastDone.countDown() }
        Log4jRuntimeTestSupport.startWithSinks(listOf(slow, fast))
        val context = runtimeContext()
        val central = assertNotNull(context.configuration.getAppender<AsyncAppender>("CENTRAL_ASYNC"))
        assertEquals(listOf("slow_QUEUE_0", "fast_QUEUE_1"), central.appenders.map { it.name })
        val queues = listOf("slow_QUEUE_0", "fast_QUEUE_1").map {
            assertNotNull(context.configuration.getAppender<AsyncAppender>(it))
        }
        val workers = (listOf(central) + queues).map(::dispatcherThread)
        assertTrue(queues.all { queueType(it) == java.util.concurrent.LinkedBlockingQueue::class.java })
        assertTrue(queues.all { queue(it).remainingCapacity() == Int.MAX_VALUE })
        Log4jRuntime.getLogger("isolation-test").info("one")

        assertTrue(slowEntered.await(2, TimeUnit.SECONDS))
        assertTrue(fastDone.await(2, TimeUnit.SECONDS))
        assertFalse(Log4jRuntime.stop(150, TimeUnit.MILLISECONDS))
        releaseSlow.countDown()
        assertTrue(Log4jRuntime.stop(3, TimeUnit.SECONDS))
        assertTrue(context.isStopped)
        assertTrue(central.isStopped)
        assertTrue(queues.all { it.isStopped })
        assertTrue(workers.none { it.isAlive })
        assertTrue(slow.isStopped && fast.isStopped)
    }

    @Test
    fun `runtime sink failure does not stop sibling and makes drain fail`() {
        val attempts = java.util.concurrent.atomic.AtomicInteger()
        val healthyMessages = java.util.Collections.synchronizedList(mutableListOf<String>())
        val healthyDone = CountDownLatch(2)
        val healthy = RecordingAppender("healthy") {
            healthyMessages += it.message.formattedMessage
            healthyDone.countDown()
        }
        val countedFailure = RecordingAppender("failing-counted") {
            attempts.incrementAndGet()
            error("sink failure")
        }
        Log4jRuntimeTestSupport.startWithSinks(listOf(countedFailure, healthy))
        val context = runtimeContext()
        val workers = context.configuration.appenders.values.filterIsInstance<AsyncAppender>()
            .map(::dispatcherThread)
        val failureLogger = Log4jRuntime.getLogger("failure-test")
        repeat(2) { failureLogger.info("event-$it") }
        assertTrue(healthyDone.await(2, TimeUnit.SECONDS))
        assertFalse(Log4jRuntime.stop(3, TimeUnit.SECONDS))
        assertEquals(listOf("event-0", "event-1"), healthyMessages)
        assertEquals(1, attempts.get())
        assertTrue(context.isStopped)
        assertTrue(workers.none { it.isAlive })
        assertTrue(countedFailure.isStopped && healthy.isStopped)
        assertFalse(runtimeHasContext())
    }

    @Test
    fun `stop drains accepted events and timeout is finite`() {
        val received = java.util.Collections.synchronizedList(mutableListOf<String>())
        val delivered = CountDownLatch(12)
        val sink = RecordingAppender("runtime-stop-sink") {
            received += it.message.formattedMessage
            delivered.countDown()
        }
        Log4jRuntimeTestSupport.startWithSinks(listOf(sink))
        val context = runtimeContext()
        val config = runtimeContext().configuration
        val central = assertNotNull(config.getAppender("CENTRAL_ASYNC") as? AsyncAppender)
        val sinkQueue = assertNotNull(config.getAppender("runtime-stop-sink_QUEUE_0") as? AsyncAppender)
        val wrapper = assertNotNull(config.getAppender<DrainAwareAppender>("runtime-stop-sink_DRAIN_0"))
        val workers = listOf(central, sinkQueue).map(::dispatcherThread)
        assertEquals("runtime-stop-sink_QUEUE_0", central.appenderRefStrings.single())
        assertEquals("runtime-stop-sink_DRAIN_0", sinkQueue.appenderRefStrings.single())
        assertEquals(java.util.concurrent.LinkedBlockingQueue::class.java, queueType(central))
        assertEquals(java.util.concurrent.LinkedBlockingQueue::class.java, queueType(sinkQueue))
        assertEquals(Int.MAX_VALUE, queue(central).remainingCapacity())
        assertEquals(Int.MAX_VALUE, queue(sinkQueue).remainingCapacity())
        val stopLogger = Log4jRuntime.getLogger("stop-test")
        repeat(12) { stopLogger.info("batch-a-stop-$it") }
        val stopStartedAt = System.nanoTime()
        assertTrue(Log4jRuntime.stop(150, TimeUnit.MILLISECONDS))
        val stopElapsedNanos = System.nanoTime() - stopStartedAt
        assertTrue(stopElapsedNanos < TimeUnit.MILLISECONDS.toNanos(150))
        assertTrue(Log4jRuntime.stop(3, TimeUnit.SECONDS))
        assertTrue(delivered.await(2, TimeUnit.SECONDS))
        assertEquals((0 until 12).map { "batch-a-stop-$it" }, received)
        assertTrue(context.isStopped)
        assertTrue(central.isStopped && sinkQueue.isStopped && wrapper.isStopped && sink.isStopped)
        assertTrue(workers.none { it.isAlive })
        assertFalse(runtimeHasContext())
        assertTrue(runCatching { Log4jRuntime.stop(0, TimeUnit.MILLISECONDS) }.isFailure)
    }

    @Test
    fun `native logger captures thread context at the call site`() {
        val received = java.util.Collections.synchronizedList(mutableListOf<LogEvent>())
        val sink = RecordingAppender("runtime-snapshot-sink") { received += it.toImmutable() }
        ThreadContext.put("ambientSecret", "must-not-leak")
        ThreadContext.push("ambient-stack")
        try {
            Log4jRuntimeTestSupport.startWithSinks(listOf(sink))
            val logger = Log4jRuntime.getLogger("snapshot-test")
            ThreadContext.put("runId", "before")
            logger.info("message")
            ThreadContext.put("runId", "after")
            assertTrue(Log4jRuntime.stop(3, TimeUnit.SECONDS))
            val context = received.single().contextData.toMap()
            assertEquals("before", context["runId"])
            assertFalse("after" in context.values)
            assertEquals("must-not-leak", context["ambientSecret"])
            assertEquals("must-not-leak", ThreadContext.get("ambientSecret"))
            assertEquals("ambient-stack", ThreadContext.peek())
        } finally {
            ThreadContext.clearAll()
        }
    }

    @Test
    fun `blocked output times out drain and concurrent stop serializes retries`() {
        val blockedOutput = BlockingOutputState()
        val blockingSink = RecordingAppender("runtime-blocking-sink") {
            blockedOutput.entered.countDown()
            blockedOutput.release.await(5, TimeUnit.SECONDS)
            blockedOutput.bytes.write(it.message.formattedMessage.toByteArray())
        }
        val firstDone = CountDownLatch(1)
        val secondDone = CountDownLatch(1)
        val firstResult = AtomicReference<Boolean>()
        val secondResult = AtomicReference<Boolean>()
        val firstElapsedNanos = java.util.concurrent.atomic.AtomicLong()
        try {
            Log4jRuntimeTestSupport.startWithSinks(listOf(blockingSink))
            val context = runtimeContext()
            val configuration = runtimeContext().configuration
            val central = assertNotNull(configuration.getAppender<AsyncAppender>("CENTRAL_ASYNC"))
            val sinkQueue = assertNotNull(configuration.getAppender<AsyncAppender>("runtime-blocking-sink_QUEUE_0"))
            val workers = listOf(central, sinkQueue).map(::dispatcherThread)
            assertEquals(setOf("CENTRAL_ASYNC"), configuration.rootLogger.appenders.keys)
            val centralQueue = assertNotNull(configuration.getAppender<AsyncAppender>("CENTRAL_ASYNC"))
            assertEquals(listOf("runtime-blocking-sink_QUEUE_0"), centralQueue.appenders.map { it.name })
            val timeoutLogger = Log4jRuntime.getLogger("timeout-test")
            assertTrue((runtimeContext().getLogger("timeout-test") as org.apache.logging.log4j.core.Logger).get().appenders.containsKey("CENTRAL_ASYNC"))
            timeoutLogger.info("batch-a-held")
            assertTrue(blockedOutput.entered.await(2, TimeUnit.SECONDS))
            val firstStop = Thread {
                val startedAt = System.nanoTime()
                firstResult.set(Log4jRuntime.stop(150, TimeUnit.MILLISECONDS))
                firstElapsedNanos.set(System.nanoTime() - startedAt)
                firstDone.countDown()
            }
            val secondStop = Thread {
                secondResult.set(Log4jRuntime.stop(3, TimeUnit.SECONDS))
                secondDone.countDown()
            }
            firstStop.start()

            secondStop.start()
            assertTrue(firstDone.await(2, TimeUnit.SECONDS))
            assertEquals(false, firstResult.get())
            assertTrue(firstElapsedNanos.get() < TimeUnit.MILLISECONDS.toNanos(500))
            assertTrue(workers.all { it.isAlive })

            blockedOutput.release.countDown()
            assertTrue(secondDone.await(2, TimeUnit.SECONDS))
            assertEquals(true, secondResult.get())
            assertTrue(context.isStopped)
            assertTrue(central.isStopped && sinkQueue.isStopped && blockingSink.isStopped)
            assertTrue(workers.none { it.isAlive })
            assertFalse(runtimeHasContext())
            val written = blockedOutput.bytes.toString(Charsets.UTF_8)
            assertTrue("batch-a-held" in written)
            timeoutLogger.info("after-stop")
            assertFalse("after-stop" in blockedOutput.bytes.toString(Charsets.UTF_8))
        } finally {
            blockedOutput.release.countDown()
        }
    }

    @Test
    fun `logger acquisition rejects a blank logger name`() {
        assertFailsWith<IllegalArgumentException> { Log4jRuntime.getLogger("") }
    }

    @Test
    fun `levels filtered by the actual logger are rejected before admission`() {
        val received = java.util.Collections.synchronizedList(mutableListOf<String>())
        val sink = RecordingAppender("level-sink") { received += it.message.formattedMessage }
        Log4jRuntimeTestSupport.startWithSinks(listOf(sink))

        val configuration = runtimeContext().configuration
        configuration.addLogger("level-filter-test", org.apache.logging.log4j.core.config.LoggerConfig(
            "level-filter-test",
            org.apache.logging.log4j.Level.INFO,
            true,
        ))
        runtimeContext().updateLoggers()
        val logger = Log4jRuntime.getLogger("level-filter-test")
        logger.debug("debug")
        logger.trace("trace")
        logger.info("info")
        assertTrue(Log4jRuntime.stop(3, TimeUnit.SECONDS))
        assertEquals(listOf("info"), received)
    }

    @Test
    fun `plugin SDK exposes only log4j API as its public logging dependency`() {
        val apiSource = java.io.File("../plugin-devel/api/src/main/kotlin/org/lsposed/lsprivilege/plugin/api/v2/PluginRuntimeContracts.kt")
        val apiBuild = java.io.File("../plugin-devel/api/build.gradle.kts").readText()
        assertTrue(apiSource.readText().contains("fun logger(name: String): Logger"))
        assertTrue(apiBuild.contains("api(\"org.apache.logging.log4j:log4j-api:2.26.1\")"))
        assertFalse(Regex("(?m)^\\s*api\\([^\\n]*log4j-core").containsMatchIn(apiBuild))
    }

    private class RecordingAppender(name: String, private val action: (LogEvent) -> Unit) :
        AbstractAppender(name, null, null, true, emptyArray()) {
        override fun append(event: LogEvent) = action(event)
    }

    private class BlockingOutputState {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val bytes = ByteArrayOutputStream()
    }

    private fun queueType(async: AsyncAppender): Class<*> = queue(async).javaClass

    private fun queue(async: AsyncAppender): java.util.concurrent.BlockingQueue<*> {
        val field = AsyncAppender::class.java.getDeclaredField("queue")
        field.isAccessible = true
        return assertNotNull(field.get(async)) as java.util.concurrent.BlockingQueue<*>
    }

    private fun dispatcherThread(async: AsyncAppender): Thread {
        val field = AsyncAppender::class.java.getDeclaredField("dispatcher")
        field.isAccessible = true
        return assertNotNull(field.get(async) as? Thread)
    }

    private fun runtimeContext(): LoggerContext {
        val field = Log4jRuntime::class.java.getDeclaredField("context")
        field.isAccessible = true
        return assertNotNull(field.get(Log4jRuntime) as? LoggerContext)
    }

    private fun runtimeHasContext(): Boolean {
        val field = Log4jRuntime::class.java.getDeclaredField("context")
        field.isAccessible = true
        return field.get(Log4jRuntime) != null
    }
}
