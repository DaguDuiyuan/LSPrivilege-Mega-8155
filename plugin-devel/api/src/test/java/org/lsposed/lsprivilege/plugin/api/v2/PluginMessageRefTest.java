package org.lsposed.lsprivilege.plugin.api.v2;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.Test;

public final class PluginMessageRefTest {
    @Test
    public void immutableValuePreservesAccessorsEqualityAndRecordStyleText() {
        Map<String, PluginValue> source = new LinkedHashMap<>();
        source.put("count", PluginValue.ofSigned(3));
        PluginMessageRef first = new PluginMessageRef("diagnose", "done", source);
        source.clear();
        PluginMessageRef second = new PluginMessageRef(
                "diagnose", "done", Map.of("count", PluginValue.ofSigned(3)));

        assertEquals("diagnose", first.namespace());
        assertEquals("done", first.key());
        assertEquals(Map.of("count", PluginValue.ofSigned(3)), first.arguments());
        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
        assertNotSame(first, second);
        assertTrue(first.toString().startsWith(
                "PluginMessageRef[namespace=diagnose, key=done, arguments={count="));
        assertTrue(first.toString().endsWith("]"));
        assertThrows(UnsupportedOperationException.class,
                () -> first.arguments().put("new", PluginValue.nullValue()));
    }

    @Test
    public void constructorRetainsRecordNullAndStableCodeValidation() {
        assertThrows(NullPointerException.class,
                () -> new PluginMessageRef(null, "done", Map.of()));
        assertThrows(NullPointerException.class,
                () -> new PluginMessageRef("diagnose", null, Map.of()));
        assertThrows(NullPointerException.class,
                () -> new PluginMessageRef("diagnose", "done", null));
        assertThrows(IllegalArgumentException.class,
                () -> new PluginMessageRef("bad code", "done", Map.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new PluginMessageRef("diagnose", "bad key", Map.of()));
    }
}
