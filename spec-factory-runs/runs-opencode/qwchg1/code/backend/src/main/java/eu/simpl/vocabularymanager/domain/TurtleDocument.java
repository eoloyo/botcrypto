package eu.simpl.vocabularymanager.domain;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.jena.graph.Node;
import org.apache.jena.graph.Triple;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.apache.jena.riot.RiotException;
import org.apache.jena.riot.system.StreamRDF;
import org.apache.jena.sparql.core.Quad;

/**
 * The syntax step of content validation (D9): the file must parse as Turtle (RDF 1.1). On failure
 * one issue is returned for the first parse error, with location 'line N, column M' and a detail
 * starting 'Encountered invalid Turtle syntax'; semantic validation does not run.
 *
 * <p>The parse also collects the triples in file order and the prefix declarations as written in
 * the file (declared namespace for the warning locations of D171, resolved namespace for the
 * classification of D12).
 */
public final class TurtleDocument {

    private static final Pattern PREFIX_DIRECTIVE =
            Pattern.compile("(?i)(?:@prefix|prefix)\\s+([A-Za-z][A-Za-z0-9_-]*):\\s*<([^>]*)>");
    private static final Pattern BLANK_LABEL = Pattern.compile("_:([A-Za-z0-9_][A-Za-z0-9._-]*)");

    public record PrefixDecl(String prefix, String declared, String resolved, long position) {}

    private final List<Triple> triples;
    private final List<PrefixDecl> prefixes;
    private final RiotException syntaxError;
    private final Set<String> fileBlankLabels;

    private TurtleDocument(
            List<Triple> triples, List<PrefixDecl> prefixes, RiotException syntaxError, Set<String> fileBlankLabels) {
        this.triples = triples;
        this.prefixes = prefixes;
        this.syntaxError = syntaxError;
        this.fileBlankLabels = fileBlankLabels;
    }

    public List<Triple> triples() {
        return triples;
    }

    public List<PrefixDecl> prefixes() {
        return prefixes;
    }

    public RiotException syntaxError() {
        return syntaxError;
    }

    public boolean hasSyntaxError() {
        return syntaxError != null;
    }

    /** Parses the bytes as Turtle against the base IRI (D57, D124). Never throws for bad syntax. */
    public static TurtleDocument parse(byte[] bytes, String baseIri) {
        List<Triple> triples = new ArrayList<>();
        RiotException error = null;
        String text = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
        try {
            StreamRDF collector = new StreamRDF() {
                @Override
                public void start() {}

                @Override
                public void triple(Triple triple) {
                    triples.add(triple);
                }

                @Override
                public void quad(Quad quad) {
                    triples.add(quad.asTriple());
                }

                @Override
                public void base(String base) {}

                @Override
                public void prefix(String prefix, String iri) {}

                @Override
                public void version(String version) {}

                @Override
                public void finish() {}
            };
            RDFParser.create()
                    .source(new java.io.ByteArrayInputStream(bytes))
                    .lang(Lang.TURTLE)
                    .base(baseIri)
                    // D199: a named blank node keeps the label as written in the file.
                    .labelToNode(org.apache.jena.riot.lang.LabelToNode.createUseLabelAsGiven())
                    .parse(collector);
        } catch (RiotException e) {
            error = e;
        }
        List<PrefixDecl> prefixes = scanPrefixes(text, baseIri);
        return new TurtleDocument(triples, prefixes, error, scanBlankLabels(text));
    }

    /** The blank node labels written in the file (D199); anonymous nodes are not in this set. */
    static Set<String> scanBlankLabels(String text) {
        Set<String> labels = new java.util.HashSet<>();
        Matcher m = BLANK_LABEL.matcher(text);
        while (m.find()) {
            labels.add(m.group(1));
        }
        return labels;
    }

    /**
     * The prefix declarations as written in the file, in file order. The declared namespace is kept
     * for locations (D171); the resolved namespace (against the base IRI) is used for classification.
     */
    static List<PrefixDecl> scanPrefixes(String text, String baseIri) {
        List<PrefixDecl> decls = new ArrayList<>();
        Matcher m = PREFIX_DIRECTIVE.matcher(text);
        while (m.find()) {
            String prefix = m.group(1);
            String declared = m.group(2);
            String resolved = resolve(baseIri, declared);
            decls.add(new PrefixDecl(prefix, declared, resolved, m.start()));
        }
        return decls;
    }

