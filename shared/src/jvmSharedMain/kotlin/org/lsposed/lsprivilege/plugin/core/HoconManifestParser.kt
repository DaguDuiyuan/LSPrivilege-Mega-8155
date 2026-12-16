package org.lsposed.lsprivilege.plugin.core

import com.typesafe.config.ConfigException
import com.typesafe.config.ConfigFactory
import com.typesafe.config.ConfigIncludeContext
import com.typesafe.config.ConfigIncluder
import com.typesafe.config.ConfigIncluderClasspath
import com.typesafe.config.ConfigIncluderFile
import com.typesafe.config.ConfigIncluderURL
import com.typesafe.config.ConfigObject
import com.typesafe.config.ConfigParseOptions
import com.typesafe.config.ConfigRenderOptions
import com.typesafe.config.ConfigResolveOptions
import com.typesafe.config.ConfigSyntax
import java.io.File
import java.net.URL
import kotlinx.serialization.json.JsonObject

internal object HoconManifestParser {
    fun parse(source: String): JsonObject = try {
        val json = ConfigFactory.parseString(source, PARSE_OPTIONS)
            .resolve(RESOLVE_OPTIONS)
            .root()
            .render(JSON_RENDER_OPTIONS)
        PluginMetadataCodec.parseJsonObject(json, PLUGIN_MANIFEST_PATH)
    } catch (failure: IllegalArgumentException) {
        throw failure
    } catch (failure: Exception) {
        throw IllegalArgumentException("invalid self-contained $PLUGIN_MANIFEST_PATH", failure)
    }

    private val PARSE_OPTIONS = ConfigParseOptions.defaults()
        .setSyntax(ConfigSyntax.CONF)
        .setAllowMissing(false)
        .setIncluder(RejectingIncluder)
    private val RESOLVE_OPTIONS = ConfigResolveOptions.noSystem().setAllowUnresolved(false)
    private val JSON_RENDER_OPTIONS = ConfigRenderOptions.concise()
        .setComments(false)
        .setOriginComments(false)
        .setJson(true)
        .setShowEnvVariableValues(false)
}

private object RejectingIncluder : ConfigIncluder, ConfigIncluderFile, ConfigIncluderURL, ConfigIncluderClasspath {
    override fun withFallback(fallback: ConfigIncluder): ConfigIncluder = this

    override fun include(context: ConfigIncludeContext, what: String): ConfigObject = reject()

    override fun includeFile(context: ConfigIncludeContext, what: File): ConfigObject = reject()

    override fun includeURL(context: ConfigIncludeContext, what: URL): ConfigObject = reject()

    override fun includeResources(context: ConfigIncludeContext, what: String): ConfigObject = reject()

    private fun reject(): Nothing = throw ConfigException.Generic("$PLUGIN_MANIFEST_PATH must not include external content")
}
