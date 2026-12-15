package org.lsposed.lsprivilege.data.runhost.wire

import android.system.Os
import android.system.OsConstants
import android.os.IBinder
import org.lsposed.lsprivilege.core.runhost.RunHostCode
import org.lsposed.lsprivilege.core.runhost.RunHostIdentity
import org.lsposed.lsprivilege.core.runhost.RunHostProtocol
import org.lsposed.lsprivilege.data.runhost.RunHostEvents
import org.lsposed.lsprivilege.data.runhost.RunHostSession
import org.lsposed.lsprivilege.data.runhost.ExecutionPreparationInput
import org.lsposed.lsprivilege.run.IRunHostCallback
import org.lsposed.lsprivilege.run.IRunHostKrpcEndpoint
import org.lsposed.lsprivilege.run.RunHostRequest
import org.lsposed.lsprivilege.run.RunHostSnapshotReply
import org.lsposed.lsprivilege.run.RunExecutionPreparation
import android.os.ParcelFileDescriptor
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption

/** Shared AIDL/Parcel endpoint that delegates all business state to one controller. */
internal class RunHostBinderEndpoint(
    private val session: RunHostSession,
    private val afterExecutionDuplicate: (OwnedExecutionInputs) -> Unit = {},
    private val beforeExecutionBorrowClose: () -> Unit = {},
) {
    private var mode = SessionMode.UNDECIDED

    fun openKrpcEndpoint(
        runId: String,
        generation: Long,
        appEndpoint: IRunHostKrpcEndpoint,
    ): IRunHostKrpcEndpoint? {
        val identity = identityOrNull(runId, generation) ?: return null
        val endpoint = RunHostKrpcBinderEndpoint(appEndpoint)
        val code = session.openLogging(identity, endpoint)
        if (code == RunHostCode.OK) return endpoint.binder
        endpoint.close()
        return null
    }

    fun setCallback(
        runId: String,
        generation: Long,
        callback: IRunHostCallback,
    ): Int {
        val identity = identityOrNull(runId, generation) ?: return RunHostCode.INVALID_REQUEST.wireValue
        return session.setCallback(identity, BinderEventSink(callback)).wireValue
    }

    fun prepare(request: RunHostRequest): Int {
        return try {
            synchronized(this) {
                if (mode == SessionMode.EXECUTION_V2) return RunHostCode.BAD_STATE.wireValue
                mode = SessionMode.LEGACY_V1
            }
            val parcelBytes = runCatching { request.parcelDataSize() }
                .getOrElse { return RunHostCode.INVALID_REQUEST.wireValue }
            if (parcelBytes > RunHostProtocol.MAX_REQUEST_PARCEL_BYTES) {
                return RunHostCode.LIMIT_EXCEEDED.wireValue
            }
            val model = runCatching { request.toModel() }
                .getOrElse { return RunHostCode.INVALID_REQUEST.wireValue }
            session.prepare(model) { request.duplicateDescriptors(model) }.wireValue
        } finally {
            request.closeDecodedDescriptors()
        }
    }

    fun prepareExecution(request: RunExecutionPreparation): Int = try {
        if (runCatching { request.parcelDataSize() }.getOrElse { return RunHostCode.INVALID_REQUEST.wireValue } >
            IBinder.getSuggestedMaxIpcSizeBytes()
        ) return RunHostCode.LIMIT_EXCEEDED.wireValue
        val identity = identityOrNull(request.runId, request.generation)
            ?: return RunHostCode.INVALID_REQUEST.wireValue
        synchronized(this) {
            if (mode == SessionMode.LEGACY_V1) return RunHostCode.BAD_STATE.wireValue
            mode = SessionMode.EXECUTION_V2
        }
        val descriptor = request.descriptor ?: return RunHostCode.INVALID_REQUEST.wireValue
        val decoded = request.inputs ?: return RunHostCode.INVALID_REQUEST.wireValue
        val owned = ArrayList<OwnedExecutionInput>(decoded.size)
        try {
            decoded.forEach { input ->
                val fd = requireNotNull(input.fd)
                val flags = Os.fcntlInt(fd.fileDescriptor, OsConstants.F_GETFL, 0)
                val stat = Os.fstat(fd.fileDescriptor)
                requireReadOnlyRegularPluginArchiveFacts(flags, stat.st_mode)
                owned += OwnedExecutionInput(
                    requireNotNull(input.fileId), input.byteCount, requireNotNull(input.sha256), fd.dup(),
                )
            }
        } catch (_: Throwable) {
            owned.asReversed().forEach { runCatching { it.descriptor.close() } }
            return RunHostCode.INVALID_REQUEST.wireValue
        }
        val inputs = OwnedExecutionInputs(owned)
        try {
            afterExecutionDuplicate(inputs)
            runCatching { session.prepareExecution(identity, descriptor, inputs.borrowed()) }
                .getOrElse { RunHostCode.INTERNAL_CONTRACT_FAILURE }
                .wireValue
        } finally {
            try {
                beforeExecutionBorrowClose()
            } finally {
                inputs.close()
                runCatching { session.executionPreparationCallClosed() }
            }
        }
    } finally {
        request.closeDecodedExecutionInputs()
    }

    fun start(runId: String, generation: Long): Int {
        val identity = identityOrNull(runId, generation) ?: return RunHostCode.INVALID_REQUEST.wireValue
        return session.start(identity).wireValue
    }

    fun getSnapshot(runId: String, generation: Long): RunHostSnapshotReply {
        val identity = identityOrNull(runId, generation)
            ?: return reply(RunHostCode.INVALID_REQUEST, null)
        val result = session.snapshot(identity)
        if (result.code != RunHostCode.OK) return reply(result.code, null)
        val bounded = runCatching { checkNotNull(result.snapshot).toBoundedWire() }
            .getOrElse { return reply(RunHostCode.INTERNAL_CONTRACT_FAILURE, null) }
        return RunHostSnapshotReply().also { wire ->
            wire.code = RunHostCode.OK.wireValue
            wire.snapshot = bounded
        }
    }

    fun cancel(runId: String, generation: Long): Int {
        val identity = identityOrNull(runId, generation) ?: return RunHostCode.INVALID_REQUEST.wireValue
        return session.cancel(identity).wireValue
    }

    fun requestClose(runId: String, generation: Long): Int {
        val identity = identityOrNull(runId, generation) ?: return RunHostCode.INVALID_REQUEST.wireValue
        return session.requestClose(identity).wireValue
    }

    /** Parses a compound identity without throwing through Binder. */
    private fun identityOrNull(runId: String, generation: Long): RunHostIdentity? =
        runCatching { RunHostIdentity(runId, generation) }.getOrNull()

    /** Returns one generated reply with the stable OK/non-null invariant. */
    private fun reply(code: RunHostCode, model: org.lsposed.lsprivilege.core.runhost.RunHostSnapshotModel?): RunHostSnapshotReply =
        RunHostSnapshotReply().also { wire ->
            wire.code = code.wireValue
            wire.snapshot = model?.toBoundedWire()
        }

    /** Adapts one generated Binder callback to the transport-neutral event sink. */
    private class BinderEventSink(
        private val callback: IRunHostCallback,
    ) : RunHostEvents {
        override fun onTerminal(snapshot: org.lsposed.lsprivilege.core.runhost.RunHostSnapshotModel): Boolean =
            publishTerminal(snapshot)

        private fun publishTerminal(snapshot: org.lsposed.lsprivilege.core.runhost.RunHostSnapshotModel): Boolean = runCatching {
            callback.onTerminal(snapshot.toBoundedWire())
            true
        }.getOrDefault(false)
    }
}

