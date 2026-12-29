package eu.simpl.vocabulary.web;

import eu.simpl.vocabulary.problem.Issue;
import eu.simpl.vocabulary.problem.Problems;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.Part;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * The strict request checks on top of the framework binding (D21, D49, D52, D91, D112, D137,
 * D168, D169, D195): query parameters parsed from the raw query string so a plus sign stays a
 * plus sign (D168), multipart parts with the decided size and count limits, JSON bodies with
 * unknown-field detection, and the field rules of D37, D56, D73.
 */
@Component
public class RequestSupport {

    public static final Pattern NAME_PATTERN = Pattern.compile("^[A-Z][a-zA-Z0-9]*$");
    public static final Pattern NAME_FILTER_PATTERN = Pattern.compile("^[A-Za-z0-9]+$");
    private static final Pattern DIGITS = Pattern.compile("^[0-9]+$");
    private static final Pattern DATE_OR_DATETIME = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}(T.*)?$");
    private static final long MAX_FILE_BYTES = 5L * 1024 * 1024;
    private static final long MAX_REQUEST_BYTES = 6L * 1024 * 1024;
    private static final long MAX_JSON_BYTES = 1024 * 1024;
    private static final int MAX_PARTS = 64;

    private final ObjectMapper objectMapper;

    public RequestSupport(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    // ------------------------------------------------------------ query string

    /** Parses the raw query string; a plus sign is a plus sign, a space is %20 (D168). */
    public static LinkedHashMap<String, List<String>> parseQuery(String rawQuery) {
        LinkedHashMap<String, List<String>> params = new LinkedHashMap<>();
        if (rawQuery == null || rawQuery.isEmpty()) {
            return params;
        }
        for (String pair : rawQuery.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String name = eq < 0 ? pair : pair.substring(0, eq);
            String value = eq < 0 ? "" : pair.substring(eq + 1);
            params.computeIfAbsent(decode(name), k -> new ArrayList<>()).add(decode(value));
        }
        return params;
    }

    private static String decode(String value) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '%' && i + 2 < value.length()) {
                try {
                    sb.append((char) Integer.parseInt(value.substring(i + 1, i + 3), 16));
                    i += 2;
                    continue;
                } catch (NumberFormatException e) {
                    // Not a hex escape: keep the character as is (D168).
                }
            }
            sb.append(c);
        }
        return sb.toString();
    }

    /**
     * Checks the query parameters of a GET: unknown names and repeated parameters are 400
     * (D21, D52, D138). Returns the single values in request order.
     */
    public LinkedHashMap<String, String> checkQuery(HttpServletRequest request, Set<String> allowed) {
        LinkedHashMap<String, List<String>> parsed = parseQuery(request.getQueryString());
        List<Issue> issues = new ArrayList<>();
        LinkedHashMap<String, String> values = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> entry : parsed.entrySet()) {
            if (!allowed.contains(entry.getKey())) {
                issues.add(Problems.schemaViolation("query", entry.getKey(),
                        "Unknown query parameter '" + entry.getKey() + "'.", entry.getValue().get(0)));
            } else if (entry.getValue().size() > 1) {
                // D138: exactly one issue for a repeated parameter.
                issues.add(Problems.schemaViolation("query", entry.getKey(),
                        "The query parameter '" + entry.getKey() + "' is given more than once.",
                        entry.getValue().get(0)));
            } else {
                values.put(entry.getKey(), entry.getValue().get(0));
            }
        }
        if (!issues.isEmpty()) {
            throw Problems.inputValidation(issues);
        }
        return values;
    }

    /** Any query parameter on a POST, PATCH or DELETE is 400 (D52). */
    public void checkNoQuery(HttpServletRequest request) {
        checkQuery(request, Set.of());
    }

    /** The parameters for the paging links: every parameter but page and pageSize, in request order (D78). */
    public static LinkedHashMap<String, String> linkParams(HttpServletRequest request) {
        LinkedHashMap<String, String> params = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> entry : parseQuery(request.getQueryString()).entrySet()) {
            if (!entry.getKey().equals("page") && !entry.getKey().equals("pageSize")) {
                params.put(entry.getKey(), entry.getValue().get(0));
            }
        }
        return params;
    }

    // ------------------------------------------------------------ path and query values

    public String checkName(String name, String paramName) {
        if (name == null || name.length() < 3 || name.length() > 64 || !NAME_PATTERN.matcher(name).matches()) {
            throw Problems.inputValidation(Problems.schemaViolation("path", paramName,
                    "The name must be 3 to 64 characters and match ^[A-Z][a-zA-Z0-9]*$.", name));
        }
        return name;
    }

    public int checkVersion(String version) {
        if (version == null || !DIGITS.matcher(version).matches()) {
            throw Problems.inputValidation(Problems.schemaViolation("path", "version",
                    "The version must be a positive integer.", version));
        }
        try {
            long v = Long.parseLong(version);
            if (v < 1 || v > Integer.MAX_VALUE) {
                throw Problems.inputValidation(Problems.schemaViolation("path", "version",
                        "The version must be between 1 and 2147483647.", version));
            }
            return (int) v;
        } catch (NumberFormatException e) {
            throw Problems.inputValidation(Problems.schemaViolation("path", "version",
                    "The version must be between 1 and 2147483647.", version));
        }
    }

    public int checkInteger(String value, String name, String in, int min, int max) {
        if (value == null || !DIGITS.matcher(value).matches()) {
            throw Problems.inputValidation(Problems.schemaViolation(in, name,
                    "The value must be an integer.", value));
        }
        try {
            long v = Long.parseLong(value);
            if (v < min || v > max) {
                throw Problems.inputValidation(Problems.schemaViolation(in, name,
                        "The value must be between " + min + " and " + max + ".", value));
            }
            return (int) v;
        } catch (NumberFormatException e) {
            throw Problems.inputValidation(Problems.schemaViolation(in, name,
                    "The value must be between " + min + " and " + max + ".", value));
        }
    }

    /** A date or date-time filter value (D20, D110, D130). Returns from (inclusive) and to (exclusive). */
    public record DateFilter(Instant from, Instant to, Instant exact) {
    }

    public DateFilter checkDateFilter(String value, String name) {
        if (value == null || !DATE_OR_DATETIME.matcher(value).matches()) {
            throw Problems.inputValidation(Problems.schemaViolation("query", name,
                    "The value must be a date (YYYY-MM-DD) or a date-time.", value));
        }
        try {
            if (value.length() == 10) {
                LocalDate date = LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE);
                Instant from = date.atStartOfDay().toInstant(ZoneOffset.UTC);
                Instant to = date.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);
                return new DateFilter(from, to, null);
            }
            Instant exact = parseDateTime(value);
            return new DateFilter(null, null, exact);
        } catch (DateTimeParseException e) {
            throw Problems.inputValidation(Problems.schemaViolation("query", name,
                    "The value is not a valid date or date-time.", value));
        }
    }

    private static Instant parseDateTime(String value) {
        String v = value;
        // D110: a date-time without an offset is read as UTC.
        if (!v.endsWith("Z") && !v.matches(".*[+-]\\d{2}:?\\d{2}$")) {
            return LocalDateTime.parse(v, DateTimeFormatter.ISO_LOCAL_DATE_TIME).toInstant(ZoneOffset.UTC);
        }
        OffsetDateTime odt = OffsetDateTime.parse(v, DateTimeFormatter.ISO_OFFSET_DATE_TIME);
        // D130: an offset beyond plus or minus 18:00 is invalid.
        if (Math.abs(odt.getOffset().getTotalSeconds()) > 18 * 3600) {
            throw new DateTimeParseException("Offset beyond 18:00", v, 0);
        }
        return odt.toInstant().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
    }

    // ------------------------------------------------------------ multipart

    public record Multipart(List<FormPart> parts) {

        public String first(String name) {
            for (FormPart part : parts) {
                if (part.name().equals(name)) {
                    return new String(part.data(), java.nio.charset.StandardCharsets.UTF_8);
                }
            }
            return null;
        }

        public byte[] firstBytes(String name) {
            for (FormPart part : parts) {
                if (part.name().equals(name)) {
                    return part.data();
                }
            }
            return null;
        }

        public List<String> all(String name) {
            List<String> values = new ArrayList<>();
            for (FormPart part : parts) {
                if (part.name().equals(name)) {
                    values.add(new String(part.data(), java.nio.charset.StandardCharsets.UTF_8));
                }
            }
            return values;
        }

        public boolean has(String name) {
            return parts.stream().anyMatch(p -> p.name().equals(name));
        }

        public List<String> names() {
            return parts.stream().map(FormPart::name).toList();
        }
    }

    public record FormPart(String name, byte[] data, String contentType) {
    }

    public Multipart parseMultipart(HttpServletRequest request) {
        List<FormPart> parts = new ArrayList<>();
        long total = 0;
        try {
            for (jakarta.servlet.http.Part part : request.getParts()) {
                // D121: a part with an empty name is ignored.
                if (part.getName() == null || part.getName().isEmpty()) {
                    continue;
                }
                byte[] data = readAll(part.getInputStream(), MAX_REQUEST_BYTES + 1);
                total += data.length;
                parts.add(new FormPart(part.getName(), data, part.getContentType()));
            }
        } catch (IOException | jakarta.servlet.ServletException e) {
            throw Problems.badRequest("The multipart request could not be read.");
        }
        if (request.getContentLengthLong() < 0 && total > MAX_REQUEST_BYTES) {
            throw Problems.requestTooLarge();
        }
        for (FormPart part : parts) {
            if (part.name().equals("vocabularyFile") && part.data().length > MAX_FILE_BYTES) {
                throw Problems.fileTooLarge();
            }
        }
        if (parts.size() > MAX_PARTS) {
            // D169, D110: more than 64 parts, checked before the unknown-field check.
            throw Problems.inputValidation(Problems.schemaViolation("body", "body",
                    "The request has more than 64 parts.", String.valueOf(parts.size())));
        }
        return new Multipart(parts);
    }

    private static byte[] readAll(InputStream in, long max) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        long read = 0;
        int n;
        while ((n = in.read(buffer)) > 0) {
            read += n;
            if (read > max) {
                throw new IOException("too large");
            }
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }

    public void checkUnknownParts(Multipart multipart, Set<String> allowed) {
        List<Issue> issues = new ArrayList<>();
        for (String name : multipart.names()) {
            if (!allowed.contains(name)) {
                issues.add(Problems.schemaViolation("body", name, "Unknown field '" + name + "'.", null));
            }
        }
        if (!issues.isEmpty()) {
            throw Problems.inputValidation(issues);
        }
    }

    /** D195: a single-valued form field given twice is 400, one issue named after the field. */
    public void checkRepeated(Multipart multipart, Set<String> singleValued) {
        List<Issue> issues = new ArrayList<>();
        for (String name : singleValued) {
            long count = multipart.parts().stream().filter(p -> p.name().equals(name)).count();
            if (count > 1) {
                issues.add(Problems.schemaViolation("body", name,
                        "The field '" + name + "' is given more than once.", null));
            }
        }
        if (!issues.isEmpty()) {
            throw Problems.inputValidation(issues);
        }
    }

    // ------------------------------------------------------------ JSON bodies

    public JsonNode parseJson(HttpServletRequest request) {
        byte[] body;
        try {
            body = readAll(request.getInputStream(), MAX_JSON_BYTES + 1);
        } catch (IOException e) {
            throw Problems.jsonBodyTooLarge();
        }
        if (body.length > MAX_JSON_BYTES) {
            throw Problems.jsonBodyTooLarge();
        }
        if (body.length == 0) {
            throw Problems.inputValidation(Problems.schemaViolation("body", "body",
                    "The request body is required.", null));
        }
        try {
            return objectMapper.readTree(body);
        } catch (Exception e) {
            throw Problems.inputValidation(Problems.schemaViolation("body", "body",
                    "The request body is not valid JSON.", null));
        }
    }

    public void checkUnknownFields(JsonNode node, Set<String> allowed) {
        checkUnknownFields(node, allowed, "");
    }

    /** D182, D110: an unknown field inside an array element is named '<array>[<index>].<field>'. */
    public void checkUnknownFields(JsonNode node, Set<String> allowed, String namePrefix) {
        if (node == null || !node.isObject()) {
            throw Problems.inputValidation(Problems.schemaViolation("body", "body",
                    "The request body must be a JSON object.", null));
        }
        List<Issue> issues = new ArrayList<>();
        for (Map.Entry<String, JsonNode> entry : node.properties()) {
            if (!allowed.contains(entry.getKey())) {
                issues.add(Problems.schemaViolation("body", namePrefix + entry.getKey(),
                        "Unknown field '" + entry.getKey() + "'.", null));
            }
        }
        if (!issues.isEmpty()) {
            throw Problems.inputValidation(issues);
        }
    }

    // ------------------------------------------------------------ field rules (D37, D56, D73)

    public String checkNameField(String value) {
        if (value == null) {
            throw Problems.inputValidation(Problems.schemaViolation("body", "name",
                    "The field 'name' is required.", null));
        }
        if (value.length() < 3 || value.length() > 64 || !NAME_PATTERN.matcher(value).matches()) {
            throw Problems.inputValidation(Problems.schemaViolation("body", "name",
                    "The name must be 3 to 64 characters and match ^[A-Z][a-zA-Z0-9]*$.", value));
        }
        return value;
    }

    public String checkDescription(String value, boolean required, String field) {
        if (value == null) {
            if (required) {
                throw Problems.inputValidation(Problems.schemaViolation("body", field,
                        "The field '" + field + "' is required.", null));
            }
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty() && required) {
            throw Problems.inputValidation(Problems.schemaViolation("body", field,
                    "The field '" + field + "' must not be blank.", value));
        }
        if (trimmed.length() > 1000) {
            throw Problems.inputValidation(Problems.schemaViolation("body", field,
                    "The field '" + field + "' must be at most 1000 characters.", null));
        }
        // D148: a blank optional description is treated as absent.
        return trimmed.isEmpty() ? null : trimmed;
    }

    public String checkAbsoluteUri(String value, String field, boolean required) {
        if (value == null) {
            if (required) {
                throw Problems.inputValidation(Problems.schemaViolation("body", field,
                        "The field '" + field + "' is required.", null));
            }
            return null;
        }
        try {
            URI uri = new URI(value);
            if (!uri.isAbsolute() || uri.getScheme() == null) {
                throw new URISyntaxException(value, "not absolute");
            }
        } catch (URISyntaxException e) {
            throw Problems.inputValidation(Problems.schemaViolation("body", field,
                    "The value must be an absolute URI.", value));
        }
        return value;
    }
}
