package eu.simpl.vocabularymanager.api;

import eu.simpl.vocabularymanager.config.PartCounter;
import eu.simpl.vocabularymanager.config.PartCountingValve;
import eu.simpl.vocabularymanager.domain.Names;
import eu.simpl.vocabularymanager.error.ProblemException;
import eu.simpl.vocabularymanager.error.ProblemIssue;
import eu.simpl.vocabularymanager.error.Problems;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.Part;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Request reading and validation helpers shared by the controllers. */
public final class ApiSupport {

    public static final long FILE_LIMIT = 5_242_880; // 5 MB on the vocabularyFile part (D15)
    public static final long JSON_LIMIT = 1_048_576; // 1 MB JSON body (D110, D150)
    public static final int MAX_PARTS = 64; // D169

    private ApiSupport() {}

    public record QueryParam(String name, String value) {}

    /**
     * The query string as ordered, decoded parameters. A '+' is a plus sign, not a space (D168);
     * percent decoding is UTF-8.
     */
    public static List<QueryParam> queryParams(HttpServletRequest request) {
        String raw = request.getQueryString();
        List<QueryParam> params = new ArrayList<>();
        if (raw == null || raw.isEmpty()) {
            return params;
        }
        for (String pair : raw.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String rawName = eq < 0 ? pair : pair.substring(0, eq);
            String rawValue = eq < 0 ? "" : pair.substring(eq + 1);
            params.add(new QueryParam(decode(rawName), decode(rawValue)));
        }
        return params;
    }