internal fun RunExecutionPreparation.closeDecodedExecutionInputs() {
    inputs.orEmpty().asReversed().forEach { input ->
        runCatching {
            val descriptor = input.fd
            input.fd = null
            descriptor?.close()
        }
    }
}

private enum class SessionMode { UNDECIDED, LEGACY_V1, EXECUTION_V2 }

internal data class OwnedExecutionInput(
    val fileId: String,
    val byteCount: Long,
    val sha256: String,
    val descriptor: ParcelFileDescriptor,
)

internal class OwnedExecutionInputs(val values: List<OwnedExecutionInput>) : AutoCloseable {
    fun borrowed(): List<ExecutionPreparationInput> = values.map { input ->
        ExecutionPreparationInput(input.fileId, input.byteCount, input.sha256) { target -> input.copyTo(target) }
    }

    override fun close() = values.asReversed().forEach { runCatching { it.descriptor.close() } }

    private fun OwnedExecutionInput.copyTo(target: Path) {
        Files.newOutputStream(target, StandardOpenOption.CREATE_NEW).use { output ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var offset = 0L
            while (true) {
                val read = Os.pread(descriptor.fileDescriptor, buffer, 0, buffer.size, offset)
                if (read <= 0) break
                output.write(buffer, 0, read)
                offset += read
            }
        }
    }
}
