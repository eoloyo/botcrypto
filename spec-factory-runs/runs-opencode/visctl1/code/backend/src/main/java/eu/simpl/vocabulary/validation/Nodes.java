package eu.simpl.vocabulary.validation;

import org.apache.jena.graph.Node;
import org.apache.jena.graph.Node_Literal;

/** N-Triples forms for issue and warning locations (D65, D140, D181, D199). */
public final class Nodes {

    private Nodes() {
    }

    public static String format(Node node) {
        return format(node, null);
    }

    /**
     * D199: a blank node whose label was written in the file is _:label; any other blank node was
     * anonymous ([ ] or a collection) and is written as []. A null set keeps the plain _:label form.
     */
    public static String format(Node node, java.util.Set<String> namedBlankLabels) {
        if (node.isURI()) {
            return "<" + node.getURI() + ">";
        }
        if (node.isBlank()) {
            String label = node.getBlankNodeLabel();
            if (namedBlankLabels != null && !namedBlankLabels.contains(label)) {
                return "[]";
            }
            return "_:" + label;
        }
        return literal(node);
    }

    /** The literal in N-Triples form: quoted lexical form, then @lang or ^^&lt;datatype&gt; (D140). */
    public static String literal(Node node) {
        Node_Literal lit = (Node_Literal) node;
        StringBuilder sb = new StringBuilder("\"");
        sb.append(escape(lit.getLiteralLexicalForm()));
        sb.append("\"");
        if (lit.getLiteralLanguage() != null && !lit.getLiteralLanguage().isEmpty()) {
            sb.append("@").append(lit.getLiteralLanguage());
        } else if (lit.getLiteralDatatype() != null
                && !"http://www.w3.org/2001/XMLSchema#string".equals(lit.getLiteralDatatypeURI())) {
            sb.append("^^<").append(lit.getLiteralDatatypeURI()).append(">");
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

    public static String statement(Node subject, Node predicate, Node object) {
        return statement(subject, predicate, object, null);
    }

    public static String statement(Node subject, Node predicate, Node object,
                                   java.util.Set<String> namedBlankLabels) {
        return "statement '" + format(subject, namedBlankLabels) + " " + format(predicate, namedBlankLabels) + " "
                + format(object, namedBlankLabels) + "'";
    }

    public static String resource(Node node) {
        return resource(node, null);
    }

    public static String resource(Node node, java.util.Set<String> namedBlankLabels) {
        return "resource '" + format(node, namedBlankLabels) + "'";
    }
}
