package org.lsposed.lsprivilege.plugin.host.v2

import com.sun.jna.NativeLibrary
import java.nio.file.Path

internal actual fun platformNativeLibrarySearchPathConfigurer(): NativeLibrarySearchPathConfigurer =
    NativeLibrarySearchPathConfigurer { logicalName, directory ->
        NativeLibrary.addSearchPath(logicalName, directory.toString())
    }