    static String resolve(String baseIri, String declared) {
        try {
            java.net.URI base = new java.net.URI(baseIri);
            return base.resolve(new java.net.URI(declared)).toString();
        } catch (Exception e) {
            return declared;
        }
    }

    /** The first declaration of each distinct resolved namespace (D145). */
    public List<PrefixDecl> distinctPrefixes() {
        Map<String, PrefixDecl> seen = new LinkedHashMap<>();
        for (PrefixDecl decl : prefixes) {
            seen.putIfAbsent(decl.resolved(), decl);
        }
        return new ArrayList<>(seen.values());
    }

    /** Subject IRIs of the file, resolved by the parser (for the own-namespace check of D12). */
    public List<String> subjectIris() {
        List<String> iris = new ArrayList<>();
        for (Triple t : triples) {
            if (t.getSubject().isURI()) {
                iris.add(t.getSubject().getURI());
            }
        }
        return iris;
    }

    // ---------------------------------------------------------------- locations (D65, D140, D181, D199)

    /**
     * Renders a node as in the OpenAPI examples: an IRI in angle brackets, a literal as written,
     * a named blank node as _:label with the label from the file, an anonymous blank node as []
     * (D199).
     */
    static String nodeText(Node node, Set<String> fileBlankLabels) {
        if (node.isURI()) {
            return "<" + node.getURI() + ">";
        }
        if (node.isBlank()) {
            String label = node.getBlankNodeLabel();
            return label != null && fileBlankLabels.contains(label) ? "_:" + label : "[]";
        }
        return literalText(node);
    }

    /** A literal in N-Triples form (D140, D181): a plain literal carries no ^^xsd:string. */
    public static String literalText(Node node) {
        StringBuilder sb = new StringBuilder("\"");
        sb.append(escape(node.getLiteralLexicalForm()));
        sb.append("\"");
        if (!node.getLiteralLanguage().isEmpty()) {
            sb.append("@").append(node.getLiteralLanguage());
        } else if (node.getLiteralDatatype() != null
                && !node.getLiteralDatatypeURI().equals("http://www.w3.org/2001/XMLSchema#string")) {
            sb.append("^^<").append(node.getLiteralDatatypeURI()).append(">");
        }
        return sb.toString();
    }

    private static String escape(String lexical) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lexical.length(); i++) {
            char c = lexical.charAt(i);
            switch (c) {
                case '\\' -> sb.append("\\\\");
                case '"' -> sb.append("\\\"");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    /** The location of an offending statement (D65): statement '<subject> <predicate> <object>'. */
    public String statementLocation(Triple t) {
        return "statement '"
                + nodeText(t.getSubject(), fileBlankLabels)
                + " "
                + nodeText(t.getPredicate(), fileBlankLabels)
                + " "
                + nodeText(t.getObject(), fileBlankLabels)
                + "'";
    }

    /** The location of an offending resource (D65): resource '<IRI>'. */
    public static String resourceLocation(String iri) {
        return "resource '<" + iri + ">'";
    }

    public static String prefixLocation(PrefixDecl decl) {
        return "prefix '" + decl.prefix() + "' -> '" + decl.declared() + "'";
    }

    /** The syntax error as one validation issue (D9). */
    public static ValidationResult.Issue syntaxIssue(RiotException error) {
        long line = -1;
        long column = -1;
        if (error instanceof org.apache.jena.riot.RiotParseException parse) {
            line = parse.getLine();
            column = parse.getCol();
        } else {
            String message = error.getMessage() == null ? "" : error.getMessage();
            java.util.regex.Matcher lm =
                    java.util.regex.Pattern.compile("[Ll]ine:?\\s*(\\d+)").matcher(message);
            if (lm.find()) {
                line = parseLongOrMinusOne(lm.group(1));
            }
            java.util.regex.Matcher cm = java.util.regex.Pattern.compile("[Cc]ol(?:umn)?:?\\s*(\\d+)")
                    .matcher(message);
            if (cm.find()) {
                column = parseLongOrMinusOne(cm.group(1));
            }
        }
        String location = column > 0 ? "line " + Math.max(line, 1) + ", column " + column : "line " + Math.max(line, 1);
        String message = error.getMessage() == null ? "" : error.getMessage();
        return new ValidationResult.Issue("Encountered invalid Turtle syntax. " + message, location, 0);
    }

    /** A digit run from a parser message that overflows a long must not fail the request. */
    private static long parseLongOrMinusOne(String digits) {
        try {
            return Long.parseLong(digits);
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
