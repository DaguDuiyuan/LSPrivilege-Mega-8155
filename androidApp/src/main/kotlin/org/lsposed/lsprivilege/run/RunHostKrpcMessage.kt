package org.lsposed.lsprivilege.run

import android.os.Parcel
import android.os.Parcelable
import kotlinx.parcelize.Parcelize
import org.lsposed.lsprivilege.logging.rpc.AndroidKrpcPeerMessage

/** Tagged parcel encoding of the two official kRPC transport message variants. */
@Parcelize
data class RunHostKrpcMessage(
    val tag: Int,
    val text: String? = null,
    val bytes: ByteArray? = null,
) : Parcelable {
    fun toPeerMessage(): AndroidKrpcPeerMessage {
        require((tag == STRING && text != null && bytes == null) || (tag == BINARY && text == null && bytes != null)) {
            "invalid kRPC Binder message tag or payload"
        }
        return when (tag) {
            STRING -> AndroidKrpcPeerMessage.Text(requireNotNull(text))
            BINARY -> AndroidKrpcPeerMessage.Bytes(requireNotNull(bytes))
            else -> error("unknown kRPC transport message tag")
        }
    }

    fun parcelDataSize(): Int {
        val parcel = Parcel.obtain()
        return try {
            writeToParcel(parcel, 0)
            parcel.dataSize()
        } finally {
            parcel.recycle()
        }
    }

    companion object {
        const val STRING = 1
        const val BINARY = 2

        fun from(message: AndroidKrpcPeerMessage): RunHostKrpcMessage = when (message) {
            is AndroidKrpcPeerMessage.Text -> RunHostKrpcMessage(STRING, text = message.value)
            is AndroidKrpcPeerMessage.Bytes -> RunHostKrpcMessage(BINARY, bytes = message.value)
        }
    }
}
