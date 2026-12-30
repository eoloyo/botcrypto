package eu.simpl.vocabularymanager.store;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.jena.datatypes.xsd.XSDDatatype;
import org.apache.jena.graph.NodeFactory;
import org.apache.jena.query.ParameterizedSparqlString;
import org.apache.jena.sparql.core.Var;
import tools.jackson.databind.JsonNode;

/**
 * SPARQL queries and updates are built with Jena ParameterizedSparqlString, never by joining strings
 * with values (D94). Values go in as parameters; LIMIT and OFFSET are set on the Query object.
 */
public final class Sparql {

    public static final String VM = "http://simpl.eu/vocabulary-manager/ns#";
    public static final String GRAPH = "http://simpl.eu/vocabulary-manager/graph/metadata";
    public static final String XSD = "http://www.w3.org/2001/XMLSchema#";

    public static final String PREFIXES = "PREFIX vm: <" + VM + ">\nPREFIX xsd: <" + XSD + ">\n";

    private Sparql() {}

    public static ParameterizedSparqlString pss(String sparql) {
        return new ParameterizedSparqlString(PREFIXES + sparql);
    }

    public static void setString(ParameterizedSparqlString pss, String name, String value) {
        pss.setParam(name, NodeFactory.createLiteralString(value));
    }

    public static void setIri(ParameterizedSparqlString pss, String name, String iri) {
        pss.setParam(name, NodeFactory.createURI(iri));
    }

    public static void setInt(ParameterizedSparqlString pss, String name, int value) {
        pss.setParam(name, NodeFactory.createLiteralByValue(Integer.valueOf(value), XSDDatatype.XSDinteger));
    }

    public static void setDateTime(ParameterizedSparqlString pss, String name, String isoValue) {
        pss.setParam(name, NodeFactory.createLiteralDT(isoValue, XSDDatatype.XSDdateTime));
    }

    /**
     * Renders the query with LIMIT and OFFSET as parameters in the text. Parsing and
     * re-serializing every query through QueryFactory on the client cost more than the
     * store needs for these queries (measured), so the values go into the text and the
     * store sees an ordinary LIMIT/OFFSET (D85). A zero offset is omitted.
     */
    public static String withLimit(ParameterizedSparqlString pss, long limit, long offset) {
        pss.append(" LIMIT ?p__limit");
        pss.setParam("p__limit", NodeFactory.createLiteralByValue(Long.valueOf(limit), XSDDatatype.XSDinteger));
        if (offset > 0) {
            pss.append(" OFFSET ?p__offset");
            pss.setParam("p__offset", NodeFactory.createLiteralByValue(Long.valueOf(offset), XSDDatatype.XSDinteger));
        }
        return pss.toString();
    }

    public static String render(ParameterizedSparqlString pss) {
        return pss.toString();
    }

    /** The bindings of a sparql-results+json answer as a list of variable to lexical value maps. */
    public static List<Map<String, String>> bindings(JsonNode result) {
        List<Map<String, String>> rows = new ArrayList<>();
        JsonNode bindings = result.path("results").path("bindings");
        if (!bindings.isArray()) {
            return rows;
        }
        for (JsonNode binding : bindings) {
            Map<String, String> row = new LinkedHashMap<>();
            for (Map.Entry<String, JsonNode> entry : binding.properties()) {
                row.put(entry.getKey(), entry.getValue().path("value").asText());
            }
            rows.add(row);
        }
        return rows;
    }

    public static boolean ask(JsonNode result) {
        return result.path("boolean").asBoolean(false);
    }

    public static String value(Map<String, String> row, String var) {
        return row.get(var);
    }

    public static int intValue(Map<String, String> row, String var) {
        return Integer.parseInt(row.get(var));
    }

    /** An IN filter over string parameters: FILTER(?var IN (?p0, ?p1, ...)). */
    public static String inFilter(String var, String paramPrefix, int count) {
        StringBuilder sb = new StringBuilder("FILTER(?").append(var).append(" IN (");
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append("?").append(paramPrefix).append(i);
        }
        sb.append("))");
        return sb.toString();
    }

    /**
     * A VALUES block that drives the join from bound values: VALUES ?var { ?p0 ?p1 ... }.
     * The store answers these with index lookups per value, where an IN filter over the
     * same values scans every candidate row (measured: 450-725 ms against 60 ms for the
     * 100-reference search at seed scale).
     */
    public static String values(String var, String paramPrefix, int count) {
        StringBuilder sb = new StringBuilder("VALUES ?").append(var).append(" { ");
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                sb.append(' ');
            }
            sb.append('?').append(paramPrefix).append(i);
        }
        return sb.append(" } ").toString();
    }

    /** A VALUES block of pairs: VALUES (?var1 ?var2) { (?p0 ?q0) (?p1 ?q1) ... }. */
    public static String valuesPairs(String var1, String var2, String prefix1, String prefix2, int count) {
        StringBuilder sb = new StringBuilder("VALUES (?")
                .append(var1)
                .append(" ?")
                .append(var2)
                .append(") { ");
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                sb.append(' ');
            }
            sb.append("(?")
                    .append(prefix1)
                    .append(i)
                    .append(" ?")
                    .append(prefix2)
                    .append(i)
                    .append(')');
        }
        return sb.append(" } ").toString();
    }

    public static void setStrings(ParameterizedSparqlString pss, String paramPrefix, List<String> values) {
        for (int i = 0; i < values.size(); i++) {
            setString(pss, paramPrefix + i, values.get(i));
        }
    }

    public static Var var(String name) {
        return Var.alloc(name);
    }
}
