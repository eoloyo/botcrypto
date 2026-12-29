package eu.simpl.vocabulary.store;

import eu.simpl.vocabulary.store.Rows.ExternalRow;
import eu.simpl.vocabulary.store.Rows.NameVersion;
import eu.simpl.vocabulary.store.Rows.Page;
import eu.simpl.vocabulary.store.Rows.ReferenceData;
import eu.simpl.vocabulary.store.Rows.VocabRef;
import eu.simpl.vocabulary.store.Rows.VersionRef;
import eu.simpl.vocabulary.store.Rows.VersionRow;
import eu.simpl.vocabulary.store.Rows.VocabularyRow;
import java.io.StringWriter;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.jena.datatypes.xsd.XSDDatatype;
import org.apache.jena.graph.NodeFactory;
import org.apache.jena.query.ParameterizedSparqlString;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFDataMgr;
import org.springframework.stereotype.Component;

/**
 * Builds every SPARQL query and update with Jena ParameterizedSparqlString, never by joining
 * strings with values (D94). Filtering, sorting and paging run in the store with ORDER BY,
 * LIMIT, OFFSET and a COUNT query (D85). Writes are conditional updates (D82).
 */
@Component
public class StoreClient {

    private static final Duration READ_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration UPDATE_TIMEOUT = Duration.ofSeconds(45);
    private static final Duration HEALTH_TIMEOUT = Duration.ofSeconds(2);
    private static final String G_INT = "<" + Sparql.GRAPH_INTERNAL + ">";
    private static final String G_EXT = "<" + Sparql.GRAPH_EXTERNAL + ">";
    private static final String G_STAGING = "<" + Sparql.GRAPH_STAGING + ">";

    private final StoreGateway gateway;

    public StoreClient(StoreGateway gateway) {
        this.gateway = gateway;
    }

    // ---------------------------------------------------------------- reads

    private static ParameterizedSparqlString pss() {
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        pss.append(Sparql.PREFIXES);
        return pss;
    }

    /** Integers are xsd:integer everywhere, so params term-match the stored values (D91). */
    private static org.apache.jena.graph.Node intNode(int value) {
        return NodeFactory.createLiteralDT(Integer.toString(value), XSDDatatype.XSDinteger);
    }

    /** Page offsets are long: the largest page times the page size overflows an int (D91, D22). */
    private static org.apache.jena.graph.Node longNode(long value) {
        return NodeFactory.createLiteralDT(Long.toString(value), XSDDatatype.XSDinteger);
    }

    private static void dateTime(ParameterizedSparqlString pss, String param, Instant value) {
        pss.setParam(param, NodeFactory.createLiteralDT(value.toString(), XSDDatatype.XSDdateTime));
    }

    private static VocabularyRow toVocabularyRow(Row row) {
        return new VocabularyRow(row.get("iri"), row.get("name"), row.get("status"), row.get("createdBy"),
                Instant.parse(row.get("created")), Instant.parse(row.get("updated")),
                Integer.parseInt(row.get("latestVersion")), row.get("latestVersionIri"),
                row.get("latestDescription"), row.get("lastRequestId"));
    }

    private static VersionRow toVersionRow(Row row) {
        return new VersionRow(row.get("iri"), row.get("name"), Integer.parseInt(row.get("version")),
                row.get("description"), row.get("changelog"), row.get("status"), row.get("createdBy"),
                Instant.parse(row.get("created")), Instant.parse(row.get("updated")),
                row.get("contentSha256"), row.get("requestId"));
    }

    private static final String VOCAB_COLS = "?iri ?name ?status ?createdBy ?created ?updated ?latestVersion "
            + "?latestVersionIri ?latestDescription ?lastRequestId";

    private static final String VOCAB_PATTERN = "?iri a vm:Vocabulary ; vm:name ?name ; vm:status ?status ; "
            + "vm:createdBy ?createdBy ; vm:creationDate ?created ; vm:lastUpdateDate ?updated ; "
            + "vm:latestVersion ?latestVersion ; vm:latestVersionIri ?latestVersionIri ; "
            + "vm:latestDescription ?latestDescription . "
            + "OPTIONAL { ?iri vm:lastRequestId ?lastRequestId }";

    public Optional<VocabularyRow> findVocabulary(String name) {
        ParameterizedSparqlString pss = pss();
        pss.append("SELECT " + VOCAB_COLS + " WHERE { GRAPH " + G_INT + " { " + VOCAB_PATTERN
                + " FILTER(?name = ?pName) } } LIMIT 2");
        pss.setLiteral("pName", name);
        List<Row> rows = gateway.query(pss.toString(), READ_TIMEOUT);
        return rows.isEmpty() ? Optional.empty() : Optional.of(toVocabularyRow(rows.get(0)));
    }

