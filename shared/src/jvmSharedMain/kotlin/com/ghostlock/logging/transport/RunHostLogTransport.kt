package com.ghostlock.logging.transport

import java.util.UUID
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicLong
import java.util.Properties
import org.apache.logging.log4j.Level
import org.apache.logging.log4j.Marker
import org.apache.logging.log4j.MarkerManager
import org.apache.logging.log4j.ThreadContext
import org.apache.logging.log4j.core.LogEvent
import org.apache.logging.log4j.core.appender.AbstractAppender
import org.apache.logging.log4j.message.SimpleMessage

public enum class RunHostProcessRole { FLOWHOST, SHIZUKU_RUNHOST }

public data class TransportThrowable(
    val className: String,
    val message: String?,
    val stack: List<String>,
    val cause: TransportThrowable?,
)

/** Immutable, transport-only event. It is deliberately unrelated to RunTransport/plugin APIs. */
public data class TransportLogEvent(
    val loggerName: String,
    val level: String,
    val formattedMessage: String,
    val markerName: String?,
    val threadContext: Map<String, String>,
    val throwable: TransportThrowable?,
    val markerParents: List<String> = emptyList(),
) {
    init {
        require(loggerName.isNotBlank())
        require(level in ALLOWED_LEVELS)
        require(formattedMessage.length <= MAX_TEXT_CHARS)
        require(threadContext.size <= MAX_CONTEXT_ENTRIES)
        require(threadContext.all { (key, value) -> key.isNotBlank() && key.length <= MAX_KEY_CHARS && value.length <= MAX_CONTEXT_VALUE_CHARS })
        require(markerParents.size <= 16 && markerParents.all(String::isNotBlank))
        require(estimatedParcelBytes() <= MAX_EVENT_BYTES)
    }

    public fun estimatedParcelBytes(): Int =
        loggerName.length * 3 + level.length * 3 + formattedMessage.length * 3 +
            (markerName?.length ?: 0) * 3 + markerParents.sumOf { it.length * 3 } + threadContext.entries.sumOf { (key, value) -> key.length * 3 + value.length * 3 + 8 } +
            throwableSize(throwable)

    public companion object {
        private val ALLOWED_LEVELS = setOf("TRACE", "DEBUG", "INFO", "WARN", "ERROR", "FATAL", "OFF", "ALL")
        public const val MAX_EVENT_BYTES: Int = 16 * 1024
        public const val MAX_TEXT_CHARS: Int = 4 * 1024
        public const val MAX_CONTEXT_ENTRIES: Int = 24
        public const val MAX_KEY_CHARS: Int = 96
        public const val MAX_CONTEXT_VALUE_CHARS: Int = 256

        public fun capture(event: LogEvent): TransportLogEvent = TransportLogEvent(
            loggerName = requireNotNull(event.loggerName),
            level = event.level.name(),
            formattedMessage = event.message.formattedMessage,
            markerName = event.marker?.name,
            threadContext = event.contextData.toMap().entries
                .associate { (key, value) -> key.toString() to value.toString() },
            throwable = event.thrown?.let(::captureThrowable),
            markerParents = event.marker?.let(::captureMarkerParents).orEmpty(),
        )

        private fun throwableSize(value: TransportThrowable?): Int = if (value == null) 0 else
            value.className.length * 3 + (value.message?.length ?: 0) * 3 +
                value.stack.sumOf { it.length * 3 } + throwableSize(value.cause)

        private fun captureThrowable(value: Throwable, depth: Int = 0): TransportThrowable {
            if (depth >= 3) return TransportThrowable(value.javaClass.name.take(128), value.message?.take(128), emptyList(), null)
            return TransportThrowable(
                value.javaClass.name.take(128),
                value.message?.take(128),
                value.stackTrace.take(8).map { it.toString().take(192) },
                value.cause?.takeIf { it !== value }?.let { captureThrowable(it, depth + 1) },
            )
        }

        private fun captureMarkerParents(marker: Marker): List<String> = buildList {
            val queue = ArrayDeque<Marker>()
            val visited = mutableSetOf(marker.name)
            marker.parents?.forEach(queue::addLast)
            while (queue.isNotEmpty()) {
                val parent = queue.removeFirst()
                if (visited.add(parent.name)) {
                    add(parent.name)
                    parent.parents?.forEach(queue::addLast)
                }
            }
        }
    }
}

