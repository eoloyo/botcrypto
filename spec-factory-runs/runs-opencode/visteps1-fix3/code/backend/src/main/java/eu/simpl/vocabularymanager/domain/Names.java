package eu.simpl.vocabularymanager.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.regex.Pattern;

/** Names, versions, URIs and dates, with the rules of D19, D37, D49, D58, D73, D91, D112, D130. */
public final class Names {

    public static final Pattern NAME_PATTERN = Pattern.compile("^[A-Z][a-zA-Z0-9]*$");
    public static final Pattern NAME_FILTER_PATTERN = Pattern.compile("^[A-Za-z0-9]+$");
    public static final Pattern DIGITS = Pattern.compile("^[0-9]+$");
    public static final Pattern DATE_PATTERN = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}(T.*)?$");
    public static final int NAME_MIN = 3;
    public static final int NAME_MAX = 64;
    public static final int TEXT_MAX = 1000;
    public static final int MAX_INT = 2_147_483_647;

    private Names() {}

    public static boolean validName(String name) {
        return name != null
                && name.length() >= NAME_MIN
                && name.length() <= NAME_MAX
                && NAME_PATTERN.matcher(name).matches();
    }

    public static boolean validNameFilter(String filter) {
        return filter != null
                && filter.length() >= 1
                && filter.length() <= NAME_MAX
                && NAME_FILTER_PATTERN.matcher(filter).matches();
    }

    /** An integer in a path or query is one or more digits, nothing else (D112), 1..2^31-1 (D91). */
    public static Integer parseInteger(String text, int min, int max) {
        if (text == null || !DIGITS.matcher(text).matches()) {
            return null;
        }
        try {
            long value = Long.parseLong(text);
            if (value < min || value > max) {
                return null;
            }
            return (int) value;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** A JSON integer is a JSON number without fraction or exponent (D112). */
    public static Integer parseJsonInteger(String text) {
        if (text == null || !DIGITS.matcher(text).matches()) {
            return null;
        }
        return parseInteger(text, 1, MAX_INT);
    }

    /** Normalized comparison form of a namespace URI: trailing '#' or '/' removed (D30). */
    public static String normalizeUri(String uri) {
        String result = uri;
        while (result.endsWith("#") || result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    /** Absolute URI with a scheme (RFC 3986), as D73 requires. */
    public static boolean isAbsoluteUri(String uri) {
        if (uri == null || uri.isBlank()) {
            return false;
        }
        try {
            java.net.URI parsed = new java.net.URI(uri);
            return parsed.isAbsolute()
                    && parsed.getScheme() != null
                    && !parsed.getScheme().isBlank();
        } catch (java.net.URISyntaxException e) {
            return false;
        }
    }

    /** Now, UTC to the second, ISO 8601 with 'Z' (D58). */
    public static String nowIso() {
        return DateTimeFormatter.ISO_INSTANT.format(Instant.now().truncatedTo(ChronoUnit.SECONDS));
    }

    public static String isoAt(Instant instant) {
        return DateTimeFormatter.ISO_INSTANT.format(instant.truncatedTo(ChronoUnit.SECONDS));
    }

    public static Instant parseIso(String iso) {
        return Instant.parse(iso);
    }

    /**
     * A date filter value: a date (YYYY-MM-DD) matches the whole UTC day, a date-time matches to the
     * second (D20). A date-time without an offset is read as UTC (D110); an offset beyond 18:00 is
     * invalid (D130). Returns null when the value is not valid.
     */
    public static DateRange parseDateFilter(String value) {
        if (value == null || !DATE_PATTERN.matcher(value).matches()) {
            return null;
        }
        try {
            if (value.length() == 10) {
                LocalDate day = LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE);
                Instant from = day.atStartOfDay().toInstant(ZoneOffset.UTC);
                Instant to = day.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);
                return new DateRange(null, isoAt(from), isoAt(to));
            }
            OffsetDateTime dateTime = parseDateTime(value);
            if (dateTime == null) {
                return null;
            }
            return new DateRange(isoAt(dateTime.toInstant()), null, null);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static OffsetDateTime parseDateTime(String value) {
        String text = value;
        // Offset beyond plus or minus 18:00 is invalid (D130).
        java.util.regex.Matcher m = Pattern.compile("([+-])(\\d{2}):?(\\d{2})$").matcher(text);
        if (m.find()) {
            int hours = Integer.parseInt(m.group(2));
            int minutes = Integer.parseInt(m.group(3));
            if (hours > 18 || (hours == 18 && minutes > 0) || minutes > 59) {
                return null;
            }
        }
        try {
            return OffsetDateTime.parse(text, DateTimeFormatter.ISO_OFFSET_DATE_TIME);
        } catch (DateTimeParseException e) {
            // A date-time without an offset is read as UTC (D110).
            try {
                LocalDateTime local = LocalDateTime.parse(text, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
                return local.atOffset(ZoneOffset.UTC);
            } catch (DateTimeParseException e2) {
                return null;
            }
        }
    }

    /** A date filter: either an exact instant, or a half-open day range [from, to). */
    public record DateRange(String equal, String from, String to) {}
}
