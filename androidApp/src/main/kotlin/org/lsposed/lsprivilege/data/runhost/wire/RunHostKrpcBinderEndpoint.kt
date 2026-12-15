package org.lsposed.lsprivilege.data.runhost.wire

import android.os.IBinder
import org.lsposed.lsprivilege.run.IRunHostKrpcEndpoint
import org.lsposed.lsprivilege.run.RunHostKrpcMessage
import org.lsposed.lsprivilege.logging.rpc.AndroidKrpcPeer
import org.lsposed.lsprivilege.logging.rpc.AndroidKrpcPeerMessage
import org.lsposed.lsprivilege.logging.rpc.AndroidKrpcFailureCode

/** AIDL one-way endpoint adapter used symmetrically by App UID and Shizuku RunHost. */
internal class RunHostKrpcBinderEndpoint(remoteEndpoint: IRunHostKrpcEndpoint? = null) : AndroidKrpcPeer, AutoCloseable {
    private val lock = Any()
    private var remote: IRunHostKrpcEndpoint? = null
    private var receiver: ((AndroidKrpcPeerMessage) -> Unit)? = null
    private var deathHandler: ((Throwable?) -> Unit)? = null
    private var failureHandler: ((Throwable) -> Unit)? = null
    private var closeHandler: (() -> Unit)? = null
    private var remoteBinder: IBinder? = null
    private var deathRecipient: IBinder.DeathRecipient? = null
    private var terminalFailure: Throwable? = null
    private var closed = false

    val binder: IRunHostKrpcEndpoint = object : IRunHostKrpcEndpoint.Stub() {
        override fun send(message: RunHostKrpcMessage) {
            if (message.parcelDataSize() > IBinder.getSuggestedMaxIpcSizeBytes()) {
                failAndClose(
                    IllegalArgumentException("Binder kRPC parcel exceeds suggested transaction size"),
                    AndroidKrpcFailureCode.OVERSIZE,
                )
                return
            }
            val peerMessage = runCatching { message.toPeerMessage() }.getOrElse { failure ->
                failAndClose(failure, AndroidKrpcFailureCode.INVALID_MESSAGE)
                return
            }
            val callback = synchronized(lock) {
                if (terminalFailure != null || closed) return
                receiver
            } ?: return
            runCatching { callback(peerMessage) }.onFailure { failure ->
                failAndClose(failure, AndroidKrpcFailureCode.RECEIVER_FAILURE)
            }
        }

        override fun closeTransport() {
            val callback = synchronized(lock) {
                if (terminalFailure != null || closed) return
                closeHandler
            }
            try {
                callback?.invoke()
            } finally {
                closeLocal()
            }
        }

        override fun failTransport(stableCode: Int) {
            val code = stableCode.takeIf(::isFailureCode) ?: AndroidKrpcFailureCode.TRANSPORT_FAILURE
            val failure = IllegalStateException("Remote kRPC transport failure code=$code")
            val callback = synchronized(lock) {
                if (terminalFailure != null || closed) return
                terminalFailure = failure
                failureHandler
            }
            closeLocal()
            callback?.invoke(failure)
        }
    }

    init {
        remoteEndpoint?.let(::connect)
    }

    fun connect(remoteEndpoint: IRunHostKrpcEndpoint) {
        val remoteBinder = remoteEndpoint.asBinder()
        synchronized(lock) { remote = remoteEndpoint }
        val death = IBinder.DeathRecipient {
            synchronized(lock) { deathHandler }?.invoke(IllegalStateException("RunHost kRPC peer died"))
        }
        remoteBinder.linkToDeath(death, 0)
        synchronized(lock) {
            this.remoteBinder = remoteBinder
            deathRecipient = death
        }
    }

    override fun send(message: AndroidKrpcPeerMessage) {
        val endpoint = synchronized(lock) { remote }
            ?: error("RunHost kRPC Binder endpoint is not connected")
        val parcel = RunHostKrpcMessage.from(message)
        require(parcel.parcelDataSize() <= IBinder.getSuggestedMaxIpcSizeBytes()) {
            "Binder kRPC parcel exceeds suggested transaction size"
        }
        endpoint.send(parcel)
    }

    override fun receiveWith(receiver: (AndroidKrpcPeerMessage) -> Unit) {
        synchronized(lock) { this.receiver = receiver }
    }

    override fun onDeath(handler: (Throwable?) -> Unit) {
        val failure = synchronized(lock) {
            deathHandler = handler
            terminalFailure
        }
        if (failure != null) handler(failure)
    }

    override fun onFailure(handler: (Throwable) -> Unit) {
        val failure = synchronized(lock) {
            failureHandler = handler
            terminalFailure
        }
        if (failure != null) handler(failure)
    }

    override fun onClose(handler: () -> Unit) {
        val alreadyClosed = synchronized(lock) {
            closeHandler = handler
            closed
        }
        if (alreadyClosed) handler()
    }

    override fun close(cause: Throwable?, failureCode: Int) {
        val endpoint = synchronized(lock) { remote }
        try {
            if (cause == null) endpoint?.closeTransport()
            else endpoint?.failTransport(
                failureCode.takeIf(::isFailureCode) ?: AndroidKrpcFailureCode.TRANSPORT_FAILURE,
            )
        } finally {
            closeLocal()
        }
    }

    override fun closeRemote() = closeLocal()

    override fun parcelSize(message: AndroidKrpcPeerMessage): Int = RunHostKrpcMessage.from(message).parcelDataSize()

    override fun close() = close(null, AndroidKrpcFailureCode.TRANSPORT_FAILURE)

    private fun closeLocal() {
        val (binder, recipient) = synchronized(lock) {
            if (closed) return
            closed = true
            val linked = remoteBinder to deathRecipient
            remoteBinder = null
            deathRecipient = null
            remote = null
            receiver = null
            deathHandler = null
            failureHandler = null
            closeHandler = null
            linked
        }
        if (binder != null && recipient != null) runCatching { binder.unlinkToDeath(recipient, 0) }
    }

    private fun failAndClose(
        failure: Throwable,
        stableCode: Int = AndroidKrpcFailureCode.TRANSPORT_FAILURE,
    ) {
        val (handler, endpoint) = synchronized(lock) {
            if (terminalFailure != null || closed) return
            terminalFailure = failure
            failureHandler to remote
        }
        try {
            endpoint?.failTransport(stableCode.takeIf(::isFailureCode) ?: AndroidKrpcFailureCode.TRANSPORT_FAILURE)
        } finally {
            closeLocal()
            handler?.invoke(failure)
        }
    }

    private fun isFailureCode(code: Int): Boolean =
        code in AndroidKrpcFailureCode.OVERSIZE..AndroidKrpcFailureCode.TRANSPORT_FAILURE
}
