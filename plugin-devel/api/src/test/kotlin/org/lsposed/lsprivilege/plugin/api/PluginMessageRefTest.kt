package org.lsposed.lsprivilege.plugin.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginMessageRefTest {
    @Test
    fun immutableValuePreservesAccessorsEqualityAndRecordStyleText() {
        val source = linkedMapOf("count" to PluginValue.ofSigned(3))
        val first = PluginMessageRef("diagnose", "done", source)
        source.clear()
        val second = PluginMessageRef("diagnose", "done", mapOf("count" to PluginValue.ofSigned(3)))

        assertEquals("diagnose", first.namespace)
        assertEquals("done", first.key)
        assertEquals(mapOf("count" to PluginValue.ofSigned(3)), first.arguments)
        assertEquals(first, second)
        assertEquals(first.hashCode(), second.hashCode())
        assertNotSame(first, second)
        assertTrue(first.toString().startsWith("PluginMessageRef[namespace=diagnose, key=done, arguments={count="))
        assertTrue(first.toString().endsWith("]"))
        assertThrows(UnsupportedOperationException::class.java) {
            @Suppress("UNCHECKED_CAST")
            (first.arguments as MutableMap<String, PluginValue>)["new"] = PluginValue.nullValue()
        }
    }

    @Test
    fun constructorRetainsStableCodeValidation() {
        assertThrows(IllegalArgumentException::class.java) {
            PluginMessageRef("bad code", "done", emptyMap())
        }
        assertThrows(IllegalArgumentException::class.java) {
            PluginMessageRef("diagnose", "bad key", emptyMap())
        }
    }
}