public data class SequencedLogEvent(val sequence: Long, val event: TransportLogEvent)
public data class LogBatch(
    val processRole: RunHostProcessRole,
    val streamId: String,
    val firstSequence: Long,
    val events: List<SequencedLogEvent>,
) {
    init {
        require(streamId.isNotBlank())
        require(events.isNotEmpty())
        require(events.size <= MAX_BATCH_EVENTS)
        require(events.first().sequence == firstSequence)
        require(events.zipWithNext().all { (left, right) -> right.sequence == left.sequence + 1 })
        require(estimatedParcelBytes() <= MAX_BATCH_BYTES)
    }

    public fun estimatedParcelBytes(): Int = 128 + events.sumOf { 24 + it.event.estimatedParcelBytes() }

    public companion object {
        public const val MAX_BATCH_BYTES: Int = 64 * 1024
        public const val MAX_BATCH_EVENTS: Int = 128
    }
}

public data class LogBatchAck(val acceptedThroughSequence: Long)
public data class LogStreamEnd(val streamId: String, val lastSequence: Long, val droppedCount: Long)
public data class LogStreamAck(val acceptedThroughSequence: Long, val closed: Boolean)
public enum class LogStreamState { OPEN, CLOSED, INCOMPLETE }

public data class LogStreamRecord(
    val processRole: RunHostProcessRole,
    val acceptedThroughSequence: Long,
    val end: LogStreamEnd? = null,
    val incomplete: Boolean = false,
)

/** App-owned private metadata seam for accepted cursor and stream end state. */
public interface LogStreamCursorStore {
    public fun read(streamId: String): LogStreamRecord?
    public fun write(streamId: String, record: LogStreamRecord)
}

public class InMemoryLogStreamCursorStore : LogStreamCursorStore {
    private val records = linkedMapOf<String, LogStreamRecord>()
    @Synchronized override fun read(streamId: String): LogStreamRecord? = records[streamId]
    @Synchronized override fun write(streamId: String, record: LogStreamRecord) { records[streamId] = record }
}

/** App-private durable cursor metadata; log event payloads never enter this store. */
public class FileLogStreamCursorStore(private val directory: File) : LogStreamCursorStore {
    @Synchronized
    override fun read(streamId: String): LogStreamRecord? {
        val file = recordFile(streamId)
        if (!file.exists()) return null
        val properties = Properties().also { props -> FileInputStream(file).use(props::load) }
        val role = RunHostProcessRole.valueOf(requireNotNull(properties.getProperty("role")))
        val cursor = requireNotNull(properties.getProperty("cursor")).toLong()
        val closed = properties.getProperty("end.present")?.toBooleanStrictOrNull() ?: false
        val end = if (!closed) null else LogStreamEnd(
            streamId = streamId,
            lastSequence = requireNotNull(properties.getProperty("end.sequence")).toLong(),
            droppedCount = requireNotNull(properties.getProperty("end.dropped")).toLong(),
        )
        val incomplete = properties.getProperty("incomplete")?.toBooleanStrictOrNull() ?: false
        return LogStreamRecord(role, cursor, end, incomplete)
    }

    @Synchronized
    override fun write(streamId: String, record: LogStreamRecord) {
        require(record.acceptedThroughSequence >= 0L)
        require(record.end == null || record.end.streamId == streamId)
        directory.mkdirs()
        val properties = Properties().apply {
            setProperty("role", record.processRole.name)
            setProperty("cursor", record.acceptedThroughSequence.toString())
            setProperty("incomplete", record.incomplete.toString())
            setProperty("end.present", (record.end != null).toString())
            record.end?.let {
                setProperty("end.sequence", it.lastSequence.toString())
                setProperty("end.dropped", it.droppedCount.toString())
            }
        }
        val target = recordFile(streamId)
        val temporary = File(directory, ".${target.name}.${UUID.randomUUID()}.tmp")
        try {
            FileOutputStream(temporary).use { properties.store(it, "private runhost log cursor") }
            check(temporary.renameTo(target)) { "failed to atomically publish log cursor" }
        } finally {
            temporary.delete()
        }
    }

