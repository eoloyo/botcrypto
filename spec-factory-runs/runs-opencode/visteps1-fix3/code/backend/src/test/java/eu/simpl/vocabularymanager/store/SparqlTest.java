package eu.simpl.vocabularymanager.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.simpl.vocabularymanager.TestSupport;
import java.util.List;
import java.util.Map;
import org.apache.jena.query.ParameterizedSparqlString;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class SparqlTest {

    private final ObjectMapper mapper = TestSupport.mapper();

    @Test
    void pssCarriesThePrefixes() {
        ParameterizedSparqlString pss = Sparql.pss("SELECT * WHERE { ?s ?p ?o }");
        String rendered = pss.toString();
        assertTrue(rendered.contains("PREFIX vm: <" + Sparql.VM + ">"));
        assertTrue(rendered.contains("PREFIX xsd: <" + Sparql.XSD + ">"));
        assertTrue(rendered.contains("SELECT * WHERE { ?s ?p ?o }"));
    }

    @Test
    void setStringSubstitutesALiteral() {
        ParameterizedSparqlString pss = Sparql.pss("SELECT * WHERE { ?s ?p ?name }");
        Sparql.setString(pss, "name", "Alpha");
        assertTrue(Sparql.render(pss).contains("\"Alpha\""));
    }

    @Test
    void setIriSubstitutesAnIri() {
        ParameterizedSparqlString pss = Sparql.pss("SELECT * WHERE { ?s ?p ?x }");
        Sparql.setIri(pss, "x", "http://example.com/A");
        assertTrue(Sparql.render(pss).contains("<http://example.com/A>"));
    }

    @Test
    void setIntSubstitutesAnInteger() {
        ParameterizedSparqlString pss = Sparql.pss("SELECT * WHERE { ?s ?p ?n }");
        Sparql.setInt(pss, "n", 5);
        assertTrue(Sparql.render(pss).contains("5"));
    }

    @Test
    void setDateTimeSubstitutesATypedLiteral() {
        ParameterizedSparqlString pss = Sparql.pss("SELECT * WHERE { ?s ?p ?d }");
        Sparql.setDateTime(pss, "d", "2025-01-01T00:00:00Z");
        String rendered = Sparql.render(pss);
        assertTrue(rendered.contains("2025-01-01T00:00:00Z"));
        assertTrue(rendered.contains("dateTime"));
    }

    @Test
    void withLimitSetsLimitAndOffsetOnTheQuery() {
        ParameterizedSparqlString pss = Sparql.pss("SELECT ?s WHERE { ?s ?p ?o }");
        String limited = Sparql.withLimit(pss, 10, 20);
        org.apache.jena.query.Query query = org.apache.jena.query.QueryFactory.create(limited);
        assertEquals(10, query.getLimit());
        assertEquals(20, query.getOffset());
    }

    @Test
    void withLimitOmitsZeroOffset() {
        ParameterizedSparqlString pss = Sparql.pss("SELECT ?s WHERE { ?s ?p ?o }");
        String limited = Sparql.withLimit(pss, 5, 0);
        org.apache.jena.query.Query query = org.apache.jena.query.QueryFactory.create(limited);
        assertEquals(5, query.getLimit());
        assertFalse(limited.contains("OFFSET"));
    }

    @Test
    void bindingsReadsTheResultRows() throws Exception {
        JsonNode result = mapper.readTree("{\"head\":{\"vars\":[\"name\"]},\"results\":{\"bindings\":["
                + "{\"name\":{\"type\":\"literal\",\"value\":\"Alpha\"}},"
                + "{\"name\":{\"type\":\"literal\",\"value\":\"Beta\"}}]}}");
        List<Map<String, String>> rows = Sparql.bindings(result);
        assertEquals(2, rows.size());
        assertEquals("Alpha", rows.get(0).get("name"));
        assertEquals("Beta", rows.get(1).get("name"));
    }

    @Test
    void bindingsOfAMalformedResultAreEmpty() throws Exception {
        assertTrue(Sparql.bindings(mapper.readTree("{}")).isEmpty());
        assertTrue(Sparql.bindings(mapper.readTree("{\"results\":{\"bindings\":{}}}"))
                .isEmpty());
    }

    @Test
    void askReadsTheBoolean() throws Exception {
        assertTrue(Sparql.ask(mapper.readTree("{\"boolean\":true}")));
        assertFalse(Sparql.ask(mapper.readTree("{\"boolean\":false}")));
        assertFalse(Sparql.ask(mapper.readTree("{}")));
    }

    @Test
    void valueAndIntValueReadColumns() {
        Map<String, String> row = Map.of("name", "Alpha", "version", "3");
        assertEquals("Alpha", Sparql.value(row, "name"));
        assertEquals(3, Sparql.intValue(row, "version"));
    }

    @Test
    void inFilterBuildsTheParameterList() {
        assertEquals("FILTER(?name IN (?p_n0, ?p_n1, ?p_n2))", Sparql.inFilter("name", "p_n", 3));
        assertEquals("FILTER(?name IN (?p_n0))", Sparql.inFilter("name", "p_n", 1));
        assertEquals("FILTER(?name IN ())", Sparql.inFilter("name", "p_n", 0));
    }

    @Test
    void valuesBuildsABlockOfParameters() {
        assertEquals("VALUES ?name { ?p_n0 ?p_n1 } ", Sparql.values("name", "p_n", 2));
        assertEquals("VALUES ?name {  } ", Sparql.values("name", "p_n", 0));
    }

    @Test
    void valuesPairsBuildsABlockOfParameterPairs() {
        assertEquals(
                "VALUES (?name ?version) { (?p_n0 ?p_v0) (?p_n1 ?p_v1) } ",
                Sparql.valuesPairs("name", "version", "p_n", "p_v", 2));
    }

    @Test
    void valuesRenderIntoValidSparql() {
        // The store must parse the rendered text: VALUES with substituted literals.
        ParameterizedSparqlString pss = Sparql.pss("SELECT ?name WHERE { GRAPH <" + Sparql.GRAPH + "> { "
                + Sparql.values("name", "p_n", 2) + "?v <" + Sparql.VM + "name> ?name . } }");
        Sparql.setStrings(pss, "p_n", List.of("Alpha", "Beta"));
        String rendered = Sparql.withLimit(pss, 3, 0);
        org.apache.jena.query.Query query = org.apache.jena.query.QueryFactory.create(rendered);
        assertEquals(3, query.getLimit());
        assertTrue(rendered.contains("\"Alpha\""));
        assertTrue(rendered.contains("\"Beta\""));
    }

    @Test
    void setStringsSetsEveryParameter() {
        ParameterizedSparqlString pss =
                Sparql.pss("SELECT * WHERE { ?s ?p ?o . " + Sparql.inFilter("o", "p_n", 2) + " }");
        Sparql.setStrings(pss, "p_n", List.of("a", "b"));
        String rendered = Sparql.render(pss);
        assertTrue(rendered.contains("\"a\""));
        assertTrue(rendered.contains("\"b\""));
    }

    @Test
    void varAllocatesANamedVariable() {
        assertEquals("x", Sparql.var("x").getName());
    }
}