    public Optional<VocabularyRow> findVocabularyIgnoreCase(String name) {
        ParameterizedSparqlString pss = pss();
        pss.append("SELECT " + VOCAB_COLS + " WHERE { GRAPH " + G_INT + " { " + VOCAB_PATTERN
                + " FILTER(LCASE(?name) = LCASE(?pName)) } } LIMIT 2");
        pss.setLiteral("pName", name);
        List<Row> rows = gateway.query(pss.toString(), READ_TIMEOUT);
        return rows.isEmpty() ? Optional.empty() : Optional.of(toVocabularyRow(rows.get(0)));
    }

    /** The filter of GET /vocabularies (D19, D20, D23). */
    public record VocabFilter(String nameContains, String status, Instant createdFrom, Instant createdTo,
                              Instant createdExact, Instant updatedFrom, Instant updatedTo, Instant updatedExact,
                              String sort) {
    }

    private static String vocabFilters(ParameterizedSparqlString pss, VocabFilter f) {
        StringBuilder sb = new StringBuilder();
        if (f.nameContains() != null) {
            sb.append(" FILTER(CONTAINS(LCASE(?name), LCASE(?pNameFilter)))");
            pss.setLiteral("pNameFilter", f.nameContains());
        }
        if (f.status() != null) {
            sb.append(" FILTER(?status = ?pStatus)");
            pss.setLiteral("pStatus", f.status());
        }
        if (f.createdFrom() != null) {
            sb.append(" FILTER(?created >= ?pCreatedFrom && ?created < ?pCreatedTo)");
            dateTime(pss, "pCreatedFrom", f.createdFrom());
            dateTime(pss, "pCreatedTo", f.createdTo());
        }
        if (f.createdExact() != null) {
            sb.append(" FILTER(?created = ?pCreatedExact)");
            dateTime(pss, "pCreatedExact", f.createdExact());
        }
        if (f.updatedFrom() != null) {
            sb.append(" FILTER(?updated >= ?pUpdatedFrom && ?updated < ?pUpdatedTo)");
            dateTime(pss, "pUpdatedFrom", f.updatedFrom());
            dateTime(pss, "pUpdatedTo", f.updatedTo());
        }
        if (f.updatedExact() != null) {
            sb.append(" FILTER(?updated = ?pUpdatedExact)");
            dateTime(pss, "pUpdatedExact", f.updatedExact());
        }
        return sb.toString();
    }

    private static String vocabSort(String sort) {
        return switch (sort) {
            case "-name" -> "ORDER BY DESC(?name)";
            case "status" -> "ORDER BY ?status ?name";
            case "-status" -> "ORDER BY DESC(?status) ?name";
            case "creationDate" -> "ORDER BY ?created ?name";
            case "-creationDate" -> "ORDER BY DESC(?created) ?name";
            case "lastUpdated" -> "ORDER BY ?updated ?name";
            case "-lastUpdated" -> "ORDER BY DESC(?updated) ?name";
            default -> "ORDER BY ?name";
        };
    }

    public Page<VocabularyRow> listVocabularies(VocabFilter filter, int page, int pageSize) {
        ParameterizedSparqlString pss = pss();
        String filters = vocabFilters(pss, filter);
        pss.append("SELECT " + VOCAB_COLS + " WHERE { GRAPH " + G_INT + " { " + VOCAB_PATTERN + filters + " } } "
                + vocabSort(filter.sort()) + " LIMIT ?pLimit OFFSET ?pOffset");
        pss.setParam("pLimit", intNode(pageSize));
        pss.setParam("pOffset", longNode((long) (page - 1) * pageSize));
        List<Row> rows = gateway.query(pss.toString(), READ_TIMEOUT);

        ParameterizedSparqlString count = pss();
        vocabFilters(count, filter);
        count.append("SELECT (COUNT(?iri) AS ?total) WHERE { GRAPH " + G_INT + " { ?iri a vm:Vocabulary ; "
                + "vm:name ?name ; vm:status ?status ; vm:creationDate ?created ; vm:lastUpdateDate ?updated . "
                + vocabFilters(count, filter) + " } }");
        long total = count(count);
        List<VocabularyRow> items = new ArrayList<>();
        for (Row row : rows) {
            items.add(toVocabularyRow(row));
        }
        return new Page<>(items, total);
    }

    private long count(ParameterizedSparqlString count) {
        List<Row> rows = gateway.query(count.toString(), READ_TIMEOUT);
        if (rows.isEmpty() || rows.get(0).get("total") == null) {
            return 0;
        }
        return Long.parseLong(rows.get(0).get("total"));
    }

