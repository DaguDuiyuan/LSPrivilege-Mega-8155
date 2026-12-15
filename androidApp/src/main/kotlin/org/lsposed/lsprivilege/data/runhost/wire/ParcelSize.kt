package org.lsposed.lsprivilege.data.runhost.wire

import android.os.Parcel
import android.os.Parcelable

/** Measures the actual Parcelable data size without marshalling or closing embedded descriptors. */
internal fun Parcelable.parcelDataSize(): Int {
    val parcel = Parcel.obtain()
    return try {
        writeToParcel(parcel, 0)
        parcel.dataSize()
    } finally {
        parcel.recycle()
    }
}