    private fun recordFile(streamId: String): File {
        require(streamId.isNotBlank())
        val digest = MessageDigest.getInstance("SHA-256").digest(streamId.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
        return File(directory, "$digest.properties")
    }
}

public interface LogBatchEndpoint {
    public fun open(processRole: RunHostProcessRole, streamId: String): LogBatchAck
    public fun append(batch: LogBatch): LogBatchAck
    public fun close(end: LogStreamEnd): LogStreamAck
}

/** App receiver cursor, dedupe and re-delivery seam; transport metadata never enters the event. */
public class AppLogEventReceiver(
    private val redeliver: (TransportLogEvent) -> Unit,
    private val cursorStore: LogStreamCursorStore,
) : LogBatchEndpoint {

    private data class Stream(
        val role: RunHostProcessRole,
        var cursor: Long,
        var closed: Boolean,
        var incomplete: Boolean,
        var end: LogStreamEnd?,
    )
    private val streams = linkedMapOf<String, Stream>()

    @Synchronized
    override fun open(processRole: RunHostProcessRole, streamId: String): LogBatchAck {
        val existing = streams[streamId]
        if (existing != null) {
            require(existing.role == processRole) { "stream role changed" }
            return LogBatchAck(existing.cursor)
        }
        val saved = cursorStore.read(streamId)
        require(saved == null || saved.processRole == processRole) { "stream role changed" }
        val stream = Stream(
            processRole,
            saved?.acceptedThroughSequence ?: 0L,
            saved?.end != null,
            saved?.incomplete == true,
            saved?.end,
        )
        streams[streamId] = stream
        return LogBatchAck(stream.cursor)
    }

    @Synchronized
    override fun append(batch: LogBatch): LogBatchAck {
        val stream = requireNotNull(streams[batch.streamId]) { "stream is not open" }
        require(stream.role == batch.processRole) { "batch role differs from opened stream" }
        check(!stream.closed) { "stream is closed" }
        if (batch.events.last().sequence <= stream.cursor) return LogBatchAck(stream.cursor)
        if (batch.firstSequence > stream.cursor + 1) return LogBatchAck(stream.cursor)
        batch.events.forEach { item ->
            if (item.sequence <= stream.cursor) return@forEach
            if (item.sequence != stream.cursor + 1) return LogBatchAck(stream.cursor)
            redeliver(item.event)
            stream.cursor = item.sequence
            cursorStore.write(batch.streamId, LogStreamRecord(stream.role, stream.cursor, stream.end, stream.incomplete))
        }
        return LogBatchAck(stream.cursor)
    }

    @Synchronized
    override fun close(end: LogStreamEnd): LogStreamAck {
        val stream = requireNotNull(streams[end.streamId]) { "stream is not open" }
        require(end.lastSequence >= 0L && end.droppedCount >= 0L)
        require(stream.end == null || stream.end == end) { "stream end marker changed on retry" }
        if (end.lastSequence > stream.cursor) return LogStreamAck(stream.cursor, false)
        stream.closed = true
        stream.incomplete = false
        stream.end = end
        cursorStore.write(end.streamId, LogStreamRecord(stream.role, stream.cursor, end, false))
        return LogStreamAck(stream.cursor, true)
    }

    @Synchronized
    public fun state(streamId: String): LogStreamState? = streams[streamId]?.let { stream ->
        when {
            stream.closed -> LogStreamState.CLOSED
            stream.incomplete -> LogStreamState.INCOMPLETE
            else -> LogStreamState.OPEN
        }
    }

    /** Process death has no end marker; preserve it as transport-private incomplete state. */
    @Synchronized
    public fun markProcessDeath(streamId: String) {
        streams[streamId]?.takeUnless(Stream::closed)?.let { stream ->
            stream.incomplete = true
            cursorStore.write(streamId, LogStreamRecord(stream.role, stream.cursor, stream.end, true))
        }
    }
}

/** In-memory retained prefix with stable sequence and retry semantics across endpoint reconnection. */
public class RunHostLogStream(
    public val processRole: RunHostProcessRole,
    public val streamId: String = UUID.randomUUID().toString(),
) {
    private val nextSequence = AtomicLong(1L)
    private val pending = LinkedBlockingQueue<SequencedLogEvent>()
    @Volatile private var endpoint: LogBatchEndpoint? = null
    @Volatile private var acceptedThrough: Long = 0L
    @Volatile private var accepting: Boolean = true
    @Volatile private var closeRequested = false
    private val droppedCount = AtomicLong(0L)
    @Volatile private var closed = false
    @Volatile private var droppedAtClose = 0L

    public fun emit(event: TransportLogEvent): Long {
        check(accepting) { "log stream is closed" }
        val sequence = nextSequence.getAndIncrement()
        pending.add(SequencedLogEvent(sequence, event))
        return sequence
    }

    public fun recordDrop() { droppedCount.incrementAndGet() }

    public fun reconnect(endpoint: LogBatchEndpoint): Long {
        val ack = endpoint.open(processRole, streamId)
        require(ack.acceptedThroughSequence >= acceptedThrough) { "receiver cursor moved backwards" }
        acknowledge(ack.acceptedThroughSequence)
        this.endpoint = endpoint
        return acceptedThrough
    }

    /** Sends at most one bounded batch. Failures retain the original unacknowledged prefix. */
    public fun flushOnce(): LogBatchAck? {
        val target = endpoint ?: return null
        val selected = mutableListOf<SequencedLogEvent>()
        var bytes = 128
        for (item in pending) {
            if (item.sequence <= acceptedThrough) continue
            val itemBytes = 24 + item.event.estimatedParcelBytes()
            if (selected.isNotEmpty() && (selected.size >= LogBatch.MAX_BATCH_EVENTS || bytes + itemBytes > LogBatch.MAX_BATCH_BYTES)) break
            require(bytes + itemBytes <= LogBatch.MAX_BATCH_BYTES) { "single event exceeds batch limit" }
            selected += item
            bytes += itemBytes
        }
        if (selected.isEmpty()) return LogBatchAck(acceptedThrough)
        val batch = LogBatch(processRole, streamId, selected.first().sequence, selected)
        val ack = target.append(batch)
        acknowledge(ack.acceptedThroughSequence)
        return ack
    }

    public fun requestClose(droppedCount: Long = this.droppedCount.get()) {
        accepting = false
        closeRequested = true
        droppedAtClose = droppedCount.coerceAtLeast(0L)
    }

    /** Returns null when disconnected or not yet drained; caller keeps the runtime alive. */
    public fun closeOnce(): LogStreamAck? {
        if (!closeRequested || pending.isNotEmpty()) return null
        val target = endpoint ?: return null
        return target.close(LogStreamEnd(streamId, nextSequence.get() - 1L, droppedAtClose)).also { ack ->
            if (ack.closed) closed = true
        }
    }

    public fun disconnect() { endpoint = null }
    public fun acceptedThroughSequence(): Long = acceptedThrough
    public fun pendingCount(): Int = pending.size
    public fun isClosed(): Boolean = closed

    private fun acknowledge(sequence: Long) {
        val lastIssued = nextSequence.get() - 1L
        require(sequence in acceptedThrough..lastIssued) { "acknowledgement cursor is outside the emitted prefix" }
        acceptedThrough = sequence
        while (true) {
            val head = pending.peek() ?: break
            if (head.sequence > sequence) break
            pending.poll()
        }
    }
}

public sealed interface LogSenderDrainResult {
    public data object Drained : LogSenderDrainResult
    public data class Incomplete(val pendingEvents: Int, val lastAcknowledgedSequence: Long) : LogSenderDrainResult
}

/** Dedicated sender loop. Logger/appender threads only enqueue and never perform IPC. */
public class RunHostLogSender(
    private val stream: RunHostLogStream,
    private val endpointProvider: () -> LogBatchEndpoint?,
    threadName: String,
) : AutoCloseable {
    private val monitor = Object()
    @Volatile private var stopping = false
    private val worker = Thread(::loop, threadName).apply { isDaemon = true }

    public fun start() {
        check(!worker.isAlive) { "log sender already started" }
        worker.start()
    }

    public fun wake() = synchronized(monitor) { monitor.notifyAll() }

    public fun shutdownAndDrain(timeout: Long, unit: java.util.concurrent.TimeUnit): LogSenderDrainResult {
        require(timeout > 0)
        stream.requestClose()
        stopping = true
        wake()
        val millis = unit.toMillis(timeout).coerceAtLeast(1L)
        worker.join(millis)
        return if (!worker.isAlive && stream.isClosed()) LogSenderDrainResult.Drained else
            LogSenderDrainResult.Incomplete(stream.pendingCount(), stream.acceptedThroughSequence())
    }

    override fun close() {
        shutdownAndDrain(5, java.util.concurrent.TimeUnit.SECONDS)
    }

    private fun loop() {
        var connected: LogBatchEndpoint? = null
        while (!stopping || stream.pendingCount() > 0 || !stream.isClosed()) {
            val candidate = runCatching(endpointProvider).getOrNull()
            if (candidate == null) {
                stream.disconnect()
                connected = null
                waitForWork()
                if (stopping) break
                continue
            }
            if (candidate !== connected) {
                connected = runCatching {
                    stream.reconnect(candidate)
                    candidate
                }.getOrNull()
                if (connected == null) {
                    stream.disconnect()
                    waitForWork()
                    continue
                }
            }
            val progressed = runCatching { stream.flushOnce() }.isSuccess
            if (stopping && stream.pendingCount() == 0) {
                val ack = runCatching { stream.closeOnce() }.getOrNull()
                if (ack?.closed == true) break
            }
            if (!progressed || stream.pendingCount() == 0) waitForWork()
        }
    }

    private fun waitForWork() = synchronized(monitor) {
        try { monitor.wait(100) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
    }
}

public class RunHostTransportAppender(
    name: String,
    private val stream: RunHostLogStream,
) : AbstractAppender(name, null, null, true, emptyArray()) {
    override fun append(event: LogEvent) {
        runCatching { stream.emit(TransportLogEvent.capture(event.toImmutable())) }
            .onFailure { stream.recordDrop() }
    }
}

/** Reusable process-local RunHost bootstrap, intentionally separate from App product logging. */
public class RunHostLoggingRuntime private constructor(
    private val context: com.ghostlock.logging.runtime.IsolatedLog4jContext,
    private val sender: RunHostLogSender,
) : AutoCloseable {
    public fun logger(name: String): org.apache.logging.log4j.Logger = context.logger(name)

    /** Closes the LoggerContext first so its async events reach the sender, then drains IPC. */
    public fun closeAndDrain(timeout: Long, unit: java.util.concurrent.TimeUnit): LogSenderDrainResult {
        val deadline = System.nanoTime() + unit.toNanos(timeout)
        val contextClosed = context.close(timeout, unit)
        val remaining = (deadline - System.nanoTime()).coerceAtLeast(1L)
        val senderResult = sender.shutdownAndDrain(remaining, java.util.concurrent.TimeUnit.NANOSECONDS)
        return if (contextClosed) senderResult else LogSenderDrainResult.Incomplete(0, 0)
    }

    override fun close() {
        closeAndDrain(10, java.util.concurrent.TimeUnit.SECONDS)
    }

    public companion object {
        @JvmStatic
        public fun start(
            contextName: String,
            processRole: RunHostProcessRole,
            endpointProvider: () -> LogBatchEndpoint?,
        ): RunHostLoggingRuntime {
            val stream = RunHostLogStream(processRole)
            val sender = RunHostLogSender(stream, endpointProvider, "$contextName-log-sender").also { it.start() }
            return try {
                val appender = RunHostTransportAppender("RUNHOST_LOG_TRANSPORT", stream)
                val context = com.ghostlock.logging.runtime.IsolatedLog4jContext.start(contextName, listOf(appender))
                RunHostLoggingRuntime(context, sender)
            } catch (failure: Throwable) {
                sender.shutdownAndDrain(1, java.util.concurrent.TimeUnit.SECONDS)
                throw failure
            }
        }
    }
}

/** Re-emits remote data directly in the App LoggerContext; it never passes through RunHost. */
public class AppLoggerContextRedeliverer(
    private val appLoggerProvider: (String) -> org.apache.logging.log4j.Logger,
) {
    public fun deliver(event: TransportLogEvent) {
        val previous = ThreadContext.getImmutableContext()
        try {
            ThreadContext.clearMap()
            ThreadContext.putAll(event.threadContext)
            val marker = event.markerName?.let { name ->
                MarkerManager.getMarker(name).also { local ->
                    event.markerParents.forEach { parent -> local.addParents(MarkerManager.getMarker(parent)) }
                }
            }
            val logger = appLoggerProvider(event.loggerName)
            logger.log(
                Level.toLevel(event.level, Level.INFO),
                marker,
                SimpleMessage(event.formattedMessage) as org.apache.logging.log4j.message.Message,
                event.throwable?.toThrowable(),
            )
        } finally {
            ThreadContext.clearMap()
            ThreadContext.putAll(previous)
        }
    }

    private fun TransportThrowable.toThrowable(): Throwable {
        val remote = RemoteLogThrowable(className, message)
        remote.stackTrace = stack.map { frame -> StackTraceElement("remote", frame, null, -1) }.toTypedArray()
        cause?.let { remote.initCause(it.toThrowable()) }
        return remote
    }

    private class RemoteLogThrowable(private val remoteClassName: String, message: String?) : RuntimeException("$remoteClassName: ${message.orEmpty()}")
}
