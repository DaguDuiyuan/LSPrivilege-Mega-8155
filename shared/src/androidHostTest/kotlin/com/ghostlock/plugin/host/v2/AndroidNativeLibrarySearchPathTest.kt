package com.ghostlock.plugin.host.v2

import java.io.File
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

class AndroidNativeLibrarySearchPathTest {
    @Test
    fun androidFactoryInputPreservesOwnerThenDependencyDirectoriesOnly() {
        val owner = Path.of("/frozen/owner/lib")
        val dependency = Path.of("/frozen/dependency/lib")
        val source = ModuleCodeSource(
            RuntimeModuleId("fixture.owner", "main"),
            listOf(Path.of("/frozen/owner/classes.jar")),
            listOf(owner, dependency),
        )

        assertEquals(listOf(owner, dependency).joinToString(File.pathSeparator), androidNativeLibrarySearchPath(source))
    }
}
