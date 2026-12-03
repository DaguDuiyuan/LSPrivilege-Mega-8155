package com.ghostlock.app.core.log

import com.ghostlock.app.domain.run.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Application-lifetime single-writer log hub: raw FIFO, one commit/format processor, processed FIFO, and one dispatcher.
 * Source owners submit drafts to this log-only ingress. The dispatcher enqueues one immutable event into independent unbounded sink queues, so no sink
 * I/O blocks connector collection or another sink.
 *
 * @param formatter Sole canonical GLLOG2 formatter.
 * @param dispatcher Application worker dispatcher; the internal overload permits deterministic lifecycle tests.
 */
class LogHub internal constructor(
    private val formatter: LogDocumentFormatter,
    dispatcher: CoroutineDispatcher,
) {
    /** Creates the production application-lifetime hub on the default worker dispatcher. */
    constructor(formatter: LogDocumentFormatter) : this(formatter, Dispatchers.Default)

    private val lock = Any()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val raw = Channel<RawEvent>(Channel.UNLIMITED)
    private val processed = Channel<ProcessedEvent>(Channel.UNLIMITED)
    private val mutableState = MutableStateFlow(RunSessionState())
    private var activeToken = 0L
    private var latestRun: ActiveRun? = null
    private var visibleToken: Long? = null
    private var streamFailure: Throwable? = null
    private var ingressClosed = false

    /** Immutable application-scoped session stream. */
    val state: StateFlow<RunSessionState> = mutableState.asStateFlow()

    init {
        scope.launch { processRaw() }
        scope.launch { dispatchProcessed() }
    }

    /** Updates selected backend/readiness without replacing an active or completed log. */
    fun updateContext(context: RunSessionState) {
        synchronized(lock) {
            if (mutableState.value.phase in ACTIVE_PHASES) return
            val current = mutableState.value
            val changed = current.backendKey != context.backendKey
            if (changed) visibleToken = null
            mutableState.value = context.copy(
                phase = if (changed) RunSessionPhase.Idle else current.phase,
                entries = if (changed) {
                    LogRowsSnapshot.fromRecords(initialLogRecords(context.minimumLogLevel), activeToken, 0L)
                } else current.entries,
                report = if (changed) null else current.report,
            )
        }
    }

    /** Publishes the execution owner's phase as a read-only run presentation projection. */
    fun projectPhase(phase: RunSessionPhase) {
        synchronized(lock) {
            mutableState.value = mutableState.value.copy(phase = phase)
        }
    }

    /** Read-only execution projection for when log-session setup or ingress is unavailable. */
    fun projectExecution(phase: RunSessionPhase, report: RunReport?) {
        synchronized(lock) {
            visibleToken = null
            mutableState.value = mutableState.value.copy(
                phase = phase,
                report = report,
                entries = LogRowsSnapshot.fromRecords(emptyList()),
            )
        }
    }

    /**
     * Opens a log-only session for an execution session that has already won admission.
     *
     * @param context Frozen run presentation and admission context.
     * @param sinkRequest Exact storage identity and format request.
     * @param storageSinks Unopened storage bindings assigned to this log session.
     * @return Token used only for this log session's records and terminal projection.
     * @throws IllegalArgumentException When the supplied sink roles violate the storage contract.
     * @throws IllegalStateException When the run token is exhausted.
     */
    fun start(
        context: RunSessionState,
        sinkRequest: LogSinkRequest,
        storageSinks: List<LogSinkBinding>,
    ): Long {
        val suppliedSinks = storageSinks.toList()
        var preCommitSinks = suppliedSinks
        var token = 0L
        try {
            synchronized(lock) {
                check(streamFailure == null && !ingressClosed) {
                    "log stream is unavailable"
                }
                require(context.backendKey != null && context.backendKey == sinkRequest.backendKey)
                val roles = suppliedSinks.map(LogSinkBinding::role)
                require(
                    roles.size == roles.toSet().size &&
                        roles.count { it == LogSinkRole.PRIVATE_FILE } == 1 &&
                        LogSinkRole.UI !in roles &&
                        suppliedSinks.none { binding ->
                            binding.role == LogSinkRole.PRIVATE_FILE && binding.sink !is LogFileSink
                        },
                ) { "one private-file sink and at most one MediaStore sink are required" }
                check(activeToken < Long.MAX_VALUE) { "log hub token exhausted" }
                token = activeToken + 1L
                val startedAt = System.nanoTime() / 1_000_000L
                val ui = UiSink(token, scope, ::publishUiSnapshot)
                val sinks = listOf(LogSinkBinding(LogSinkRole.UI, ui)) + suppliedSinks
                preCommitSinks = sinks
                val run = ActiveRun(token, startedAt, context.minimumLogLevel, sinkRequest, sinks)
                val runningState = context.copy(
                    phase = RunSessionPhase.Running,
                    report = null,
                    entries = LogRowsSnapshot.fromRecords(emptyList(), token, 0L),
                )
                activeToken = token
                latestRun = run
                visibleToken = token
                mutableState.value = runningState
                enqueue(RawEvent.Start(run))
                enqueue(
                    RawEvent.Record(
                        token,
                        LogDraft(LogOrigin.Kotlin, LogLevel.Info, "backend run: ${context.backendLabel}"),
                    ),
                )
            }
        } catch (problem: Throwable) {
            preCommitSinks.forEach { binding -> runCatching { binding.sink.abort("log session setup failed") } }
            throw problem
        }
        return token
    }

    /** Accepts a storage worker's first failure only for the matching active run. */
    fun reportSinkFailure(request: LogSinkRequest, failure: LogSinkFailure) {
        synchronized(lock) {
            val run = latestRun ?: return
            if (run.request == request) publishSinkFailure(run.token, failure)
        }
    }

    /** Clears UI rows at their FIFO position; private and MediaStore files remain untouched. */
    fun clearTerminal() {
        synchronized(lock) {
            val run = latestRun
            if (run == null || visibleToken != run.token) {
                mutableState.value = mutableState.value.copy(entries = LogRowsSnapshot.fromRecords(emptyList()))
            } else {
                enqueue(RawEvent.UiClear(run.token))
            }
        }
    }

    /**
     * Captures the exact flushed private-file prefix without copying the complete document into memory.
     * Active runs use an ordered barrier; completed runs wait only on their file worker's terminal drain.
     */
    suspend fun filePrefix(): LogFilePrefix? {
        val pending = synchronized(lock) {
            val run = latestRun?.takeIf { it.token == visibleToken } ?: return@synchronized null
            if (run.terminalEnqueued) {
                FileWait.Terminal(run.fileSink)
            } else {
                val completion = CompletableDeferred<LogFilePrefix>()
                enqueue(RawEvent.FileBarrier(run.token, completion))
                FileWait.Barrier(completion)
            }
        } ?: return null
        return when (pending) {
            is FileWait.Barrier -> pending.completion.await()
            is FileWait.Terminal -> pending.sink.finished.await()
        }
    }

    /** Accepts one raw source draft only while the matching run remains active. */
    fun append(token: Long, draft: LogDraft) {
        synchronized(lock) {
            val run = latestRun ?: return
            if (run.token != token || run.terminalEnqueued || mutableState.value.phase !in ACTIVE_PHASES) return
            enqueue(RawEvent.Record(token, draft))
        }
    }

    /** Enqueues ordinary report Info rows and End before releasing the old active slot. */
    fun finish(
        token: Long,
        phase: RunSessionPhase,
        report: RunReport?,
        summaries: List<LogDraft>,
    ) {
        synchronized(lock) {
            val run = latestRun ?: return
            if (run.token != token || run.terminalEnqueued) return
            summaries.forEach { enqueue(RawEvent.Record(token, it)) }
            run.terminalEnqueued = true
            mutableState.value = mutableState.value.copy(phase = phase, report = report)
            enqueue(RawEvent.End(token, phase))
        }
    }

    /** Guarantees End for cancellation or an unexpected Flow exit. */
    fun abortLogSession(token: Long) {
        val needsAbort = synchronized(lock) {
            latestRun?.takeIf { run -> run.token == token }?.terminalEnqueued == false
        }
        if (!needsAbort) return
        synchronized(lock) {
            val run = latestRun ?: return
            if (run.token != token || run.terminalEnqueued) return
            run.terminalEnqueued = true
            mutableState.value = mutableState.value.copy(phase = RunSessionPhase.Aborted, report = null)
            enqueue(RawEvent.End(token, RunSessionPhase.Aborted))
        }
    }

    /** Latches one sink warning as an ordinary Warn record while the run can still accept rows. */
    private fun publishSinkFailure(token: Long, failure: LogSinkFailure) {
        synchronized(lock) {
            val run = latestRun ?: return
            if (run.token != token || run.warningPublished || run.terminalEnqueued) return
            run.warningPublished = true
            enqueue(RawEvent.Record(token, LogDraft(
                LogOrigin.Kotlin, LogLevel.Warn, "log sink: ${failure.kind}: ${failure.detail}",
            )))
        }
    }

    /** Single raw FIFO consumer assigns total order and encodes each accepted row once. */
    private suspend fun processRaw() {
        var current: ActiveRun? = null
        var nextCommitId = 0L
        try {
            for (event in raw) {
                when (event) {
                    is RawEvent.Start -> {
                        current = event.run
                        nextCommitId = 0L
                        val identity = LogDocumentIdentity(
                            event.run.request.runId, event.run.request.generation, event.run.request.backendKey,
                        )
                        processed.trySend(ProcessedEvent.Start(event.run, LogSinkEvent.Start(formatter.formatHeader(identity)))).getOrThrow()
                    }
                    is RawEvent.Record -> {
                        val run = current ?: continue
                        if (run.token != event.token || event.draft.level.wireValue < run.minimumLevel.wireValue) continue
                        check(nextCommitId < Long.MAX_VALUE) { "log commit id exhausted" }
                        val committed = LogRecord(
                            origin = event.draft.origin,
                            level = event.draft.level,
                            message = event.draft.message,
                            commitId = ++nextCommitId,
                            elapsedMs = elapsedSince(run.startedAt),
                            sourceElapsedMs = event.draft.sourceElapsedMs,
                        )
                        val row = formatter.formatRecord(committed, run.request.formatConfig)
                        processed.trySend(ProcessedEvent.ToSink(run.token, LogSinkEvent.Entry(committed, row))).getOrThrow()
                    }
                    is RawEvent.UiClear -> processed.trySend(
                        ProcessedEvent.ToSink(event.token, LogSinkEvent.UiClear),
                    ).getOrThrow()
                    is RawEvent.FileBarrier -> processed.trySend(
                        ProcessedEvent.ToSink(event.token, LogSinkEvent.FileBarrier(event.completion)),
                    ).getOrThrow()
                    is RawEvent.End -> {
                        if (current?.token == event.token) {
                            processed.trySend(ProcessedEvent.ToSink(
                                event.token, LogSinkEvent.End(formatter.formatTrailer(event.phase)),
                            )).getOrThrow()
                            current = null
                        }
                    }
                }
            }
        } catch (problem: Throwable) {
            failStream(problem)
        } finally {
            processed.close()
        }
    }

    /** Single fast fan-out consumer never calls write, flush, close, or a blocking send. */
    private suspend fun dispatchProcessed() {
        var current: ActiveRun? = null
        var last: ActiveRun? = null
        try {
            for (event in processed) {
                when (event) {
                    is ProcessedEvent.Start -> {
                        last?.sinks?.firstOrNull { it.role == LogSinkRole.UI }
                            ?.sink?.abort("new run replaced old UI history")
                        current = event.run
                        last = event.run
                        fanOut(event.run, event.payload)
                    }
                    is ProcessedEvent.ToSink -> {
                        val run = current?.takeIf { it.token == event.token }
                            ?: last?.takeIf { it.token == event.token }
                        if (run == null) {
                            if (event.payload is LogSinkEvent.FileBarrier) {
                                event.payload.completion.completeExceptionally(IllegalStateException("log run detached"))
                            }
                            continue
                        }
                        fanOut(run, event.payload)
                        if (event.payload is LogSinkEvent.End && current === run) current = null
                    }
                }
            }
        } catch (problem: Throwable) {
            failStream(problem)
        } finally {
            current?.let { abortSinks(it, "processed dispatcher stopped") }
        }
    }

    /** Fans out one encoded row reference to registered sinks, routing control events by role. */
    private fun fanOut(run: ActiveRun, event: LogSinkEvent) {
        val target = when (event) {
            LogSinkEvent.UiClear -> LogSinkRole.UI
            is LogSinkEvent.FileBarrier -> LogSinkRole.PRIVATE_FILE
            else -> null
        }
        run.sinks.forEach { binding ->
            if (target == null || binding.role == target) {
                val accepted = binding.sink.tryEmit(event)
                if (!accepted && event is LogSinkEvent.FileBarrier) {
                    event.completion.completeExceptionally(IllegalStateException("private log sink unavailable"))
                }
            }
        }
    }

    /** Stops accepting after an unexpected processor/dispatcher exit and fails pending barriers. */
    private fun failStream(problem: Throwable) {
        synchronized(lock) {
            if (streamFailure != null) return
            streamFailure = problem
            ingressClosed = true
            raw.close(problem)
            processed.close(problem)
            latestRun?.let { abortSinks(it, "log stream failed") }
        }
        while (true) {
            val event = raw.tryReceive().getOrNull() ?: break
            if (event is RawEvent.FileBarrier) event.completion.completeExceptionally(problem)
        }
        while (true) {
            val event = processed.tryReceive().getOrNull() ?: break
            if (event is ProcessedEvent.ToSink && event.payload is LogSinkEvent.FileBarrier) {
                event.payload.completion.completeExceptionally(problem)
            }
        }
    }

    /** Aborts all sink workers belonging to a failed stream. */
    private fun abortSinks(run: ActiveRun, reason: String) {
        run.sinks.forEach { binding -> binding.sink.abort(reason) }
    }

    /** Publishes a token-isolated O(1) UI view without copying historical rows. */
    private fun publishUiSnapshot(token: Long, rows: LogRowsSnapshot) {
        synchronized(lock) {
            if (latestRun?.token == token && visibleToken == token) {
                mutableState.value = mutableState.value.copy(entries = rows)
            }
        }
    }

    /** @return Non-negative run-relative time from a monotonic clock. */
    private fun elapsedSince(startedAt: Long): Long =
        (System.nanoTime() / 1_000_000L - startedAt).coerceAtLeast(0L)

    /** One accepted-run identity and its independent sink owners. */
    private class ActiveRun(
        val token: Long,
        val startedAt: Long,
        val minimumLevel: LogLevel,
        val request: LogSinkRequest,
        val sinks: List<LogSinkBinding>,
        var terminalEnqueued: Boolean = false,
        var warningPublished: Boolean = false,
    ) {
        val fileSink: LogFileSink = sinks.single { it.role == LogSinkRole.PRIVATE_FILE }.sink as LogFileSink
    }

    /** Raw operations share one FIFO with records, clear, barrier, and terminal. */
    private sealed interface RawEvent {
        data class Start(val run: ActiveRun) : RawEvent
        data class Record(val token: Long, val draft: LogDraft) : RawEvent
        data class UiClear(val token: Long) : RawEvent
        data class FileBarrier(val token: Long, val completion: CompletableDeferred<LogFilePrefix>) : RawEvent
        data class End(val token: Long, val phase: RunSessionPhase) : RawEvent
    }

    /** One immutable processed event is forwarded to each relevant sink without reformatting. */
    private sealed interface ProcessedEvent {
        data class Start(val run: ActiveRun, val payload: LogSinkEvent.Start) : ProcessedEvent
        data class ToSink(val token: Long, val payload: LogSinkEvent) : ProcessedEvent
    }

    /** File wait never runs on the processor, dispatcher, or Flow completion path. */
    private sealed interface FileWait {
        data class Barrier(val completion: CompletableDeferred<LogFilePrefix>) : FileWait
        data class Terminal(val sink: LogFileSink) : FileWait
    }

    /** UI sink owns one append-only array, publishes only fixed-prefix snapshots, and does no file I/O. */
    private class UiSink(
        private val token: Long,
        scope: CoroutineScope,
        private val publish: (Long, LogRowsSnapshot) -> Unit,
    ) : LogSink {
        private val events = Channel<LogSinkEvent>(Channel.UNLIMITED)
        private val rowsLock = Any()
        private var rows = ArrayList<LogRecord>()
        private var revision = 0L
        private val worker = scope.launch {
            for (event in events) {
                when (event) {
                    is LogSinkEvent.Entry -> {
                        val batch = ArrayList<LogRecord>()
                        batch.add(event.record)
                        var control: LogSinkEvent? = null
                        while (true) {
                            val next = events.tryReceive().getOrNull() ?: break
                            if (next !is LogSinkEvent.Entry) {
                                control = next
                                break
                            }
                            batch.add(next.record)
                        }
                        synchronized(rowsLock) { rows.addAll(batch) }
                        publishRows()
                        control?.let(::handleControl)
                    }
                    else -> handleControl(event)
                }
            }
        }

        override fun tryEmit(event: LogSinkEvent): Boolean = events.trySend(event).isSuccess

        override fun abort(reason: String) {
            events.cancel(CancellationException(reason))
            worker.cancel()
        }

        /** Applies a non-entry event at exactly its FIFO position. */
        private fun handleControl(event: LogSinkEvent) {
            when (event) {
                is LogSinkEvent.Start -> Unit
                LogSinkEvent.UiClear -> {
                    synchronized(rowsLock) { rows = ArrayList() }
                    publishRows()
                }
                is LogSinkEvent.End -> publishRows()
                is LogSinkEvent.Entry, is LogSinkEvent.FileBarrier -> Unit
            }
        }

        /** Publishes only O(1) scalar identity and a fixed-size view of the backing array. */
        private fun publishRows() {
            check(revision < Long.MAX_VALUE) { "UI log revision exhausted" }
            revision += 1L
            publish(token, LogRowsSnapshot.fromBacking(rows, rowsLock, token, revision))
        }
    }

    /** Nonblocking enqueue under the run lock; a closed stream is already a failed runtime. */
    private fun enqueue(event: RawEvent) {
        val sent = raw.trySend(event)
        if (sent.isFailure && event is RawEvent.FileBarrier) {
            event.completion.completeExceptionally(IllegalStateException("log stream closed"))
        }
    }

    private companion object {
        private val ACTIVE_PHASES = setOf(RunSessionPhase.Running, RunSessionPhase.Aborting)
    }
}