    private static final String VERSION_COLS = "?iri ?name ?version ?description ?changelog ?status ?createdBy "
            + "?created ?updated ?contentSha256 ?requestId";

    private static final String VERSION_PATTERN = "?vocab a vm:Vocabulary ; vm:name ?name . "
            + "FILTER(?name = ?pName) . "
            + "?iri a vm:VocabularyVersion ; vm:vocabulary ?vocab ; vm:version ?version ; "
            + "vm:description ?description ; vm:changelog ?changelog ; vm:status ?status ; "
            + "vm:createdBy ?createdBy ; vm:creationDate ?created ; vm:lastUpdateDate ?updated ; "
            + "vm:contentSha256 ?contentSha256 . OPTIONAL { ?iri vm:requestId ?requestId }";

    private static String versionSort(String sort) {
        return switch (sort) {
            case "status" -> "ORDER BY ?status DESC(?version)";
            case "-status" -> "ORDER BY DESC(?status) DESC(?version)";
            case "creationDate" -> "ORDER BY ?created DESC(?version)";
            case "-creationDate" -> "ORDER BY DESC(?created) DESC(?version)";
            default -> "ORDER BY DESC(?version)";
        };
    }

    public Page<VersionRow> listVersions(String name, String sort, int page, int pageSize) {
        ParameterizedSparqlString pss = pss();
        pss.append("SELECT " + VERSION_COLS + " WHERE { GRAPH " + G_INT + " { " + VERSION_PATTERN + " } } "
                + versionSort(sort) + " LIMIT ?pLimit OFFSET ?pOffset");
        pss.setLiteral("pName", name);
        pss.setParam("pLimit", intNode(pageSize));
        pss.setParam("pOffset", longNode((long) (page - 1) * pageSize));
        List<Row> rows = gateway.query(pss.toString(), READ_TIMEOUT);

        ParameterizedSparqlString count = pss();
        count.append("SELECT (COUNT(?iri) AS ?total) WHERE { GRAPH " + G_INT + " { " + VERSION_PATTERN + " } }");
        count.setLiteral("pName", name);
        long total = count(count);
        List<VersionRow> items = new ArrayList<>();
        for (Row row : rows) {
            items.add(toVersionRow(row));
        }
        return new Page<>(items, total);
    }

    public Optional<VersionRow> findVersion(String name, int version) {
        ParameterizedSparqlString pss = pss();
        pss.append("SELECT " + VERSION_COLS + " WHERE { GRAPH " + G_INT + " { " + VERSION_PATTERN
                + " FILTER(?version = ?pVersion) } } LIMIT 2");
        pss.setLiteral("pName", name);
        pss.setParam("pVersion", intNode(version));
        List<Row> rows = gateway.query(pss.toString(), READ_TIMEOUT);
        return rows.isEmpty() ? Optional.empty() : Optional.of(toVersionRow(rows.get(0)));
    }

    public Optional<String> content(String versionIri) {
        ParameterizedSparqlString pss = pss();
        pss.append("SELECT ?content WHERE { GRAPH " + G_INT + " { ?pIri vm:content ?content } } LIMIT 1");
        pss.setParam("pIri", NodeFactory.createURI(versionIri));
        List<Row> rows = gateway.query(pss.toString(), READ_TIMEOUT);
        return rows.isEmpty() ? Optional.empty() : Optional.ofNullable(rows.get(0).get("content"));
    }

    public List<VocabularyRow> vocabulariesByNames(List<String> names) {
        if (names.isEmpty()) {
            return List.of();
        }
        ParameterizedSparqlString pss = pss();
        StringBuilder values = new StringBuilder();
        for (int i = 0; i < names.size(); i++) {
            values.append("?pName").append(i).append(' ');
            pss.setLiteral("pName" + i, names.get(i));
        }
        pss.append("SELECT " + VOCAB_COLS + " WHERE { GRAPH " + G_INT + " { VALUES ?name { " + values + "} "
                + VOCAB_PATTERN + " } }");
        List<VocabularyRow> result = new ArrayList<>();
        for (Row row : gateway.query(pss.toString(), READ_TIMEOUT)) {
            result.add(toVocabularyRow(row));
        }
        return result;
    }

