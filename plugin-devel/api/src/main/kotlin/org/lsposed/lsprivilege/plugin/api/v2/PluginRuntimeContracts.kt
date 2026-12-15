package org.lsposed.lsprivilege.plugin.api.v2

import org.apache.logging.log4j.Logger
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

data class PluginRuntimeTarget(
    val platform: PluginPlatform,
    val architecture: PluginArchitecture,
    val minimumPlatformVersion: Int?,
) {
    init {
        require(minimumPlatformVersion == null || minimumPlatformVersion >= 0) {
            "minimumPlatformVersion must not be negative"
        }
    }
}

@Serializable
data class PluginCoordinate(
    val groupId: String,
    val pluginId: String,
) {
    init {
        ApiValidation.manifestId(groupId, "groupId")
        ApiValidation.manifestId(pluginId, "pluginId")
    }
}

data class PluginIdentity(
    val coordinate: PluginCoordinate,
    val versionCode: Long,
    val target: PluginRuntimeTarget,
) {
    init {
        require(versionCode >= 0) { "versionCode must not be negative" }
    }
}

data class ModuleIdentity(
    val plugin: PluginIdentity,
    val id: String,
) {
    init {
        ApiValidation.manifestId(id, "module id")
    }
}

class ExtensionPointName<T : Any>(
    val name: String,
    val type: Class<T>,
) {
    init {
        ApiValidation.manifestId(name, "extension point name")
    }
}

interface ExtensionArea {
    fun <T : Any> extensions(point: ExtensionPointName<T>): List<T>
}

interface PluginMessages {
    val locale: StateFlow<String>

    fun message(key: String, arguments: Map<String, PluginValue> = emptyMap()): String
}

interface PluginContext {
    val plugin: PluginIdentity
    val module: ModuleIdentity
    val operations: Operations
    val extensions: ExtensionArea
    val messages: PluginMessages
    val resourceLibrary: ResourceLibrary
    fun logger(name: String): Logger
}

enum class PluginFailurePhase {
    LOAD_CLASS,
    VALIDATE,
    CONSTRUCT,
    CLOSE,
}

class PluginFailure(
    val plugin: PluginIdentity,
    val module: ModuleIdentity,
    val subject: String,
    val phase: PluginFailurePhase,
    val detail: String,
    cause: Throwable? = null,
) : RuntimeException(detail, cause) {
    init {
        require(module.plugin == plugin) { "module must belong to plugin" }
        ApiValidation.stableCode(subject, "failure subject")
        require(detail.isNotBlank()) { "failure detail must not be blank" }
    }
}
