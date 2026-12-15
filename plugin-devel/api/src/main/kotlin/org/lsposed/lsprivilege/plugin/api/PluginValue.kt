package org.lsposed.lsprivilege.plugin.api

import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.util.Collections
import java.util.LinkedHashMap
import java.util.Objects
import java.util.regex.Pattern

class PluginValue private constructor(val tag: Tag, private val value: Any?) {
    enum class Tag {
        NULL,
        BOOLEAN,
        SIGNED,
        UNSIGNED,
        DECIMAL,
        STRING,
        BYTES,
        LIST,
        OBJECT,
    }

    private fun require(expected: Tag): Any? {
        if (tag != expected) throw IllegalStateException("expected $expected but was $tag")
        return value
    }

    fun booleanValue(): Boolean = require(Tag.BOOLEAN) as Boolean
    fun signedValue(): Long = require(Tag.SIGNED) as Long
    fun unsignedBits(): Long = require(Tag.UNSIGNED) as Long
    fun decimalValue(): String = require(Tag.DECIMAL) as String
    fun stringValue(): String = require(Tag.STRING) as String
    fun bytesValue(): ByteArray = (require(Tag.BYTES) as ByteArray).clone()
    internal fun byteValueLength(): Int = (require(Tag.BYTES) as ByteArray).size
    @Suppress("UNCHECKED_CAST")
    fun listValue(): List<PluginValue> = require(Tag.LIST) as List<PluginValue>
    @Suppress("UNCHECKED_CAST")
    fun objectValue(): Map<String, PluginValue> = require(Tag.OBJECT) as Map<String, PluginValue>

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PluginValue || tag != other.tag) return false
        return if (tag == Tag.BYTES) (value as ByteArray).contentEquals(other.value as ByteArray)
        else value == other.value
    }

    override fun hashCode(): Int =
        if (tag == Tag.BYTES) (value as ByteArray).contentHashCode() else Objects.hash(tag, value)

    companion object {
        private val DECIMAL = Pattern.compile("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?")
        private val NULL: PluginValue = PluginValue(Tag.NULL, null)

        fun nullValue(): PluginValue = NULL
        fun ofBoolean(value: Boolean): PluginValue = PluginValue(Tag.BOOLEAN, value)
        fun ofSigned(value: Long): PluginValue = PluginValue(Tag.SIGNED, value)
        fun ofUnsigned(unsignedBits: Long): PluginValue = PluginValue(Tag.UNSIGNED, unsignedBits)

        fun ofDecimal(canonicalDecimal: String): PluginValue {
            ApiValidation.nonNull(canonicalDecimal, "canonicalDecimal")
            if (!DECIMAL.matcher(canonicalDecimal).matches()) {
                throw IllegalArgumentException("invalid decimal grammar")
            }
            val parsed = BigDecimal(canonicalDecimal)
            val normalized = if (parsed.signum() == 0) "0" else parsed.stripTrailingZeros().toPlainString()
            return PluginValue(Tag.DECIMAL, normalized)
        }

        fun ofString(value: String): PluginValue = PluginValue(Tag.STRING, ApiValidation.string(value, "value"))

        fun ofBytes(value: ByteArray): PluginValue = PluginValue(Tag.BYTES, ApiValidation.nonNull(value, "value").clone())

        fun ofList(value: List<PluginValue>): PluginValue = PluginValue(Tag.LIST, ApiValidation.list(value, "value"))

        fun ofObject(value: Map<String, PluginValue>): PluginValue {
            val checked = ApiValidation.nonNull(value, "value")
            val entries = checked.entries.toMutableList()
            entries.forEach { (key, entryValue) ->
                ApiValidation.text(key, "object key")
                ApiValidation.nonNull(entryValue, "object value")
            }
            entries.sortWith { left, right -> compareUtf8(left.key, right.key) }
            val ordered = LinkedHashMap<String, PluginValue>()
            entries.forEach { (key, entryValue) ->
                ordered[key] = entryValue
            }
            return PluginValue(Tag.OBJECT, Collections.unmodifiableMap(ordered))
        }

        private fun compareUtf8(left: String, right: String): Int {
            val leftBytes = left.toByteArray(StandardCharsets.UTF_8)
            val rightBytes = right.toByteArray(StandardCharsets.UTF_8)
            val common = minOf(leftBytes.size, rightBytes.size)
            for (index in 0 until common) {
                val comparison = leftBytes[index].toUByte().compareTo(rightBytes[index].toUByte())
                if (comparison != 0) return comparison
            }
            return leftBytes.size.compareTo(rightBytes.size)
        }
    }
}
