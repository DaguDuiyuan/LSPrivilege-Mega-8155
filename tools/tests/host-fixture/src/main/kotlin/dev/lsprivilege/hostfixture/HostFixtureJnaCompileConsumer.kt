package dev.lsprivilege.hostfixture

import com.sun.jna.Library
import com.sun.jna.Pointer
import com.sun.jna.Structure

/** A real plugin fixture proving the SDK alone supplies compile-time JNA types. */
interface HostFixtureJnaBinding : Library {
    fun inspect(pointer: Pointer): Pointer
}

@Structure.FieldOrder("value")
class HostFixtureNativeStructure : Structure() {
    @JvmField
    var value: Long = 0
}
