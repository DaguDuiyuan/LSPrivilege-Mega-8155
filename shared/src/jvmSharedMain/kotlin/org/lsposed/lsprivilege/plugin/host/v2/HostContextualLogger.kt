package org.lsposed.lsprivilege.plugin.host.v2

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import org.apache.logging.log4j.ThreadContext
import org.apache.logging.log4j.message.MessageFactory
import org.apache.logging.log4j.message.ParameterizedMessageFactory
import org.apache.logging.log4j.spi.ExtendedLogger
import org.apache.logging.log4j.spi.ExtendedLoggerWrapper

internal data class PluginLogIdentity(
    val pluginId: String,
    val moduleId: String,
    val runId: String? = null,
    val runGeneration: Long? = null,
) {
    init {
        require(pluginId.isNotBlank() && moduleId.isNotBlank())
        require((runId == null) == (runGeneration == null)) { "run identity must include both id and generation" }
        require(runId == null || runId.isNotBlank())
        require(runGeneration == null || runGeneration >= 0)
    }

    fun reservedContext(): Map<String, String> = buildMap {
        put(PLUGIN_ID, pluginId)
        put(MODULE_ID, moduleId)
        if (runId != null) {
            put(RUN_ID, requireNotNull(runId))
            put(RUN_GENERATION, requireNotNull(runGeneration).toString())
        }
    }

    companion object {
        const val PLUGIN_ID = "lsprivilege.plugin.id"
        const val MODULE_ID = "lsprivilege.module.id"
        const val RUN_ID = "lsprivilege.run.id"
        const val RUN_GENERATION = "lsprivilege.run.generation"
    }
}

/** Owns contextual Logger wrappers for one UI or RUN_SESSION scope. */
internal class HostLoggerScope(
    private val runIdentity: Pair<String, Long>? = null,
) : AutoCloseable {
    private val accepting = AtomicBoolean(true)
    private val loggers = ConcurrentHashMap<Triple<String, String, String>, org.apache.logging.log4j.Logger>()

    fun logger(
        pluginId: String,
        moduleId: String,
        name: String,
        delegate: org.apache.logging.log4j.Logger,
    ): org.apache.logging.log4j.Logger {
        check(accepting.get()) { "plugin logger scope is closed" }
        val identity = PluginLogIdentity(pluginId, moduleId, runIdentity?.first, runIdentity?.second)
        return loggers.computeIfAbsent(Triple(pluginId, moduleId, name)) {
            ContextualLogger(delegate, identity, accepting)
        }
    }

    override fun close() {
        accepting.set(false)
        loggers.clear()
    }
}

private class ContextualLogger(
    delegate: org.apache.logging.log4j.Logger,
    private val identity: PluginLogIdentity,
    private val accepting: AtomicBoolean,
) : ExtendedLoggerWrapper(
    delegate as? ExtendedLogger ?: error("Host loggerProvider must return an ExtendedLogger"),
    delegate.name,
    ParameterizedMessageFactory.INSTANCE as MessageFactory,
) {
    override fun logMessage(
        fqcn: String,
        level: org.apache.logging.log4j.Level,
        marker: org.apache.logging.log4j.Marker?,
        message: org.apache.logging.log4j.message.Message,
        throwable: Throwable?,
    ) {
        if (!accepting.get()) return
        val original = ThreadContext.getImmutableContext()
        try {
            ThreadContext.remove(PluginLogIdentity.RUN_ID)
            ThreadContext.remove(PluginLogIdentity.RUN_GENERATION)
            identity.reservedContext().forEach { (key, value) -> ThreadContext.put(key, value) }
            super.logMessage(fqcn, level, marker, message, throwable)
        } finally {
            ThreadContext.clearMap()
            ThreadContext.putAll(original)
        }
    }
}
