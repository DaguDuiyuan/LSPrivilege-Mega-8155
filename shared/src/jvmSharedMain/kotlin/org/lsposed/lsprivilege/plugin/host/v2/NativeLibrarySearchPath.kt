package org.lsposed.lsprivilege.plugin.host.v2

import java.nio.file.Path

internal fun interface NativeLibrarySearchPathConfigurer {
    fun addSearchPath(logicalName: String, directory: Path)
}

internal expect fun platformNativeLibrarySearchPathConfigurer(): NativeLibrarySearchPathConfigurer

internal data class MaterializedNativeLibrary(
    val module: RuntimeModuleId,
    val logicalName: String,
    val file: Path,
)
