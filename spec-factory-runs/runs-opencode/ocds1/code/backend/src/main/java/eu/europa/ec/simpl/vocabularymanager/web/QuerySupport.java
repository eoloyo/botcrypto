package eu.europa.ec.simpl.vocabularymanager.web;

import eu.europa.ec.simpl.vocabularymanager.problem.ProblemException;
import jakarta.servlet.http.HttpServletRequest;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

public final class QuerySupport {
    public static final int MAX_PARAMETERS = 1000;

    private QuerySupport() {}

    public record QueryPair(String rawKey, String rawValue, String key, String value) {}

    public record ParsedQuery(List<QueryPair> pairs, Map<String, List<String>> values) {
        public boolean isEmpty() {
            return pairs.isEmpty();
        }

        public String first(String name) {
            List<String> list = values.get(name);
            return list == null || list.isEmpty() ? null : list.get(0);
        }

        public int count(String name) {
            List<String> list = values.get(name);
            return list == null ? 0 : list.size();
        }
    }

    public static ParsedQuery parse(HttpServletRequest request) {
        String raw = request.getQueryString();
        if (raw == null || raw.isEmpty()) {
            return new ParsedQuery(List.of(), Map.of());
        }
        String[] segments = raw.split("&", -1);
        int count = 0;
        for (String segment : segments) {
            if (!segment.isEmpty()) count++;
        }
        if (count > MAX_PARAMETERS) {
            throw ProblemException.badRequest("Too many query parameters.");
        }
        List<QueryPair> pairs = new ArrayList<>();
        Map<String, List<String>> values = new LinkedHashMap<>();
        for (String segment : segments) {
            if (segment.isEmpty()) continue;
            int eq = segment.indexOf('=');
            String rawKey = eq >= 0 ? segment.substring(0, eq) : segment;
            String rawValue = eq >= 0 ? segment.substring(eq + 1) : "";
            String key = percentDecode(rawKey);
            String value = percentDecode(rawValue);
            pairs.add(new QueryPair(rawKey, rawValue, key, value));
            values.computeIfAbsent(key, k -> new ArrayList<>()).add(value);
        }
        return new ParsedQuery(pairs, values);
    }

    public static Map<String, Object> validate(
            ParsedQuery query, Set<String> allowed, Map<String, Function<String, Object>> parsers) {
        List<Map<String, Object>> issues = new ArrayList<>();
        Map<String, Object> result = new LinkedHashMap<>();
        Set<String> seen = new LinkedHashSet<>();
        for (QueryPair pair : query.pairs()) {
            String name = pair.key();
            if (!seen.add(name)) continue;
            int occurrence = query.count(name);
            if (occurrence > 1) {
                issues.add(ProblemException.issue(
                        ProblemException.SCHEMA_VIOLATION,
                        "Query parameter '" + name + "' is given more than once.",
                        "query",
                        name,
                        null));
                continue;
            }
            if (!allowed.contains(name)) {
                issues.add(ProblemException.issue(
                        ProblemException.SCHEMA_VIOLATION,
                        "Unknown query parameter '" + name + "'.",
                        "query",
                        name,
                        null));
                continue;
            }
            Function<String, Object> parser = parsers.get(name);
            if (parser == null) continue;
            try {
                result.put(name, parser.apply(pair.value()));
            } catch (RuntimeException exception) {
                issues.add(ProblemException.issue(
                        ProblemException.SCHEMA_VIOLATION,
                        "Query parameter '" + name + "' is not valid.",
                        "query",
                        name,
                        null));
            }
        }
        if (!issues.isEmpty()) {
            throw ProblemException.inputValidation(issues);
        }
        return result;
    }

    public static String percentDecode(String value) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '%') {
                if (i + 2 >= value.length()) {
                    throw ProblemException.badRequest("Bad request encoding.");
                }
                int high = hex(value.charAt(i + 1));
                int low = hex(value.charAt(i + 2));
                if (high < 0 || low < 0) {
                    throw ProblemException.badRequest("Bad request encoding.");
                }
                output.write((high << 4) | low);
                i += 2;
            } else {
                byte[] bytes = String.valueOf(c).getBytes(StandardCharsets.UTF_8);
                output.writeBytes(bytes);
            }
        }
        byte[] bytes = output.toByteArray();
        try {
            return StandardCharsets.UTF_8
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException exception) {
            throw ProblemException.badRequest("Bad request encoding.");
        }
    }

    private static int hex(char c) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= 'a' && c <= 'f') return c - 'a' + 10;
        if (c >= 'A' && c <= 'F') return c - 'A' + 10;
        return -1;
    }
}
