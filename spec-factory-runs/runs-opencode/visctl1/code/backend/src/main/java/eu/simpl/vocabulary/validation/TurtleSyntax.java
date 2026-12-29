package eu.simpl.vocabulary.validation;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.jena.graph.Triple;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.apache.jena.riot.RiotException;
import org.apache.jena.riot.RiotParseException;
import org.apache.jena.riot.system.StreamRDFBase;
import org.springframework.stereotype.Component;

/**
 * Syntax validation (D9): the content must parse as Turtle (RDF 1.1). The prefix declarations
 * are scanned from the raw text so warning and issue locations can write the namespace as
 * declared in the file (D171); RIOT resolves them against the base IRI (D57).
 */
@Component
public class TurtleSyntax {

    public record PrefixDecl(String prefix, String namespace) {
    }

    /**
     * @param blankNodeLabels the blank node labels written as _:label in the file (D199); a blank
     *        node whose label is not in this set was anonymous ([ ] or a collection) and is
     *        written as [] in locations.
     */
    public record Parsed(List<Triple> triples, List<PrefixDecl> prefixes, java.util.Set<String> blankNodeLabels) {
        /** Without a scanned label set, blank nodes keep their plain _:label form. */
        public Parsed(List<Triple> triples, List<PrefixDecl> prefixes) {
            this(triples, prefixes, null);
        }
    }

    public static class SyntaxError extends RuntimeException {
        private final long line;
        private final Long column;

        public SyntaxError(long line, Long column, String message) {
            super(message);
            this.line = line;
            this.column = column;
        }

        public long line() {
            return line;
        }

        public Long column() {
            return column;
        }
    }

    private static final Pattern PREFIX_AT = Pattern.compile(
            "(?im)^[ \\t]*@prefix[ \\t]+([A-Za-z_][\\w.-]*)?[ \\t]*:[ \\t]*<([^>]*)>");
    private static final Pattern PREFIX_SPARQL = Pattern.compile(
            "(?im)^[ \\t]*prefix[ \\t]+([A-Za-z_][\\w.-]*)?[ \\t]*:[ \\t]*<([^>]*)>");
    private static final Pattern LINE_COL = Pattern.compile("\\[line: (\\d+), col: (\\d+)");

    public Parsed parse(byte[] content, String baseIri) {
        List<Triple> triples = new ArrayList<>();
        String text = new String(content, java.nio.charset.StandardCharsets.UTF_8);
        try {
            // D199: keep the blank node labels as written in the file, so locations can write
            // them back; anonymous blank nodes get generated labels and are written as [].
            RDFParser.create().source(new ByteArrayInputStream(content)).lang(Lang.TURTLE).base(baseIri)
                    .labelToNode(org.apache.jena.riot.lang.LabelToNode.createUseLabelAsGiven())
                    .parse(new StreamRDFBase() {
                        @Override
                        public void triple(Triple triple) {
                            triples.add(triple);
                        }
                    });
        } catch (RiotParseException e) {
            throw new SyntaxError(e.getLine(), e.getCol() > 0 ? e.getCol() : null, e.getOriginalMessage());
        } catch (org.apache.jena.irix.IRIException e) {
            // A base IRI the parser refuses is a syntax problem of the upload context, not a 500.
            throw new SyntaxError(1, null, e.getMessage());
        } catch (RiotException e) {
            Matcher m = LINE_COL.matcher(e.getMessage() == null ? "" : e.getMessage());
            if (m.find()) {
                throw new SyntaxError(Long.parseLong(m.group(1)), Long.parseLong(m.group(2)), e.getMessage());
            }
            throw new SyntaxError(1, null, e.getMessage());
        }
        return new Parsed(triples, scanPrefixes(text), scanBlankNodeLabels(text));
    }

    private static final Pattern BLANK_LABEL = Pattern.compile("_:\\s*([A-Za-z0-9_][A-Za-z0-9_.-]*)");

    /** The blank node labels written as _:label in the raw text (D199). */
    static java.util.Set<String> scanBlankNodeLabels(String text) {
        java.util.Set<String> labels = new java.util.LinkedHashSet<>();
        Matcher m = BLANK_LABEL.matcher(text);
        while (m.find()) {
            String label = m.group(1);
            while (label.endsWith(".")) {
                label = label.substring(0, label.length() - 1);
            }
            if (!label.isEmpty()) {
                labels.add(label);
            }
        }
        return labels;
    }

    /** The prefix declarations in file order, with the namespace as declared. */
    static List<PrefixDecl> scanPrefixes(String text) {
        List<int[]> positions = new ArrayList<>();
        List<PrefixDecl> decls = new ArrayList<>();
        Matcher m1 = PREFIX_AT.matcher(text);
        while (m1.find()) {
            positions.add(new int[] {m1.start(), decls.size()});
            decls.add(new PrefixDecl(m1.group(1) == null ? "" : m1.group(1), m1.group(2)));
        }
        Matcher m2 = PREFIX_SPARQL.matcher(text);
        while (m2.find()) {
            positions.add(new int[] {m2.start(), decls.size()});
            decls.add(new PrefixDecl(m2.group(1) == null ? "" : m2.group(1), m2.group(2)));
        }
        positions.sort(java.util.Comparator.comparingInt(p -> p[0]));
        List<PrefixDecl> ordered = new ArrayList<>();
        for (int[] p : positions) {
            ordered.add(decls.get(p[1]));
        }
        return ordered;
    }
}
