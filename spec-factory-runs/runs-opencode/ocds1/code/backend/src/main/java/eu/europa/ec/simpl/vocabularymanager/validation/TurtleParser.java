package eu.europa.ec.simpl.vocabularymanager.validation;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.jena.graph.Triple;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.apache.jena.riot.RiotException;
import org.apache.jena.riot.lang.LabelToNode;
import org.apache.jena.riot.system.ErrorHandler;
import org.apache.jena.riot.system.StreamRDFBase;
import org.springframework.stereotype.Component;

@Component
public class TurtleParser {
    public ValidationModels.SyntaxResult parse(byte[] bytes, String baseIri) {
        Model model = ModelFactory.createDefaultModel();
        List<Triple> triples = new ArrayList<>();
        List<ValidationModels.PrefixDeclaration> prefixes = new ArrayList<>();
        AtomicReference<ValidationModels.ValidationError> error = new AtomicReference<>();
        ErrorHandler handler = new ErrorHandler() {
            @Override
            public void warning(String message, long line, long col) {
                // Turtle warnings do not fail validation.
            }

            @Override
            public void error(String message, long line, long col) {
                capture(message, line, col);
            }

            @Override
            public void fatal(String message, long line, long col) {
                capture(message, line, col);
            }

            private void capture(String message, long line, long col) {
                if (error.get() == null) {
                    error.set(new ValidationModels.ValidationError(detailFor(message), locationFor(line, col)));
                }
            }
        };
        String sourceText = new String(bytes, StandardCharsets.UTF_8);
        List<String[]> rawPrefixes = extractRawPrefixes(sourceText);
        Set<String> explicitBlankNodes = extractBlankNodeLabels(sourceText);
        Map<String, Deque<String>> rawByPrefix = new HashMap<>();
        for (String[] declaration : rawPrefixes) {
            rawByPrefix.computeIfAbsent(declaration[0], k -> new ArrayDeque<>()).addLast(declaration[1]);
        }
        StreamRDFBase collector = new StreamRDFBase() {
            @Override
            public void triple(Triple triple) {
                triples.add(triple);
                model.getGraph().add(triple);
            }

            @Override
            public void prefix(String prefix, String iri) {
                String name = prefix == null ? "" : prefix;
                Deque<String> rawQueue = rawByPrefix.get(name);
                String raw = rawQueue == null || rawQueue.isEmpty() ? iri : rawQueue.removeFirst();
                prefixes.add(new ValidationModels.PrefixDeclaration(name, iri, raw));
            }
        };
        try {
            RDFParser parser = RDFParser.create()
                    .source(new ByteArrayInputStream(bytes))
                    .base(baseIri)
                    .labelToNode(LabelToNode.createUseLabelAsGiven())
                    .lang(Lang.TURTLE)
                    .errorHandler(handler)
                    .build();
            parser.parse(collector);
        } catch (RiotException exception) {
            if (error.get() == null) {
                error.set(new ValidationModels.ValidationError(detailFor(exception.getMessage()), "line 1"));
            }
        } catch (RuntimeException exception) {
            if (error.get() == null) {
                error.set(new ValidationModels.ValidationError(detailFor(exception.getMessage()), "line 1"));
            }
        }
        if (error.get() != null) {
            return new ValidationModels.SyntaxResult(null, error.get());
        }
        return new ValidationModels.SyntaxResult(
                new ValidationModels.ParsedTurtle(triples, model, prefixes, explicitBlankNodes), null);
    }

