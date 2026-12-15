package org.lsposed.lsprivilege.plugin.api.v2;

import java.util.Map;
import java.util.Objects;

/** Immutable, validated message identity with scalar formatting arguments. */
public final class PluginMessageRef {
    private final String namespace;
    private final String key;
    private final Map<String, PluginValue> arguments;

    public PluginMessageRef(String namespace, String key, Map<String, PluginValue> arguments) {
        this.namespace = ApiValidation.stableCode(namespace, "namespace");
        this.key = ApiValidation.stableCode(key, "key");
        this.arguments = ApiValidation.map(arguments, "arguments");
        this.arguments.forEach((name, value) -> {
            ApiValidation.stableCode(name, "argument name");
            if (value.tag() != PluginValue.Tag.NULL
                    && value.tag() != PluginValue.Tag.BOOLEAN
                    && value.tag() != PluginValue.Tag.SIGNED
                    && value.tag() != PluginValue.Tag.UNSIGNED
                    && value.tag() != PluginValue.Tag.DECIMAL
                    && value.tag() != PluginValue.Tag.STRING
                    && value.tag() != PluginValue.Tag.BYTES) {
                throw new IllegalArgumentException("message arguments must be scalar values");
            }
        });
    }

    public String namespace() {
        return namespace;
    }

    public String key() {
        return key;
    }

    public Map<String, PluginValue> arguments() {
        return arguments;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (other == null || getClass() != other.getClass()) return false;
        PluginMessageRef that = (PluginMessageRef) other;
        return namespace.equals(that.namespace)
                && key.equals(that.key)
                && arguments.equals(that.arguments);
    }

    @Override
    public int hashCode() {
        return Objects.hash(namespace, key, arguments);
    }

    @Override
    public String toString() {
        return "PluginMessageRef[namespace=" + namespace
                + ", key=" + key
                + ", arguments=" + arguments + "]";
    }
}
