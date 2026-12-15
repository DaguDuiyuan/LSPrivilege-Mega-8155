package org.lsposed.lsprivilege.plugin.api

import org.junit.Assert.assertThrows
import org.junit.Test

class ApiValidationTest {
    @Test
    fun listRejectsNullElementFromUnsafeCast() {
        @Suppress("UNCHECKED_CAST")
        val values = listOf<Any?>(null) as List<PluginValue>

        assertThrows(NullPointerException::class.java) { ApiValidation.list(values, "values") }
        assertThrows(NullPointerException::class.java) { PluginValue.ofList(values) }
    }

    @Test
    fun setRejectsNullElementFromUnsafeCast() {
        @Suppress("UNCHECKED_CAST")
        val values = setOf<Any?>(null) as Set<PluginValue>

        assertThrows(NullPointerException::class.java) { ApiValidation.set(values, "values") }
    }

    @Test
    fun mapRejectsNullKeysAndValuesFromUnsafeCast() {
        @Suppress("UNCHECKED_CAST")
        val nullKey = mapOf<Any?, Any?>(null to PluginValue.nullValue()) as Map<String, PluginValue>
        @Suppress("UNCHECKED_CAST")
        val nullValue = mapOf<Any?, Any?>("key" to null) as Map<String, PluginValue>

        assertThrows(NullPointerException::class.java) { ApiValidation.map(nullKey, "values") }
        assertThrows(NullPointerException::class.java) { ApiValidation.map(nullValue, "values") }
    }
}
