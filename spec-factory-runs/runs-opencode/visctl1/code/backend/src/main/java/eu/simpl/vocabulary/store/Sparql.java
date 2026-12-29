package eu.simpl.vocabulary.store;

/** Namespaces, graph names and resource IRIs of the physical model (D87). */
public final class Sparql {

    public static final String NS = "https://simpl-programme.eu/vocabulary-manager/ns#";
    public static final String GRAPH_INTERNAL = "https://simpl-programme.eu/vocabulary-manager/graph/internal";
    public static final String GRAPH_EXTERNAL = "https://simpl-programme.eu/vocabulary-manager/graph/external";
    /** Transient write-staging graph: content arrives here through the Graph Store protocol and is
     *  moved into the internal or external graph by the guarded update (D82). No read ever queries it. */
    public static final String GRAPH_STAGING = "https://simpl-programme.eu/vocabulary-manager/graph/staging";
    public static final String ID_BASE = "https://simpl-programme.eu/vocabulary-manager/id/";

    public static final String PREFIXES = "PREFIX vm: <" + NS + ">\n"
            + "PREFIX xsd: <http://www.w3.org/2001/XMLSchema#>\n";

    private Sparql() {
    }

    public static String vocabularyIri(String name) {
        return ID_BASE + "vocabulary/" + name;
    }

    public static String versionIri(String name, int version) {
        return vocabularyIri(name) + "/versions/" + version;
    }

    public static String externalIri(String name) {
        return ID_BASE + "external-vocabulary/" + name;
    }
}