    public List<VersionRow> versionsByRefs(List<NameVersion> refs) {
        if (refs.isEmpty()) {
            return List.of();
        }
        ParameterizedSparqlString pss = pss();
        StringBuilder values = new StringBuilder();
        for (int i = 0; i < refs.size(); i++) {
            values.append("(?pName").append(i).append(" ?pVer").append(i).append(") ");
            pss.setLiteral("pName" + i, refs.get(i).name());
            pss.setParam("pVer" + i, intNode(refs.get(i).version()));
        }
        pss.append("SELECT ?iri ?name (?ver AS ?version) ?description ?changelog ?status ?createdBy ?created "
                + "?updated ?contentSha256 ?requestId WHERE { GRAPH " + G_INT + " { VALUES (?name ?ver) { " + values
                + "} ?vocab a vm:Vocabulary ; vm:name ?name . "
                + "?iri a vm:VocabularyVersion ; vm:vocabulary ?vocab ; vm:version ?ver ; "
                + "vm:description ?description ; vm:changelog ?changelog ; vm:status ?status ; "
                + "vm:createdBy ?createdBy ; vm:creationDate ?created ; vm:lastUpdateDate ?updated ; "
                + "vm:contentSha256 ?contentSha256 . OPTIONAL { ?iri vm:requestId ?requestId } } }");
        List<VersionRow> result = new ArrayList<>();
        for (Row row : gateway.query(pss.toString(), READ_TIMEOUT)) {
            result.add(new VersionRow(row.get("iri"), row.get("name"), Integer.parseInt(row.get("version")),
                    row.get("description"), row.get("changelog"), row.get("status"), row.get("createdBy"),
                    Instant.parse(row.get("created")), Instant.parse(row.get("updated")),
                    row.get("contentSha256"), row.get("requestId")));
        }
        return result;
    }

    /**
     * The one reference-check query per upload (Q5): the internal vocabularies named in the
     * references with their versions, and every registered external namespace and alias URI.
     */
    public ReferenceData referenceData(List<String> names) {
        ParameterizedSparqlString pss = pss();
        StringBuilder values = new StringBuilder();
        for (int i = 0; i < names.size(); i++) {
            values.append("?pName").append(i).append(' ');
            pss.setLiteral("pName" + i, names.get(i));
        }
        pss.append("SELECT ?kind ?name ?vocStatus ?ver ?verStatus ?ns WHERE { ");
        pss.append("{ GRAPH " + G_INT + " { VALUES ?name { " + values + "} "
                + "?vocab a vm:Vocabulary ; vm:name ?name ; vm:status ?vocStatus . "
                + "OPTIONAL { ?verIri vm:vocabulary ?vocab ; vm:version ?ver ; vm:status ?verStatus . } } "
                + "BIND(\"internal\" AS ?kind) } UNION { GRAPH " + G_EXT + " { ?ext a vm:ExternalVocabulary . "
                + "{ ?ext vm:namespaceUri ?ns } UNION { ?ext vm:aliasUri ?ns } } "
                + "BIND(\"external\" AS ?kind) } } LIMIT 100000");
        Map<String, VocabRef> vocabs = new HashMap<>();
        Map<String, List<VersionRef>> versions = new HashMap<>();
        Map<String, String> statuses = new HashMap<>();
        java.util.Set<String> externalUris = new java.util.HashSet<>();
        for (Row row : gateway.query(pss.toString(), READ_TIMEOUT)) {
            String kind = row.get("kind");
            if ("internal".equals(kind)) {
                String name = row.get("name");
                statuses.putIfAbsent(name, row.get("vocStatus"));
                if (row.get("ver") != null) {
                    versions.computeIfAbsent(name, k -> new ArrayList<>())
                            .add(new VersionRef(Integer.parseInt(row.get("ver")), row.get("verStatus")));
                }
            } else if (row.get("ns") != null) {
                externalUris.add(row.get("ns"));
            }
        }
        for (Map.Entry<String, String> entry : statuses.entrySet()) {
            vocabs.put(entry.getKey(), new VocabRef(entry.getValue(),
                    versions.getOrDefault(entry.getKey(), List.of())));
        }
        return new ReferenceData(vocabs, externalUris);
    }

    // ---------------------------------------------------------------- external reads

    private List<ExternalRow> assembleExternal(List<Row> rows) {
        Map<String, ExternalRow> byIri = new LinkedHashMap<>();
        Map<String, List<String>> aliases = new HashMap<>();
        for (Row row : rows) {
            String iri = row.get("iri");
            aliases.computeIfAbsent(iri, k -> new ArrayList<>());
            if (row.get("alias") != null) {
                aliases.get(iri).add(row.get("alias"));
            }
            byIri.putIfAbsent(iri, new ExternalRow(iri, row.get("name"), row.get("ns"), List.of(),
                    row.get("src"), row.get("desc"), row.get("createdBy"),
                    row.get("created") != null ? Instant.parse(row.get("created")) : null, row.get("requestId")));
        }
        List<ExternalRow> result = new ArrayList<>();
        for (Map.Entry<String, ExternalRow> entry : byIri.entrySet()) {
            ExternalRow row = entry.getValue();
            result.add(new ExternalRow(row.iri(), row.name(), row.namespaceUri(),
                    List.copyOf(aliases.getOrDefault(entry.getKey(), List.of())), row.sourceUri(),
                    row.description(), row.createdBy(), row.creationDate(), row.requestId()));
        }
        return result;
    }

