package eu.europa.ec.simpl.vocabularymanager.store;

public final class RdfNames {
    public static final String VM = "urn:simpl:vocabulary-manager:";
    public static final String GRAPH_INTERNAL = VM + "graph:internal";
    public static final String GRAPH_EXTERNAL = VM + "graph:external";
    public static final String PREFIXES =
            "PREFIX vm: <" + VM + ">\n" + "PREFIX xsd: <http://www.w3.org/2001/XMLSchema#>\n";

    private RdfNames() {}

    public static String vocabularyUri(String name) {
        return VM + "vocabulary:" + name;
    }

    public static String versionUri(String name, int version) {
        return VM + "vocabulary:" + name + ":version:" + version;
    }

    public static String externalUri(String name) {
        return VM + "external:" + name;
    }

    public static String receiptUri(String id) {
        return VM + "receipt:" + id;
    }
}
