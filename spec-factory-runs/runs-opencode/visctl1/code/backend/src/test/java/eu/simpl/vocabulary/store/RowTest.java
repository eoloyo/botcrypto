package eu.simpl.vocabulary.store;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RowTest {

    @Test
    void getReturnsTheValueOrNullForMissingVars() {
        Row row = new Row(Map.of("a", "1"), Set.of("a"));
        assertEquals("1", row.get("a"));
        assertNull(row.get("b"));
    }

    @Test
    void isIriOnlyForDeclaredIriVars() {
        Row row = new Row(Map.of("a", "http://x", "b", "literal"), Set.of("a"));
        assertTrue(row.isIri("a"));
        assertFalse(row.isIri("b"));
        assertFalse(row.isIri("c"));
    }

    @Test
    void valuesAndIriVarsAreExposedAsRecordAccessors() {
        Map<String, String> values = Map.of("a", "1");
        Set<String> iris = Set.of("a");
        Row row = new Row(values, iris);
        assertEquals(values, row.values());
        assertEquals(iris, row.iriVars());
    }
}