    private List<String[]> extractRawPrefixes(String source) {
        List<String[]> result = new ArrayList<>();
        int length = source.length();
        int i = 0;
        while (i < length) {
            char c = source.charAt(i);
            if (c == '#') {
                while (i < length && source.charAt(i) != '\n') i++;
                continue;
            }
            if (c == '"' || c == '\'') {
                i = skipString(source, i, c);
                continue;
            }
            if (c == '<') {
                i = skipIri(source, i);
                continue;
            }
            boolean atPrefix =
                    c == '@' && source.regionMatches(true, i, "@prefix", 0, 7) && wordBoundary(source, i + 7);
            boolean sparqlPrefix = c != '@'
                    && source.regionMatches(true, i, "PREFIX", 0, 6)
                    && wordBoundary(source, i + 6)
                    && (i == 0 || Character.isWhitespace(source.charAt(i - 1)));
            if (!atPrefix && !sparqlPrefix) {
                i++;
                continue;
            }
            int pos = i + (atPrefix ? 7 : 6);
            while (pos < length && Character.isWhitespace(source.charAt(pos))) pos++;
            int prefixStart = pos;
            while (pos < length && source.charAt(pos) != ':' && !Character.isWhitespace(source.charAt(pos))) pos++;
            if (pos >= length || source.charAt(pos) != ':') {
                i++;
                continue;
            }
            String prefix = source.substring(prefixStart, pos);
            pos++;
            while (pos < length && Character.isWhitespace(source.charAt(pos))) pos++;
            if (pos >= length || source.charAt(pos) != '<') {
                i++;
                continue;
            }
            int iriStart = pos + 1;
            int iriEnd = iriStart;
            while (iriEnd < length && source.charAt(iriEnd) != '>') {
                if (source.charAt(iriEnd) == '\\' && iriEnd + 1 < length) iriEnd++;
                iriEnd++;
            }
            if (iriEnd >= length) {
                i++;
                continue;
            }
            String raw = source.substring(iriStart, iriEnd);
            raw = raw.replace("\\u", "u").replace("\\U", "U");
            result.add(new String[] {prefix, decodeUnicodeEscapes(source.substring(iriStart, iriEnd))});
            i = iriEnd + 1;
        }
        return result;
    }

    private String decodeUnicodeEscapes(String value) {
        if (value.indexOf('\\') < 0) return value;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' && i + 1 < value.length()) {
                char next = value.charAt(i + 1);
                if ((next == 'u' || next == 'U')) {
                    int digits = next == 'u' ? 4 : 8;
                    if (i + 2 + digits <= value.length()) {
                        String hex = value.substring(i + 2, i + 2 + digits);
                        try {
                            out.appendCodePoint(Integer.parseInt(hex, 16));
                            i += 1 + digits;
                            continue;
                        } catch (NumberFormatException ignored) {
                            // keep the original escape text
                        }
                    }
                }
            }
            out.append(c);
        }
        return out.toString();
    }

    private int skipString(String source, int start, char quote) {
        boolean triple =
                start + 2 < source.length() && source.charAt(start + 1) == quote && source.charAt(start + 2) == quote;
        int delimiter = triple ? 3 : 1;
        int i = start + delimiter;
        while (i < source.length()) {
            char c = source.charAt(i);
            if (c == '\\' && i + 1 < source.length()) {
                i += 2;
                continue;
            }
            if (triple) {
                if (i + 2 < source.length()
                        && source.charAt(i) == quote
                        && source.charAt(i + 1) == quote
                        && source.charAt(i + 2) == quote) {
                    return i + 3;
                }
            } else if (c == quote) {
                return i + 1;
            }
            i++;
        }
        return i;
    }

    private int skipIri(String source, int start) {
        int i = start + 1;
        while (i < source.length()) {
            char c = source.charAt(i);
            if (c == '\\' && i + 1 < source.length()) {
                i += 2;
                continue;
            }
            if (c == '>') return i + 1;
            i++;
        }
        return i;
    }

    private boolean wordBoundary(String source, int pos) {
        return pos >= source.length()
                || !Character.isLetterOrDigit(source.charAt(pos))
                        && source.charAt(pos) != '_'
                        && source.charAt(pos) != '-';
    }

    private Set<String> extractBlankNodeLabels(String source) {
        Set<String> labels = new LinkedHashSet<>();
        int length = source.length();
        int i = 0;
        while (i < length) {
            char c = source.charAt(i);
            if (c == '#') {
                while (i < length && source.charAt(i) != '\n') i++;
                continue;
            }
            if (c == '"' || c == '\'') {
                i = skipString(source, i, c);
                continue;
            }
            if (c == '<') {
                i = skipIri(source, i);
                continue;
            }
            if (c == '_' && i + 1 < length && source.charAt(i + 1) == ':') {
                int start = i + 2;
                int pos = start;
                while (pos < length) {
                    char n = source.charAt(pos);
                    if (Character.isLetterOrDigit(n) || n == '_' || n == '-' || n == '.') pos++;
                    else break;
                }
                if (pos > start) labels.add(source.substring(start, pos));
                i = pos;
                continue;
            }
            i++;
        }
        return labels;
    }

    private String detailFor(String message) {
        if (message == null || message.isBlank()) {
            return "Encountered invalid Turtle syntax.";
        }
        return "Encountered invalid Turtle syntax: " + message;
    }

    private String locationFor(long line, long col) {
        long safeLine = line > 0 ? line : 1;
        if (col > 0) {
            return "line " + safeLine + ", column " + col;
        }
        return "line " + safeLine;
    }
}
