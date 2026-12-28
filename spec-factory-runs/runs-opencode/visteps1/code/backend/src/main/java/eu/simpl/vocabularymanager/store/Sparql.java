package eu.simpl.vocabularymanager.store;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.jena.datatypes.xsd.XSDDatatype;
import org.apache.jena.graph.NodeFactory;
import org.apache.jena.query.ParameterizedSparqlString;
import org.apache.jena.query.Query;
import org.apache.jena.query.QueryFactory;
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

    /** Renders the query with LIMIT and OFFSET set on the Query object, not in the string. */
    public static String withLimit(ParameterizedSparqlString pss, long limit, long offset) {
        Query query = QueryFactory.create(pss.toString());
        query.setLimit(limit);
        if (offset > 0) {
            query.setOffset(offset);
        }
        return query.toString();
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

    public static void setStrings(ParameterizedSparqlString pss, String paramPrefix, List<String> values) {
        for (int i = 0; i < values.size(); i++) {
            setString(pss, paramPrefix + i, values.get(i));
        }
    }

    public static Var var(String name) {
        return Var.alloc(name);
    }
}
