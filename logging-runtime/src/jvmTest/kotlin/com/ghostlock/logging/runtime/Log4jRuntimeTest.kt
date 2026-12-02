package com.ghostlock.logging.runtime

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import org.junit.After
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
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
        assertTrue(Log4jRuntime.log(LogEventSnapshot("INFO", "isolation-test", "one")))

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
        repeat(2) { assertTrue(Log4jRuntime.log(LogEventSnapshot("INFO", "failure-test", "event-$it"))) }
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
        repeat(12) { assertTrue(Log4jRuntime.log(LogEventSnapshot("INFO", "stop-test", "batch-a-stop-$it"))) }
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
    fun `caller field map is snapshotted before logging returns`() {
        val received = java.util.Collections.synchronizedList(mutableListOf<LogEvent>())
        val sink = RecordingAppender("runtime-snapshot-sink") { received += it.toImmutable() }
        val fields = mutableMapOf("runId" to "before")
        val snapshot = LogEventSnapshot("INFO", "snapshot-test", "message", fields)
        fields["runId"] = "after"
        ThreadContext.put("ambientSecret", "must-not-leak")
        ThreadContext.push("ambient-stack")
        try {
            Log4jRuntimeTestSupport.startWithSinks(listOf(sink))
            assertTrue(Log4jRuntime.log(snapshot))
            assertEquals("before", snapshot.fields["runId"])
            assertFalse(runCatching { (snapshot.fields as MutableMap<String, String>)["runId"] = "mutated" }.isSuccess)
            assertTrue(Log4jRuntime.stop(3, TimeUnit.SECONDS))
            val context = received.single().contextData.toMap()
            assertEquals("before", context["runId"])
            assertFalse("after" in context.values)
            assertFalse("ambientSecret" in context)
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
            assertTrue((runtimeContext().getLogger("timeout-test") as org.apache.logging.log4j.core.Logger).get().appenders.containsKey("CENTRAL_ASYNC"))
            assertTrue(Log4jRuntime.log(LogEventSnapshot("INFO", "timeout-test", "batch-a-held")))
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

            var rejected = false
            var candidate = 0
            val acceptedCandidates = mutableListOf<String>()
            val rejectionDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
            while (!rejected && System.nanoTime() < rejectionDeadline) {
                val message = "batch-a-candidate-$candidate"
                rejected = !Log4jRuntime.log(LogEventSnapshot("INFO", "timeout-test", message))
                if (!rejected) acceptedCandidates += message
                candidate++
                if (!rejected) Thread.yield()
            }
            assertTrue(rejected)
            assertFalse(Log4jRuntime.log(LogEventSnapshot("INFO", "timeout-test", "batch-a-rejected")))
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
            assertTrue(acceptedCandidates.all { it in written })
            assertFalse("batch-a-rejected" in written)
        } finally {
            blockedOutput.release.countDown()
        }
    }

    @Test
    fun `ordinary logging failures are reported as rejection without throwing`() {
        assertFalse(Log4jRuntime.log(LogEventSnapshot("NOT_A_LEVEL", "invalid-level", "ignored")))
    }

    @Test
    fun `levels filtered by the actual logger are rejected before admission`() {
        val received = java.util.Collections.synchronizedList(mutableListOf<String>())
        val sink = RecordingAppender("level-sink") { received += it.message.formattedMessage }
        Log4jRuntimeTestSupport.startWithSinks(listOf(sink))

        assertFalse(Log4jRuntime.log(LogEventSnapshot("DEBUG", "filtered-debug", "debug")))
        assertFalse(Log4jRuntime.log(LogEventSnapshot("TRACE", "filtered-trace", "trace")))
        assertTrue(Log4jRuntime.log(LogEventSnapshot("INFO", "accepted-info", "info")))
        assertTrue(Log4jRuntime.stop(3, TimeUnit.SECONDS))
        assertEquals(listOf("info"), received)
    }

    @Test
    fun `plugin API source and declared build dependencies have no log4j references`() {
        val pluginApiFiles = java.io.File("../plugin/api/src").walkTopDown().filter { it.isFile }
        assertFalse(pluginApiFiles.any { file -> file.readText().contains("org.apache.logging.log4j") })
        assertFalse(java.io.File("../plugin/api/build.gradle.kts").readText().contains("org.apache.logging.log4j"))
        assertTrue(LogEventSnapshot::class.java.methods.none { method ->
            method.returnType.name.startsWith("org.apache.logging.log4j") ||
                method.parameterTypes.any { it.name.startsWith("org.apache.logging.log4j") }
        })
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
