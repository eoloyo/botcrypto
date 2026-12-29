package eu.simpl.vocabulary.store;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SparqlTest {

    @Test
    void constantsMatchThePhysicalModel() {
        assertEquals("https://simpl-programme.eu/vocabulary-manager/ns#", Sparql.NS);
        assertEquals("https://simpl-programme.eu/vocabulary-manager/graph/internal", Sparql.GRAPH_INTERNAL);
        assertEquals("https://simpl-programme.eu/vocabulary-manager/graph/external", Sparql.GRAPH_EXTERNAL);
        assertEquals("https://simpl-programme.eu/vocabulary-manager/id/", Sparql.ID_BASE);
    }

    @Test
    void prefixesDeclareVmAndXsd() {
        assertEquals("PREFIX vm: <" + Sparql.NS + ">\n"
                + "PREFIX xsd: <http://www.w3.org/2001/XMLSchema#>\n", Sparql.PREFIXES);
    }

    @Test
    void buildsResourceIris() {
        assertEquals(Sparql.ID_BASE + "vocabulary/countries", Sparql.vocabularyIri("countries"));
        assertEquals(Sparql.ID_BASE + "vocabulary/countries/versions/3", Sparql.versionIri("countries", 3));
        assertEquals(Sparql.ID_BASE + "vocabulary/countries/versions/0", Sparql.versionIri("countries", 0));
        assertEquals(Sparql.ID_BASE + "external-vocabulary/eu", Sparql.externalIri("eu"));
    }
}
