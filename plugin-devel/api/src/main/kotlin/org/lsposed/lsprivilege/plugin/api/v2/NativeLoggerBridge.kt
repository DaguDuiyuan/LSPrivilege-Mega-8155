package org.lsposed.lsprivilege.plugin.api.v2

import java.io.InputStream
import java.io.FileInputStream
import java.nio.charset.StandardCharsets
import org.apache.logging.log4j.Level
import org.apache.logging.log4j.Logger

/** Optional bridge from caller-owned native callback/FD log sources into a caller's Logger. */
public object NativeLoggerBridge {
    public const val MAX_FD_LINE_BYTES: Int = 4096

    /** Delivers one native callback event; neither the Logger nor callback context is retained. */
    @JvmStatic
    public fun emit(
        logger: Logger,
        level: Int,
        file: String?,
        line: Int,
        message: String,
    ) {
        require(line >= 0) { "native source line must be nonnegative" }
        val resolvedLevel = when (level) {
            0 -> Level.TRACE
            1 -> Level.DEBUG
            2 -> Level.INFO
            3 -> Level.WARN
            4 -> Level.ERROR
            else -> Level.INFO
        }
        val source = file?.substringAfterLast('/')?.takeIf(String::isNotBlank)?.let { "$it:$line " }.orEmpty()
        logger.log(resolvedLevel, source + message)
    }

    /**
     * Reads caller supplied FD bytes as bounded newline records and emits each record to logger.
     * The InputStream/FD stays caller-owned and is never closed by this method.
     * @return number of accepted log lines; overlong lines are discarded as a whole.
     */
    @JvmStatic
    public fun readFdLines(input: InputStream, logger: Logger): Int {
        var count = 0
        val line = ByteArray(MAX_FD_LINE_BYTES)
        var size = 0
        var overflow = false
        while (true) {
            val value = input.read()
            if (value < 0) {
                if (size > 0 && !overflow) count += emitFdLine(logger, line, size)
                return count
            }
            if (value == '\n'.code) {
                if (!overflow && size > 0) count += emitFdLine(logger, line, size)
                size = 0
                overflow = false
            } else if (!overflow) {
                if (size == line.size) {
                    overflow = true
                    size = 0
                } else {
                    line[size++] = value.toByte()
                }
            }
        }
    }

    /**
     * Convenience entry for a FileInputStream already created by the caller for its FD.
     * The stream stays open and caller-owned; the caller must join this synchronous read before
     * closing its FD or the associated PluginContext logger scope.
     */
    @JvmStatic
    public fun readFd(input: FileInputStream, logger: Logger): Int = readFdLines(input as InputStream, logger)

    private fun emitFdLine(logger: Logger, bytes: ByteArray, size: Int): Int {
        val value = String(bytes, 0, size, StandardCharsets.UTF_8).trimEnd('\r')
        val parsed = FD_LEVEL.matchEntire(value)
        if (parsed == null) {
            logger.info(value)
        } else {
            val level = when (parsed.groupValues[1]) {
                "V" -> Level.TRACE
                "D" -> Level.DEBUG
                "I" -> Level.INFO
                "W" -> Level.WARN
                "E" -> Level.ERROR
                else -> Level.INFO
            }
            logger.log(level, parsed.groupValues[2])
        }
        return 1
    }

    private val FD_LEVEL = Regex("^\\[([VDIWE])/[^]]*]\\s?(.*)$")
}