    static String decode(String raw) {
        try {
            // URLDecoder treats '+' as space; pre-escape it so a plus stays a plus (D168).
            return URLDecoder.decode(raw.replace("+", "%2B"), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw Problems.firewallBadRequest();
        }
    }

    static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    /**
     * Unknown query parameters and repeated parameters give 400 with one issue each (D21, D52,
     * D138). Any query parameter on a POST, PATCH or DELETE is unknown (D52).
     */
    public static void checkQueryParams(List<QueryParam> params, List<String> allowed) {
        List<ProblemIssue> issues = new ArrayList<>();
        Map<String, Integer> seen = new LinkedHashMap<>();
        for (QueryParam param : params) {
            if (!allowed.contains(param.name())) {
                issues.add(ProblemIssue.schemaViolation(
                        "query", param.name(), "Unknown query parameter '" + param.name() + "'.", param.value()));
            } else if (seen.merge(param.name(), 1, Integer::sum) > 1) {
                issues.add(ProblemIssue.schemaViolation(
                        "query",
                        param.name(),
                        "Query parameter '" + param.name() + "' is given more than once.",
                        param.value()));
            }
        }
        if (!issues.isEmpty()) {
            throw Problems.badRequest(issues);
        }
    }

    public static String single(List<QueryParam> params, String name) {
        for (QueryParam param : params) {
            if (param.name().equals(name)) {
                return param.value();
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- path values (D49, D91, D112)

    public static String pathName(String value, String paramName) {
        if (!Names.validName(value)) {
            throw Problems.badRequest(List.of(ProblemIssue.schemaViolation(
                    "path", paramName, "The path value '" + value + "' is not a valid name.", value)));
        }
        return value;
    }

    public static int pathVersion(String value) {
        Integer version = Names.parseInteger(value, 1, Names.MAX_INT);
        if (version == null) {
            throw Problems.badRequest(List.of(ProblemIssue.schemaViolation(
                    "path", "version", "The path value '" + value + "' is not a valid version.", value)));
        }
        return version;
    }

    // ---------------------------------------------------------------- query values

    public static int queryPage(List<QueryParam> params) {
        String value = single(params, "page");
        if (value == null) {
            return 1;
        }
        Integer page = Names.parseInteger(value, 1, Names.MAX_INT);
        if (page == null) {
            throw invalidQuery("page", value);
        }
        return page;
    }

    public static int queryPageSize(List<QueryParam> params) {
        String value = single(params, "pageSize");
        if (value == null) {
            return 20;
        }
        Integer pageSize = Names.parseInteger(value, 1, 100); // D22
        if (pageSize == null) {
            throw invalidQuery("pageSize", value);
        }
        return pageSize;
    }

    public static ProblemException invalidQuery(String name, String value) {
        return Problems.badRequest(List.of(ProblemIssue.schemaViolation(
                "query", name, "The value '" + value + "' is not valid for '" + name + "'.", value)));
    }

    // ---------------------------------------------------------------- JSON bodies

    public static byte[] readBody(HttpServletRequest request) throws java.io.IOException {
        byte[] bytes = request.getInputStream().readAllBytes();
        if (bytes.length > JSON_LIMIT) {
            throw Problems.payloadTooLargeRequest("The request body is larger than 1 MB.");
        }
        return bytes;
    }

    public static JsonNode readJsonObject(HttpServletRequest request, ObjectMapper mapper) throws java.io.IOException {
        byte[] bytes = readBody(request);
        JsonNode node;
        try {
            node = mapper.readTree(bytes);
        } catch (Exception e) {
            throw Problems.badRequest(
                    List.of(ProblemIssue.schemaViolation("body", "body", "The body is not valid JSON.", null)));
        }
        if (node == null || !node.isObject()) {
            throw Problems.badRequest(
                    List.of(ProblemIssue.schemaViolation("body", "body", "The body must be a JSON object.", null)));
        }
        return node;
    }

    public static void checkUnknownFields(JsonNode node, List<String> allowed, String prefix) {
        List<ProblemIssue> issues = new ArrayList<>();
        for (Map.Entry<String, JsonNode> entry : node.properties()) {
            if (!allowed.contains(entry.getKey())) {
                issues.add(ProblemIssue.schemaViolation(
                        "body", prefix + entry.getKey(), "Unknown field '" + entry.getKey() + "'.", null));
            }
        }
        if (!issues.isEmpty()) {
            throw Problems.badRequest(issues);
        }
    }

    // ---------------------------------------------------------------- multipart

    public record MultipartData(Map<String, List<Part>> parts, Map<String, byte[]> bytes) {

        public List<String> names() {
            return new ArrayList<>(parts.keySet());
        }

        public boolean has(String name) {
            return parts.containsKey(name);
        }

        public int count(String name) {
            return parts.getOrDefault(name, List.of()).size();
        }

        public String text(String name) {
            List<Part> list = parts.get(name);
            if (list == null || list.isEmpty()) {
                return null;
            }
            return new String(bytes.get(name + "#0"), StandardCharsets.UTF_8);
        }

        public byte[] file(String name) {
            return bytes.get(name + "#0");
        }

        public List<String> allTexts(String name) {
            List<Part> list = parts.getOrDefault(name, List.of());
            List<String> values = new ArrayList<>();
            for (int i = 0; i < list.size(); i++) {
                values.add(new String(bytes.get(name + "#" + i), StandardCharsets.UTF_8));
            }
            return values;
        }
    }

    /**
     * Reads the multipart request. Parts with an empty name are ignored as fields (D121). The part
     * count limit (D169, D215) counts every part of the request, also a part with an empty name,
     * which the container does not report: PartCountingValve counts the delimiters in the byte
     * stream itself, and the reading of names and values stays with the container. The file size
     * limit (D15, D76) is enforced here, size before shape (D51).
     */
    public static MultipartData readMultipart(HttpServletRequest request) throws Exception {
        Map<String, List<Part>> parts = new LinkedHashMap<>();
        Map<String, byte[]> bytes = new LinkedHashMap<>();
        int count = 0;
        for (Part part : request.getParts()) {
            count++;
            String name = part.getName();
            if (name == null || name.isEmpty()) {
                continue; // D121: the container ignores a part with an empty name.
            }
            byte[] data = part.getInputStream().readAllBytes();
            parts.computeIfAbsent(name, k -> new ArrayList<>()).add(part);
            bytes.put(name + "#" + (parts.get(name).size() - 1), data);
            if (name.equals("vocabularyFile") && data.length > FILE_LIMIT) {
                throw Problems.payloadTooLargeFile();
            }
        }
        // D215: every part of the request counts, also one the container does not report.
        Object attribute = request.getAttribute(PartCountingValve.COUNTER_ATTRIBUTE);
        if (attribute instanceof PartCounter counter) {
            count = Math.max(count, counter.count());
        }
        if (count > MAX_PARTS) {
            throw Problems.badRequest(
                    List.of(ProblemIssue.schemaViolation("body", "body", "The request has more than 64 parts.", null)));
        }
        return new MultipartData(parts, bytes);
    }

    /** Unknown parts and repeated single-valued fields (D52, D195). */
    public static void checkMultipartFields(MultipartData data, List<String> allowed, List<String> multiValued) {
        List<ProblemIssue> issues = new ArrayList<>();
        for (String name : data.names()) {
            if (!allowed.contains(name)) {
                issues.add(ProblemIssue.schemaViolation("body", name, "Unknown field '" + name + "'.", null));
            } else if (!multiValued.contains(name) && data.count(name) > 1) {
                issues.add(ProblemIssue.schemaViolation(
                        "body", name, "Field '" + name + "' is given more than once.", null));
            }
        }
        if (!issues.isEmpty()) {
            throw Problems.badRequest(issues);
        }
    }

    public static void requireFields(MultipartData data, List<String> required) {
        List<ProblemIssue> issues = new ArrayList<>();
        for (String name : required) {
            if (!data.has(name)) {
                issues.add(
                        ProblemIssue.schemaViolation("body", name, "Required field '" + name + "' is missing.", null));
            }
        }
        if (!issues.isEmpty()) {
            throw Problems.badRequest(issues);
        }
    }

    // ---------------------------------------------------------------- field rules (D37, D56, D73)

    public static String checkedName(String value) {
        if (!Names.validName(value)) {
            throw Problems.badRequest(List.of(ProblemIssue.schemaViolation(
                    "body", "name", "The name must be 3 to 64 characters, ^[A-Z][a-zA-Z0-9]*$.", value)));
        }
        return value;
    }

    /** Description and changelog: 1 to 1000 characters after trimming (D37); the trimmed value is stored. */
    public static String checkedText(String value, String field) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty() || trimmed.length() > Names.TEXT_MAX) {
            throw Problems.badRequest(List.of(ProblemIssue.schemaViolation(
                    "body", field, "The field '" + field + "' must be 1 to 1000 characters after trimming.", value)));
        }
        return trimmed;
    }

    public static String checkedAbsoluteUri(String value, String field) {
        if (!Names.isAbsoluteUri(value)) {
            throw Problems.badRequest(List.of(ProblemIssue.schemaViolation(
                    "body", field, "The field '" + field + "' must be an absolute URI.", value)));
        }
        return value;
    }

    // ---------------------------------------------------------------- paging links (D22, D59, D78, D111)

    /**
     * The paging links of a list answer. self and first always; prev, next and last when they exist;
     * last is omitted when total is 0; on a page beyond the last, prev points to the last page (D59).
     * Every link carries page and pageSize first, then the other parameters in request order (D110).
     */
    public static Map<String, String> pagingLinks(
            String basePath, List<QueryParam> params, int page, int pageSize, long total) {
        long totalPages = total == 0 ? 0 : (total + pageSize - 1) / pageSize;
        Map<String, String> links = new LinkedHashMap<>();
        links.put("self", link(basePath, params, page, pageSize));
        links.put("first", link(basePath, params, 1, pageSize));
        if (total > 0 && page > 1) {
            long prev = Math.min(page - 1L, totalPages);
            links.put("prev", link(basePath, params, (int) prev, pageSize));
        }
        if (page < totalPages) {
            links.put("next", link(basePath, params, page + 1, pageSize));
        }
        if (total > 0) {
            links.put("last", link(basePath, params, (int) totalPages, pageSize));
        }
        return links;
    }

    private static String link(String basePath, List<QueryParam> params, int page, int pageSize) {
        StringBuilder sb = new StringBuilder(basePath);
        sb.append("?page=").append(page).append("&pageSize=").append(pageSize);
        for (QueryParam param : params) {
            if (param.name().equals("page") || param.name().equals("pageSize")) {
                continue;
            }
            sb.append("&").append(encode(param.name())).append("=").append(encode(param.value()));
        }
        return sb.toString();
    }

    public static long totalPages(long total, int pageSize) {
        return total == 0 ? 0 : (total + pageSize - 1) / pageSize;
    }
}
