package eu.simpl.vocabularymanager.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class NamesTest {

    @Test
    void validNameAcceptsPatternAndLength() {
        assertTrue(Names.validName("Abc"));
        assertTrue(Names.validName("A1b2"));
        assertTrue(Names.validName("A".repeat(64)));
        assertFalse(Names.validName(null));
        assertFalse(Names.validName("Ab"));
        assertFalse(Names.validName("A".repeat(65)));
        assertFalse(Names.validName("abc"));
        assertFalse(Names.validName("1Ab"));
        assertFalse(Names.validName("A-b"));
        assertFalse(Names.validName(""));
    }

    @Test
    void validNameFilterAcceptsAlphanumeric() {
        assertTrue(Names.validNameFilter("a"));
        assertTrue(Names.validNameFilter("Ab9"));
        assertTrue(Names.validNameFilter("a".repeat(64)));
        assertFalse(Names.validNameFilter(null));
        assertFalse(Names.validNameFilter(""));
        assertFalse(Names.validNameFilter("a".repeat(65)));
        assertFalse(Names.validNameFilter("a-b"));
        assertFalse(Names.validNameFilter("a b"));
    }

    @Test
    void parseIntegerBoundsAndFormat() {
        assertEquals(5, Names.parseInteger("5", 1, 10));
        assertEquals(1, Names.parseInteger("1", 1, 10));
        assertEquals(10, Names.parseInteger("10", 1, 10));
        assertNull(Names.parseInteger(null, 1, 10));
        assertNull(Names.parseInteger("", 1, 10));
        assertNull(Names.parseInteger("0", 1, 10));
        assertNull(Names.parseInteger("11", 1, 10));
        assertNull(Names.parseInteger("-5", 1, 10));
        assertNull(Names.parseInteger("5.0", 1, 10));
        assertNull(Names.parseInteger("abc", 1, 10));
        assertNull(Names.parseInteger("99999999999999999999", 1, 10));
    }

    @Test
    void parseJsonIntegerUsesOneToMaxInt() {
        assertEquals(5, Names.parseJsonInteger("5"));
        assertEquals(Names.MAX_INT, Names.parseJsonInteger("2147483647"));
        assertNull(Names.parseJsonInteger("0"));
        assertNull(Names.parseJsonInteger("2147483648"));
        assertNull(Names.parseJsonInteger("5.0"));
        assertNull(Names.parseJsonInteger(null));
    }

    @Test
    void normalizeUriStripsTrailingDelimiters() {
        assertEquals("http://x", Names.normalizeUri("http://x/#"));
        assertEquals("http://x", Names.normalizeUri("http://x//"));
        assertEquals("http://x", Names.normalizeUri("http://x/"));
        assertEquals("http://x", Names.normalizeUri("http://x"));
        assertEquals("http://x/a#b", Names.normalizeUri("http://x/a#b"));
    }

    @Test
    void isAbsoluteUriRequiresScheme() {
        assertTrue(Names.isAbsoluteUri("http://example.com/x"));
        assertTrue(Names.isAbsoluteUri("urn:isbn:123"));
        assertFalse(Names.isAbsoluteUri(null));
        assertFalse(Names.isAbsoluteUri(""));
        assertFalse(Names.isAbsoluteUri("   "));
        assertFalse(Names.isAbsoluteUri("/relative/path"));
        assertFalse(Names.isAbsoluteUri("http://exa mple.com"));
    }

    @Test
    void nowIsoIsUtcToTheSecond() {
        String now = Names.nowIso();
        assertTrue(now.endsWith("Z"));
        assertEquals(20, now.length());
        assertNotNull(Names.parseIso(now));
    }

    @Test
    void isoAtTruncatesToSeconds() {
        assertEquals("1970-01-01T00:00:00Z", Names.isoAt(Instant.ofEpochSecond(0)));
        assertEquals("2025-01-15T10:30:00Z", Names.isoAt(Instant.parse("2025-01-15T10:30:00.123456789Z")));
    }

    @Test
    void parseIsoReadsInstant() {
        assertEquals(Instant.parse("2025-01-15T10:30:00Z"), Names.parseIso("2025-01-15T10:30:00Z"));
    }

    @Test
    void parseDateFilterDateCoversWholeDay() {
        Names.DateRange range = Names.parseDateFilter("2025-01-15");
        assertNotNull(range);
        assertNull(range.equal());
        assertEquals("2025-01-15T00:00:00Z", range.from());
        assertEquals("2025-01-16T00:00:00Z", range.to());
    }

    @Test
    void parseDateFilterDateTimeWithOffset() {
        Names.DateRange range = Names.parseDateFilter("2025-01-15T10:30:00+05:00");
        assertNotNull(range);
        assertEquals("2025-01-15T05:30:00Z", range.equal());
        assertNull(range.from());
        assertNull(range.to());
    }

    @Test
    void parseDateFilterDateTimeWithoutOffsetReadsAsUtc() {
        Names.DateRange range = Names.parseDateFilter("2025-01-15T10:30:00");
        assertNotNull(range);
        assertEquals("2025-01-15T10:30:00Z", range.equal());
    }

    @Test
    void parseDateFilterAcceptsOffsetUpToEighteenHours() {
        Names.DateRange range = Names.parseDateFilter("2025-01-15T10:30:00+18:00");
        assertNotNull(range);
        assertEquals("2025-01-14T16:30:00Z", range.equal());
    }

    @Test
    void parseDateFilterRejectsInvalidValues() {
        assertNull(Names.parseDateFilter(null));
        assertNull(Names.parseDateFilter("not-a-date"));
        assertNull(Names.parseDateFilter("2025-13-45"));
        assertNull(Names.parseDateFilter("2025-01-15T10:30:00+19:00"));
        assertNull(Names.parseDateFilter("2025-01-15T10:30:00+18:30"));
        assertNull(Names.parseDateFilter("2025-01-15T10:30:00+05:99"));
        assertNull(Names.parseDateFilter("2025-01-15T25:00:00Z"));
    }

    @Test
    void parseDateFilterAcceptsAHourOnlyOffset() {
        Names.DateRange range = Names.parseDateFilter("2025-01-15T10:30:00+05");
        assertNotNull(range);
        assertEquals("2025-01-15T05:30:00Z", range.equal());
    }
}
