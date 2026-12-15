package org.lsposed.lsprivilege.plugin.api

import java.util.Objects

/** Immutable, validated message identity with scalar formatting arguments. */
class PluginMessageRef(namespace: String, key: String, arguments: Map<String, PluginValue>) {
    val namespace: String = ApiValidation.stableCode(namespace, "namespace")
    val key: String = ApiValidation.stableCode(key, "key")
    val arguments: Map<String, PluginValue> = ApiValidation.map(arguments, "arguments").also { values ->
        values.forEach { (name, value) ->
            ApiValidation.stableCode(name, "argument name")
            if (value.tag !in SCALAR_TAGS) {
                throw IllegalArgumentException("message arguments must be scalar values")
            }
        }
    }

    override fun equals(other: Any?): Boolean =
        this === other || other is PluginMessageRef &&
            namespace == other.namespace && key == other.key && arguments == other.arguments

    override fun hashCode(): Int = Objects.hash(namespace, key, arguments)

    override fun toString(): String =
        "PluginMessageRef[namespace=$namespace, key=$key, arguments=$arguments]"

    private companion object {
        val SCALAR_TAGS = setOf(
            PluginValue.Tag.NULL,
            PluginValue.Tag.BOOLEAN,
            PluginValue.Tag.SIGNED,
            PluginValue.Tag.UNSIGNED,
            PluginValue.Tag.DECIMAL,
            PluginValue.Tag.STRING,
            PluginValue.Tag.BYTES,
        )
    }
}
