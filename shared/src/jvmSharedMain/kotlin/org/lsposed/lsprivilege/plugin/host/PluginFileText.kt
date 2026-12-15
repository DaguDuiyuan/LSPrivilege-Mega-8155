package org.lsposed.lsprivilege.plugin.host

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path

/** Reads UTF-8 using java.nio APIs available on the Android minSdk as well as the JVM. */
internal fun Path.readUtf8Text(): String = String(Files.readAllBytes(this), StandardCharsets.UTF_8)