    private static final String EXTERNAL_COLS = "?iri ?name ?ns ?alias ?src ?desc ?createdBy ?created ?requestId";

    private static final String EXTERNAL_PATTERN = "?iri a vm:ExternalVocabulary ; vm:name ?name ; "
            + "vm:namespaceUri ?ns ; vm:createdBy ?createdBy ; vm:creationDate ?created . "
            + "OPTIONAL { ?iri vm:aliasUri ?alias } OPTIONAL { ?iri vm:sourceUri ?src } "
            + "OPTIONAL { ?iri vm:description ?desc } OPTIONAL { ?iri vm:requestId ?requestId }";

    public List<ExternalRow> allExternal() {
        ParameterizedSparqlString pss = pss();
        pss.append("SELECT " + EXTERNAL_COLS + " WHERE { GRAPH " + G_EXT + " { " + EXTERNAL_PATTERN + " } } "
                + "LIMIT 10000");
        return assembleExternal(gateway.query(pss.toString(), READ_TIMEOUT));
    }

    public Optional<ExternalRow> findExternal(String name) {
        ParameterizedSparqlString pss = pss();
        pss.append("SELECT " + EXTERNAL_COLS + " WHERE { GRAPH " + G_EXT + " { " + EXTERNAL_PATTERN
                + " FILTER(?name = ?pName) } } LIMIT 1000");
        pss.setLiteral("pName", name);
        List<ExternalRow> rows = assembleExternal(gateway.query(pss.toString(), READ_TIMEOUT));
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    public Optional<ExternalRow> findExternalIgnoreCase(String name) {
        ParameterizedSparqlString pss = pss();
        pss.append("SELECT " + EXTERNAL_COLS + " WHERE { GRAPH " + G_EXT + " { " + EXTERNAL_PATTERN
                + " FILTER(LCASE(?name) = LCASE(?pName)) } } LIMIT 1000");
        pss.setLiteral("pName", name);
        List<ExternalRow> rows = assembleExternal(gateway.query(pss.toString(), READ_TIMEOUT));
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    public Page<ExternalRow> listExternal(int page, int pageSize) {
        ParameterizedSparqlString pss = pss();
        pss.append("SELECT ?iri WHERE { GRAPH " + G_EXT
                + " { ?iri a vm:ExternalVocabulary ; vm:name ?name } } ORDER BY ?name LIMIT ?pLimit OFFSET ?pOffset");
        pss.setParam("pLimit", intNode(pageSize));
        pss.setParam("pOffset", longNode((long) (page - 1) * pageSize));
        List<Row> idRows = gateway.query(pss.toString(), READ_TIMEOUT);

        ParameterizedSparqlString count = pss();
        count.append("SELECT (COUNT(?iri) AS ?total) WHERE { GRAPH " + G_EXT
                + " { ?iri a vm:ExternalVocabulary ; vm:name ?name } }");
        long total = count(count);

        if (idRows.isEmpty()) {
            return new Page<>(List.of(), total);
        }
        ParameterizedSparqlString full = pss();
        StringBuilder values = new StringBuilder();
        for (int i = 0; i < idRows.size(); i++) {
            values.append("?pIri").append(i).append(' ');
            full.setParam("pIri" + i, NodeFactory.createURI(idRows.get(i).get("iri")));
        }
        full.append("SELECT " + EXTERNAL_COLS + " WHERE { GRAPH " + G_EXT + " { VALUES ?iri { " + values + "} "
                + EXTERNAL_PATTERN + " } }");
        List<ExternalRow> items = assembleExternal(gateway.query(full.toString(), READ_TIMEOUT));
        items.sort(java.util.Comparator.comparing(ExternalRow::name));
        return new Page<>(items, total);
    }

    public Optional<String> externalContent(String iri) {
        ParameterizedSparqlString pss = pss();
        pss.append("SELECT ?content WHERE { GRAPH " + G_EXT + " { ?pIri vm:content ?content } } LIMIT 1");
        pss.setParam("pIri", NodeFactory.createURI(iri));
        List<Row> rows = gateway.query(pss.toString(), READ_TIMEOUT);
        return rows.isEmpty() ? Optional.empty() : Optional.ofNullable(rows.get(0).get("content"));
    }

    // ---------------------------------------------------------------- writes (conditional, D82)

    /**
     * Stages the content literal in the staging graph under a request-unique IRI, through the Graph
     * Store protocol. The SPARQL endpoint parses large request bodies quadratically and would blow
     * the 45 s update timeout (D44); the Graph Store endpoint parses the same body in linear time.
     * The guarded update then moves the triple into its target graph, so the write stays atomic.
     */
    private String stageContent(String requestId, String content) {
        String stagingIri = Sparql.ID_BASE + "staging/" + requestId;
        Model model = ModelFactory.createDefaultModel();
        model.add(model.createResource(stagingIri), model.createProperty(Sparql.NS + "content"), content);
        StringWriter writer = new StringWriter();
        RDFDataMgr.write(writer, model, Lang.TURTLE);
        gateway.postGraph(Sparql.GRAPH_STAGING, writer.toString(), UPDATE_TIMEOUT);
        return stagingIri;
    }

    /** Unconditional cleanup of the own staging triples, appended to every content write. */
    private static String stagingCleanup() {
        return "DELETE WHERE { GRAPH " + G_STAGING + " { ?pStagingIri ?p ?o } }";
    }

    public void insertVocabularyConditional(String name, String createdBy, Instant now, String description,
                                            String changelog, String content, String sha, String requestId) {
        String stagingIri = stageContent(requestId, content);
        ParameterizedSparqlString pss = pss();
        pss.append("INSERT { GRAPH " + G_INT + " { "
                + "?pVocabIri a vm:Vocabulary ; vm:name ?pName ; vm:status \"ACTIVE\" ; vm:createdBy ?pCreatedBy ; "
                + "vm:creationDate ?pNow ; vm:lastUpdateDate ?pNow ; vm:latestVersion ?pOne ; "
                + "vm:latestVersionIri ?pVerIri ; vm:latestDescription ?pDescription ; "
                + "vm:lastRequestId ?pRequestId . "
                + "?pVerIri a vm:VocabularyVersion ; vm:vocabulary ?pVocabIri ; vm:name ?pName ; vm:version ?pOne ; "
                + "vm:description ?pDescription ; vm:changelog ?pChangelog ; vm:status \"ACTIVE\" ; "
                + "vm:createdBy ?pCreatedBy ; vm:creationDate ?pNow ; vm:lastUpdateDate ?pNow ; "
                + "vm:content ?c ; vm:contentSha256 ?pSha ; vm:requestId ?pRequestId . } } "
                + "WHERE { GRAPH " + G_STAGING + " { ?pStagingIri vm:content ?c } "
                + "FILTER NOT EXISTS { GRAPH " + G_INT + " { ?v a vm:Vocabulary ; vm:name ?existing . "
                + "FILTER(LCASE(?existing) = LCASE(?pName)) } } }");
        pss.append(" ; ");
        pss.append(stagingCleanup());
        pss.setParam("pStagingIri", NodeFactory.createURI(stagingIri));
        pss.setParam("pVocabIri", NodeFactory.createURI(Sparql.vocabularyIri(name)));
        pss.setParam("pVerIri", NodeFactory.createURI(Sparql.versionIri(name, 1)));
        pss.setLiteral("pName", name);
        pss.setLiteral("pCreatedBy", createdBy);
        dateTime(pss, "pNow", now);
        pss.setParam("pOne", intNode(1));
        pss.setLiteral("pDescription", description);
        pss.setLiteral("pChangelog", changelog);
        pss.setLiteral("pSha", sha);
        pss.setLiteral("pRequestId", requestId);
        gateway.update(pss.toString(), UPDATE_TIMEOUT);
    }

    /**
     * Creates the next version: deprecates every older ACTIVE version and inserts the new one,
     * both guarded by the latest version number still being the expected one (D82, D4).
     */
    public void insertVersionConditional(String name, int expectedLatest, int newVersion, String createdBy,
                                         Instant now, String description, String changelog, String content,
                                         String sha, String requestId) {
        String stagingIri = stageContent(requestId, content);
        ParameterizedSparqlString pss = pss();
        // B first: deprecate the older ACTIVE versions, guarded by the latest version number.
        pss.append("DELETE { GRAPH " + G_INT + " { ?oldVer vm:status \"ACTIVE\" ; vm:lastUpdateDate ?oldDate . } } "
                + "INSERT { GRAPH " + G_INT + " { ?oldVer vm:status \"DEPRECATED\" ; vm:lastUpdateDate ?pNow . } } "
                + "WHERE { GRAPH " + G_INT + " { ?vocab a vm:Vocabulary ; vm:name ?pName ; "
                + "vm:latestVersion ?pExpected . ?oldVer a vm:VocabularyVersion ; vm:vocabulary ?vocab ; "
                + "vm:status \"ACTIVE\" ; vm:lastUpdateDate ?oldDate . FILTER(?oldVer != ?pNewVerIri) } }");
        pss.append(" ; ");
        // A: insert the new version and move the vocabulary row, same guard, plus the staged content.
        pss.append("DELETE { GRAPH " + G_INT + " { ?vocab vm:lastUpdateDate ?vd ; vm:latestVersion ?lv ; "
                + "vm:latestVersionIri ?lvi ; vm:latestDescription ?ld ; vm:lastRequestId ?lr . } } "
                + "INSERT { GRAPH " + G_INT + " { ?vocab vm:lastUpdateDate ?pNow ; vm:latestVersion ?pNewVersion ; "
                + "vm:latestVersionIri ?pNewVerIri ; vm:latestDescription ?pDescription ; "
                + "vm:lastRequestId ?pRequestId . "
                + "?pNewVerIri a vm:VocabularyVersion ; vm:vocabulary ?vocab ; vm:name ?pName ; vm:version ?pNewVersion ; "
                + "vm:description ?pDescription ; vm:changelog ?pChangelog ; vm:status \"ACTIVE\" ; "
                + "vm:createdBy ?pCreatedBy ; vm:creationDate ?pNow ; vm:lastUpdateDate ?pNow ; "
                + "vm:content ?c ; vm:contentSha256 ?pSha ; vm:requestId ?pRequestId . } } "
                + "WHERE { GRAPH " + G_INT + " { ?vocab a vm:Vocabulary ; vm:name ?pName ; "
                + "vm:latestVersion ?pExpected ; vm:lastUpdateDate ?vd ; vm:latestVersion ?lv ; "
                + "vm:latestVersionIri ?lvi ; vm:latestDescription ?ld ; vm:lastRequestId ?lr . } "
                + "GRAPH " + G_STAGING + " { ?pStagingIri vm:content ?c } }");
        pss.append(" ; ");
        pss.append(stagingCleanup());
        pss.setParam("pStagingIri", NodeFactory.createURI(stagingIri));
        pss.setLiteral("pName", name);
        pss.setParam("pExpected", intNode(expectedLatest));
        pss.setParam("pNewVersion", intNode(newVersion));
        pss.setParam("pNewVerIri", NodeFactory.createURI(Sparql.versionIri(name, newVersion)));
        pss.setLiteral("pCreatedBy", createdBy);
        dateTime(pss, "pNow", now);
        pss.setLiteral("pDescription", description);
        pss.setLiteral("pChangelog", changelog);
        pss.setLiteral("pSha", sha);
        pss.setLiteral("pRequestId", requestId);
        gateway.update(pss.toString(), UPDATE_TIMEOUT);
    }

    public void updateVocabularyStatusConditional(String name, String expectedStatus, String newStatus, Instant now,
                                                  String requestId) {
        ParameterizedSparqlString pss = pss();
        pss.append("DELETE { GRAPH " + G_INT + " { ?vocab vm:status ?pExpectedStatus ; vm:lastUpdateDate ?vd ; "
                + "vm:lastRequestId ?lr . } } "
                + "INSERT { GRAPH " + G_INT + " { ?vocab vm:status ?pNewStatus ; vm:lastUpdateDate ?pNow ; "
                + "vm:lastRequestId ?pRequestId . } } "
                + "WHERE { GRAPH " + G_INT + " { ?vocab a vm:Vocabulary ; vm:name ?pName ; "
                + "vm:status ?pExpectedStatus ; vm:lastUpdateDate ?vd ; vm:lastRequestId ?lr . } }");
        pss.setLiteral("pName", name);
        pss.setLiteral("pExpectedStatus", expectedStatus);
        pss.setLiteral("pNewStatus", newStatus);
        dateTime(pss, "pNow", now);
        pss.setLiteral("pRequestId", requestId);
        gateway.update(pss.toString(), UPDATE_TIMEOUT);
    }

    /** Sets a version status and the vocabulary lastUpdateDate, guarded by the version status (D160, D82). */
    public void updateVersionStatusConditional(String name, int version, String expectedStatus, String newStatus,
                                               Instant now, String requestId) {
        ParameterizedSparqlString pss = pss();
        // B2 first: the vocabulary date, guarded by the version status.
        pss.append("DELETE { GRAPH " + G_INT + " { ?vocab vm:lastUpdateDate ?vd ; vm:lastRequestId ?lr . } } "
                + "INSERT { GRAPH " + G_INT + " { ?vocab vm:lastUpdateDate ?pNow ; "
                + "vm:lastRequestId ?pRequestId . } } "
                + "WHERE { GRAPH " + G_INT + " { ?pVerIri vm:status ?pExpectedStatus ; vm:vocabulary ?vocab . "
                + "?vocab a vm:Vocabulary ; vm:name ?pName ; vm:lastUpdateDate ?vd ; vm:lastRequestId ?lr . } }");
        pss.append(" ; ");
        // B1: the version itself, same guard.
        pss.append("DELETE { GRAPH " + G_INT + " { ?pVerIri vm:status ?pExpectedStatus ; vm:lastUpdateDate ?d ; "
                + "vm:requestId ?r . } } "
                + "INSERT { GRAPH " + G_INT + " { ?pVerIri vm:status ?pNewStatus ; vm:lastUpdateDate ?pNow ; "
                + "vm:requestId ?pRequestId . } } "
                + "WHERE { GRAPH " + G_INT + " { ?pVerIri vm:status ?pExpectedStatus ; vm:lastUpdateDate ?d ; "
                + "vm:requestId ?r . } }");
        pss.setParam("pVerIri", NodeFactory.createURI(Sparql.versionIri(name, version)));
        pss.setLiteral("pName", name);
        pss.setLiteral("pExpectedStatus", expectedStatus);
        pss.setLiteral("pNewStatus", newStatus);
        dateTime(pss, "pNow", now);
        pss.setLiteral("pRequestId", requestId);
        gateway.update(pss.toString(), UPDATE_TIMEOUT);
    }

    public void insertExternalConditional(ExternalRow external, String content, Instant now, String requestId) {
        String stagingIri = stageContent(requestId, content);
        ParameterizedSparqlString pss = pss();
        StringBuilder triples = new StringBuilder();
        triples.append("?pExtIri a vm:ExternalVocabulary ; vm:name ?pName ; vm:namespaceUri ?pNs ; ");
        for (int i = 0; i < external.aliasUris().size(); i++) {
            triples.append("vm:aliasUri ?pAlias").append(i).append(" ; ");
            pss.setLiteral("pAlias" + i, external.aliasUris().get(i));
        }
        if (external.sourceUri() != null) {
            triples.append("vm:sourceUri ?pSrc ; ");
            pss.setLiteral("pSrc", external.sourceUri());
        }
        if (external.description() != null) {
            triples.append("vm:description ?pDesc ; ");
            pss.setLiteral("pDesc", external.description());
        }
        triples.append("vm:createdBy ?pCreatedBy ; vm:creationDate ?pNow ; vm:content ?c ; "
                + "vm:requestId ?pRequestId .");
        pss.append("INSERT { GRAPH " + G_EXT + " { " + triples + " } } "
                + "WHERE { GRAPH " + G_STAGING + " { ?pStagingIri vm:content ?c } "
                + "FILTER NOT EXISTS { GRAPH " + G_EXT + " { ?e a vm:ExternalVocabulary ; vm:name ?en . "
                + "FILTER(LCASE(?en) = LCASE(?pName)) } } "
                + "FILTER NOT EXISTS { GRAPH " + G_EXT + " { ?e2 a vm:ExternalVocabulary ; vm:namespaceUri ?n2 . "
                + "FILTER(?n2 = ?pNs) } } }");
        pss.append(" ; ");
        pss.append(stagingCleanup());
        pss.setParam("pStagingIri", NodeFactory.createURI(stagingIri));
        pss.setParam("pExtIri", NodeFactory.createURI(external.iri()));
        pss.setLiteral("pName", external.name());
        pss.setLiteral("pNs", external.namespaceUri());
        pss.setLiteral("pCreatedBy", external.createdBy());
        dateTime(pss, "pNow", now);
        pss.setLiteral("pRequestId", requestId);
        gateway.update(pss.toString(), UPDATE_TIMEOUT);
    }

    public void deleteExternal(String iri) {
        ParameterizedSparqlString pss = pss();
        pss.append("DELETE WHERE { GRAPH " + G_EXT + " { ?pExtIri ?p ?o } }");
        pss.setParam("pExtIri", NodeFactory.createURI(iri));
        gateway.update(pss.toString(), UPDATE_TIMEOUT);
    }

    // ---------------------------------------------------------------- health

    /** One bounded call for GET /v1/health (D44, D134). */
    public boolean storeAnswers() {
        try {
            gateway.ask("ASK { ?s ?p ?o }", HEALTH_TIMEOUT);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
