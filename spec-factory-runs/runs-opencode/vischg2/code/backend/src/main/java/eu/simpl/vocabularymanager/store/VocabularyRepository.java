package eu.simpl.vocabularymanager.store;

import eu.simpl.vocabularymanager.store.StoreModels.ExternalConflict;
import eu.simpl.vocabularymanager.store.StoreModels.ExternalRow;
import eu.simpl.vocabularymanager.store.StoreModels.LatestInfo;
import eu.simpl.vocabularymanager.store.StoreModels.Page;
import eu.simpl.vocabularymanager.store.StoreModels.ReceiptTarget;
import eu.simpl.vocabularymanager.store.StoreModels.ReferenceRow;
import eu.simpl.vocabularymanager.store.StoreModels.VersionRow;
import eu.simpl.vocabularymanager.store.StoreModels.VocabularyRow;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.jena.query.ParameterizedSparqlString;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.JsonNode;

/**
 * All store access of the component. Filtering, sorting and paging run in the store: every list
 * query has ORDER BY, LIMIT and OFFSET, and the total comes from a COUNT query (D85). Writes are
 * conditional store updates guarded on the state the request read (D82), each in one store
 * transaction (D8), with a receipt that proves which request wrote (D176).
 */
@Repository
public class VocabularyRepository {

    static final String G = "<" + Sparql.GRAPH + ">";

    /**
     * Content is stored as chunks of at most CHUNK_CHARS base64 characters, each with a zero-padded
     * index prefix. Two store limits decide the size: one single multi-megabyte literal makes the
     * store need seconds per write (measured 6.6 s for 2 MB against 0.7 s for the same data in
     * 256 KB chunks), and every ParameterizedSparqlString parameter costs one full-text pass at
     * render time, so fewer, larger chunks also keep the render linear in practice. The prefix makes
     * the lexical order of the chunks the content order.
     */
    static final int CHUNK_CHARS = 262144;

    static final int CHUNK_PREFIX_LENGTH = 7; // six digits plus ':'
    static final long MAX_CHUNKS = 100000;

    private final FusekiClient fuseki;

    public VocabularyRepository(FusekiClient fuseki) {
        this.fuseki = fuseki;
    }

    /** The base64 content split into index-prefixed chunks; always at least one chunk. */
    static List<String> contentChunks(String contentBase64) {
        List<String> chunks = new ArrayList<>();
        if (contentBase64.isEmpty()) {
            chunks.add("000000:");
            return chunks;
        }
        int index = 0;
        for (int pos = 0; pos < contentBase64.length(); pos += CHUNK_CHARS) {
            String part = contentBase64.substring(pos, Math.min(pos + CHUNK_CHARS, contentBase64.length()));
            chunks.add(String.format(java.util.Locale.ROOT, "%06d:", index++) + part);
        }
        return chunks;
    }

    /** Appends one vm:contentChunk triple placeholder per chunk to an INSERT pattern. */
    private static void appendChunkPlaceholders(StringBuilder insert, String nodeVar, String paramBase, int count) {
        for (int i = 0; i < count; i++) {
            insert.append(' ')
                    .append(nodeVar)
                    .append(" vm:contentChunk ?")
                    .append(paramBase)
                    .append(i)
                    .append(" .");
        }
    }

    private static void setChunkParams(ParameterizedSparqlString pss, String paramBase, List<String> chunks) {
        for (int i = 0; i < chunks.size(); i++) {
            Sparql.setString(pss, paramBase + i, chunks.get(i));
        }
    }

    /** Reassembles the content bytes from chunk rows ordered by their index prefix. */
    private static byte[] decodeChunks(List<Map<String, String>> rows) {
        StringBuilder base64 = new StringBuilder();
        for (Map<String, String> row : rows) {
            String chunk = row.get("chunk");
            base64.append(chunk.substring(CHUNK_PREFIX_LENGTH));
        }
        return java.util.Base64.getDecoder().decode(base64.toString());
    }

    // ---------------------------------------------------------------- reads

    public record VocabularyFilter(
            String nameContains, String status, DateFilter creationDate, DateFilter lastUpdated) {}

    public record DateFilter(String equal, String from, String to) {
        public static DateFilter day(String from, String to) {
            return new DateFilter(null, from, to);
        }

        public static DateFilter instant(String equal) {
            return new DateFilter(equal, null, null);
        }
    }

    private static String dateFilter(String var, DateFilter f) {
        if (f == null) {
            return "";
        }
        if (f.equal() != null) {
            return " FILTER(?" + var + " = ?p_" + var + "Eq)";
        }
        return " FILTER(?" + var + " >= ?p_" + var + "From && ?" + var + " < ?p_" + var + "To)";
    }

    private static void setDateFilter(ParameterizedSparqlString pss, String var, DateFilter f) {
        if (f == null) {
            return;
        }
        if (f.equal() != null) {
            Sparql.setDateTime(pss, "p_" + var + "Eq", f.equal());
        } else {
            Sparql.setDateTime(pss, "p_" + var + "From", f.from());
            Sparql.setDateTime(pss, "p_" + var + "To", f.to());
        }
    }

    private static final Map<String, String> VOCABULARY_SORTS = Map.of(
            "name", "ORDER BY ?name",
            "-name", "ORDER BY DESC(?name)",
            "status", "ORDER BY ?status ?name",
            "-status", "ORDER BY DESC(?status) ?name",
            "creationDate", "ORDER BY ?creationDate ?name",
            "-creationDate", "ORDER BY DESC(?creationDate) ?name",
            "lastUpdated", "ORDER BY ?lastUpdateDate ?name",
            "-lastUpdated", "ORDER BY DESC(?lastUpdateDate) ?name");

    private static final Map<String, String> VERSION_SORTS = Map.of(
            "name", "ORDER BY DESC(?version)",
            "-name", "ORDER BY DESC(?version)",
            "status", "ORDER BY ?status DESC(?version)",
            "-status", "ORDER BY DESC(?status) DESC(?version)",
            "creationDate", "ORDER BY ?creationDate DESC(?version)",
            "-creationDate", "ORDER BY DESC(?creationDate) DESC(?version)");

    private String vocabularyWhere(VocabularyFilter filter) {
        StringBuilder where = new StringBuilder();
        where.append("?v a vm:InternalVocabulary ; vm:name ?name ; vm:status ?status ;")
                .append(" vm:createdBy ?createdBy ; vm:creationDate ?creationDate ;")
                .append(" vm:lastUpdateDate ?lastUpdateDate ; vm:latestVersion ?latestVersion .");
        if (filter.nameContains() != null) {
            where.append(" FILTER(CONTAINS(LCASE(STR(?name)), LCASE(?p_nameFilter)))");
        }
        if (filter.status() != null) {
            where.append(" FILTER(?status = ?p_status)");
        }
        where.append(dateFilter("creationDate", filter.creationDate()));
        where.append(dateFilter("lastUpdateDate", filter.lastUpdated()));
        return where.toString();
    }

    private void setVocabularyFilterParams(ParameterizedSparqlString pss, VocabularyFilter filter) {
        if (filter.nameContains() != null) {
            Sparql.setString(pss, "p_nameFilter", filter.nameContains());
        }
        if (filter.status() != null) {
            Sparql.setString(pss, "p_status", filter.status());
        }
        setDateFilter(pss, "creationDate", filter.creationDate());
        setDateFilter(pss, "lastUpdateDate", filter.lastUpdated());
    }

    public Page<VocabularyRow> listVocabularies(VocabularyFilter filter, String sort, int page, int pageSize) {
        String order = sort == null
                ? VOCABULARY_SORTS.get("name")
                : VOCABULARY_SORTS.getOrDefault(sort, VOCABULARY_SORTS.get("name"));
        // The page of vocabulary rows without the join to the latest version row: that
        // join scans the versions of every vocabulary and does not scale to the design
        // load (Q1, D99). The descriptions of the page rows come from a second query
        // driven by VALUES over the page's (name, latestVersion) pairs.
        ParameterizedSparqlString pss =
                Sparql.pss("SELECT ?name ?status ?createdBy ?creationDate ?lastUpdateDate ?latestVersion"
                        + " WHERE { GRAPH "
                        + G
                        + " { "
                        + vocabularyWhere(filter)
                        + " } } "
                        + order);
        setVocabularyFilterParams(pss, filter);
        List<Map<String, String>> rows =
                Sparql.bindings(fuseki.query(Sparql.withLimit(pss, pageSize, (long) (page - 1) * pageSize)));
        Map<String, String> descriptions = latestDescriptions(rows);
        List<VocabularyRow> items = new ArrayList<>();
        for (Map<String, String> row : rows) {
            String description = descriptions.get(row.get("name"));
            if (description == null) {
                // No latest version row: the single joined query would have dropped the
                // row as well. Every stored vocabulary has its latest version row.
                continue;
            }
            items.add(new VocabularyRow(
                    row.get("name"),
                    row.get("status"),
                    row.get("createdBy"),
                    row.get("creationDate"),
                    row.get("lastUpdateDate"),
                    Integer.parseInt(row.get("latestVersion")),
                    description));
        }
        return new Page<>(countVocabularies(filter), items);
    }

    /**
     * The descriptions of the latest versions of the given page rows, from one query
     * driven by VALUES over the (name, latestVersion) pairs. Reading the version row of
     * the version number the page query returned keeps the pair consistent even when a
     * new version is stored between the two queries.
     */
    private Map<String, String> latestDescriptions(List<Map<String, String>> rows) {
        if (rows.isEmpty()) {
            return Map.of();
        }
        ParameterizedSparqlString pss = Sparql.pss("SELECT ?name ?description WHERE { GRAPH "
                + G
                + " { "
                + Sparql.valuesPairs("name", "lv", "p_dn", "p_dv", rows.size())
                + "?v a vm:InternalVocabulary ; vm:name ?name ."
                + " ?r vm:vocabulary ?v ; vm:version ?lv ; vm:description ?description . } }");
        for (int i = 0; i < rows.size(); i++) {
            Sparql.setString(pss, "p_dn" + i, rows.get(i).get("name"));
            Sparql.setInt(pss, "p_dv" + i, Integer.parseInt(rows.get(i).get("latestVersion")));
        }
        Map<String, String> descriptions = new LinkedHashMap<>();
        for (Map<String, String> row : Sparql.bindings(fuseki.query(Sparql.withLimit(pss, rows.size() + 1L, 0)))) {
            descriptions.putIfAbsent(row.get("name"), row.get("description"));
        }
        return descriptions;
    }

    private long countVocabularies(VocabularyFilter filter) {
        // Only the patterns the active filters constrain: the other properties of the
        // vocabulary node would only add join work (measured at the design load).
        ParameterizedSparqlString pss = Sparql.pss(
                "SELECT (COUNT(DISTINCT ?v) AS ?total) WHERE { GRAPH " + G + " { " + countWhere(filter) + " } }");
        setVocabularyFilterParams(pss, filter);
        JsonNode result = fuseki.query(Sparql.withLimit(pss, 1, 0));
        List<Map<String, String>> rows = Sparql.bindings(result);
        return rows.isEmpty() ? 0 : Long.parseLong(rows.get(0).get("total"));
    }

    /** The patterns of the count query: the type plus one pattern per active filter. */
    private String countWhere(VocabularyFilter filter) {
        StringBuilder where = new StringBuilder("?v a vm:InternalVocabulary .");
        if (filter.nameContains() != null) {
            where.append(" ?v vm:name ?name .").append(" FILTER(CONTAINS(LCASE(STR(?name)), LCASE(?p_nameFilter)))");
        }
        if (filter.status() != null) {
            where.append(" ?v vm:status ?status . FILTER(?status = ?p_status)");
        }
        if (filter.creationDate() != null) {
            where.append(" ?v vm:creationDate ?creationDate .")
                    .append(dateFilter("creationDate", filter.creationDate()));
        }
        if (filter.lastUpdated() != null) {
            where.append(" ?v vm:lastUpdateDate ?lastUpdateDate .")
                    .append(dateFilter("lastUpdateDate", filter.lastUpdated()));
        }
        return where.toString();
    }

    public Optional<VocabularyRow> getVocabulary(String name) {
        ParameterizedSparqlString pss =
                Sparql.pss("SELECT ?name ?status ?createdBy ?creationDate ?lastUpdateDate ?latestVersion ?description"
                        + " WHERE { GRAPH "
                        + G
                        + " { ?v a vm:InternalVocabulary ; vm:name ?name ; vm:status ?status ;"
                        + " vm:createdBy ?createdBy ; vm:creationDate ?creationDate ;"
                        + " vm:lastUpdateDate ?lastUpdateDate ; vm:latestVersion ?latestVersion ."
                        + " ?r vm:vocabulary ?v ; vm:version ?latestVersion ; vm:description ?description ."
                        + " FILTER(?name = ?p_name) } }");
        Sparql.setString(pss, "p_name", name);
        List<Map<String, String>> rows = Sparql.bindings(fuseki.query(Sparql.withLimit(pss, 2, 0)));
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        Map<String, String> row = rows.get(0);
        return Optional.of(new VocabularyRow(
                row.get("name"),
                row.get("status"),
                row.get("createdBy"),
                row.get("creationDate"),
                row.get("lastUpdateDate"),
                Integer.parseInt(row.get("latestVersion")),
                row.get("description")));
    }

    public Page<VersionRow> listVersions(String name, String sort, int page, int pageSize) {
        String order =
                sort == null ? VERSION_SORTS.get("name") : VERSION_SORTS.getOrDefault(sort, VERSION_SORTS.get("name"));
        ParameterizedSparqlString pss =
                Sparql.pss("SELECT ?version ?status ?description ?changelog ?createdBy ?creationDate ?lastUpdateDate"
                        + " ?contentHash WHERE { GRAPH "
                        + G
                        + " { ?v a vm:InternalVocabulary ; vm:name ?p_name ."
                        + " ?r vm:vocabulary ?v ; vm:version ?version ; vm:status ?status ;"
                        + " vm:description ?description ; vm:changelog ?changelog ; vm:createdBy ?createdBy ;"
                        + " vm:creationDate ?creationDate ; vm:lastUpdateDate ?lastUpdateDate ;"
                        + " vm:contentHash ?contentHash . } } "
                        + order);
        Sparql.setString(pss, "p_name", name);
        JsonNode result = fuseki.query(Sparql.withLimit(pss, pageSize, (long) (page - 1) * pageSize));
        List<VersionRow> items = new ArrayList<>();
        for (Map<String, String> row : Sparql.bindings(result)) {
            items.add(versionRow(name, row));
        }
        ParameterizedSparqlString count = Sparql.pss("SELECT (COUNT(?r) AS ?total) WHERE { GRAPH "
                + G
                + " { ?v a vm:InternalVocabulary ; vm:name ?p_name . ?r vm:vocabulary ?v } }");
        Sparql.setString(count, "p_name", name);
        List<Map<String, String>> countRows = Sparql.bindings(fuseki.query(Sparql.withLimit(count, 1, 0)));
        long total = countRows.isEmpty() ? 0 : Long.parseLong(countRows.get(0).get("total"));
        return new Page<>(total, items);
    }

    private static VersionRow versionRow(String name, Map<String, String> row) {
        return new VersionRow(
                name,
                Integer.parseInt(row.get("version")),
                row.get("status"),
                row.get("description"),
                row.get("changelog"),
                row.get("createdBy"),
                row.get("creationDate"),
                row.get("lastUpdateDate"),
                row.get("contentHash"));
    }

    public Optional<VersionRow> getVersion(String name, int version) {
        ParameterizedSparqlString pss =
                Sparql.pss("SELECT ?version ?status ?description ?changelog ?createdBy ?creationDate ?lastUpdateDate"
                        + " ?contentHash WHERE { GRAPH "
                        + G
                        + " { ?v a vm:InternalVocabulary ; vm:name ?p_name ."
                        + " ?r vm:vocabulary ?v ; vm:version ?version ; vm:status ?status ;"
                        + " vm:description ?description ; vm:changelog ?changelog ; vm:createdBy ?createdBy ;"
                        + " vm:creationDate ?creationDate ; vm:lastUpdateDate ?lastUpdateDate ;"
                        + " vm:contentHash ?contentHash . FILTER(?version = ?p_version) } }");
        Sparql.setString(pss, "p_name", name);
        Sparql.setInt(pss, "p_version", version);
        List<Map<String, String>> rows = Sparql.bindings(fuseki.query(Sparql.withLimit(pss, 2, 0)));
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(versionRow(name, rows.get(0)));
    }

    /** The stored content bytes of a version, or of the latest version when version is null. */
    public Optional<byte[]> getContent(String name, Integer version) {
        ParameterizedSparqlString pss;
        if (version == null) {
            pss = Sparql.pss("SELECT ?chunk WHERE { GRAPH "
                    + G
                    + " { ?v a vm:InternalVocabulary ; vm:name ?p_name ; vm:latestVersion ?lv ."
                    + " ?r vm:vocabulary ?v ; vm:version ?lv ; vm:contentChunk ?chunk } }"
                    + " ORDER BY ?chunk");
            Sparql.setString(pss, "p_name", name);
        } else {
            pss = Sparql.pss("SELECT ?chunk WHERE { GRAPH "
                    + G
                    + " { ?v a vm:InternalVocabulary ; vm:name ?p_name ."
                    + " ?r vm:vocabulary ?v ; vm:version ?p_version ; vm:contentChunk ?chunk } }"
                    + " ORDER BY ?chunk");
            Sparql.setString(pss, "p_name", name);
            Sparql.setInt(pss, "p_version", version);
        }
        List<Map<String, String>> rows = Sparql.bindings(fuseki.query(Sparql.withLimit(pss, MAX_CHUNKS, 0)));
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(decodeChunks(rows));
    }

    public Optional<String> findVocabularyNameCaseInsensitive(String name) {
        ParameterizedSparqlString pss = Sparql.pss("SELECT ?name WHERE { GRAPH "
                + G
                + " { ?v a vm:InternalVocabulary ; vm:name ?name ."
                + " FILTER(LCASE(STR(?name)) = LCASE(?p_name)) } }");
        Sparql.setString(pss, "p_name", name);
        List<Map<String, String>> rows = Sparql.bindings(fuseki.query(Sparql.withLimit(pss, 2, 0)));
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0).get("name"));
    }

    public Optional<LatestInfo> latestVersionInfo(String name) {
        ParameterizedSparqlString pss = Sparql.pss("SELECT ?ver ?hash ?desc WHERE { GRAPH "
                + G
                + " { ?v a vm:InternalVocabulary ; vm:name ?p_name ; vm:latestVersion ?ver ."
                + " ?r vm:vocabulary ?v ; vm:version ?ver ; vm:contentHash ?hash ;"
                + " vm:description ?desc } }");
        Sparql.setString(pss, "p_name", name);
        List<Map<String, String>> rows = Sparql.bindings(fuseki.query(Sparql.withLimit(pss, 2, 0)));
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        Map<String, String> row = rows.get(0);
        return Optional.of(new LatestInfo(Integer.parseInt(row.get("ver")), row.get("hash"), row.get("desc")));
    }

    public Optional<String> vocabularyStatus(String name) {
        ParameterizedSparqlString pss = Sparql.pss("SELECT ?status WHERE { GRAPH "
                + G
                + " { ?v a vm:InternalVocabulary ; vm:name ?p_name ; vm:status ?status } }");
        Sparql.setString(pss, "p_name", name);
        List<Map<String, String>> rows = Sparql.bindings(fuseki.query(Sparql.withLimit(pss, 2, 0)));
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0).get("status"));
    }

    public Optional<String> versionStatus(String name, int version) {
        ParameterizedSparqlString pss = Sparql.pss("SELECT ?status WHERE { GRAPH "
                + G
                + " { ?v a vm:InternalVocabulary ; vm:name ?p_name ."
                + " ?r vm:vocabulary ?v ; vm:version ?p_version ; vm:status ?status } }");
        Sparql.setString(pss, "p_name", name);
        Sparql.setInt(pss, "p_version", version);
        List<Map<String, String>> rows = Sparql.bindings(fuseki.query(Sparql.withLimit(pss, 2, 0)));
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0).get("status"));
    }

    /** Latest-version data for the internal search. */
    public record LatestStatus(int latestVersion, String vocabularyStatus) {}

    public Map<String, LatestStatus> searchLatestStatuses(List<String> names) {
        Map<String, LatestStatus> result = new LinkedHashMap<>();
        if (names.isEmpty()) {
            return result;
        }
        // VALUES drives the lookup per name; an IN filter scans every vocabulary row.
        ParameterizedSparqlString pss = Sparql.pss("SELECT ?name ?vocStatus ?latestVersion WHERE { GRAPH "
                + G
                + " { "
                + Sparql.values("name", "p_n", names.size())
                + "?v a vm:InternalVocabulary ; vm:name ?name ; vm:status ?vocStatus ;"
                + " vm:latestVersion ?latestVersion . } }");
        Sparql.setStrings(pss, "p_n", names);
        for (Map<String, String> row : Sparql.bindings(fuseki.query(Sparql.withLimit(pss, names.size() + 1L, 0)))) {
            result.put(
                    row.get("name"),
                    new LatestStatus(Integer.parseInt(row.get("latestVersion")), row.get("vocStatus")));
        }
        return result;
    }

    /** Versioned data for the internal search: (name, version) to version status, plus voc status. */
    public List<Map<String, String>> searchVersionRows(List<String> names, List<Integer> versions) {
        if (names.isEmpty()) {
            return List.of();
        }
        // VALUES drives one indexed lookup per requested pair; the previous OR filter
        // scanned every version row of the store and evaluated the whole filter on each.
        ParameterizedSparqlString pss = Sparql.pss("SELECT ?name ?version ?verStatus ?vocStatus WHERE { GRAPH "
                + G
                + " { "
                + Sparql.valuesPairs("name", "version", "p_n", "p_v", names.size())
                + "?v a vm:InternalVocabulary ; vm:name ?name ; vm:status ?vocStatus ."
                + " ?r vm:vocabulary ?v ; vm:version ?version ; vm:status ?verStatus . } }");
        for (int i = 0; i < names.size(); i++) {
            Sparql.setString(pss, "p_n" + i, names.get(i));
            Sparql.setInt(pss, "p_v" + i, versions.get(i));
        }
        return Sparql.bindings(fuseki.query(Sparql.withLimit(pss, names.size() + 1L, 0)));
    }

    /**
     * The one store query of the reference check (Q5): every referenced internal vocabulary with all
     * its versions, and the registered external keys that match.
     */
    public List<ReferenceRow> referenceCheck(List<String> names, List<String> externalKeys) {
        List<ReferenceRow> rows = new ArrayList<>();
        if (!names.isEmpty()) {
            ParameterizedSparqlString pss =
                    Sparql.pss("SELECT ?name ?vocStatus ?latestVersion ?ver ?verStatus WHERE { GRAPH "
                            + G
                            + " { "
                            + Sparql.values("name", "p_n", names.size())
                            + "?v a vm:InternalVocabulary ; vm:name ?name ; vm:status ?vocStatus ;"
                            + " vm:latestVersion ?latestVersion . "
                            + " OPTIONAL { ?r vm:vocabulary ?v ; vm:version ?ver ; vm:status ?verStatus } } }");
            Sparql.setStrings(pss, "p_n", names);
            for (Map<String, String> row : Sparql.bindings(fuseki.query(Sparql.withLimit(pss, 10000, 0)))) {
                rows.add(new ReferenceRow(
                        row.get("name"),
                        row.get("vocStatus"),
                        row.get("latestVersion") == null ? null : Integer.valueOf(row.get("latestVersion")),
                        row.get("ver") == null ? null : Integer.valueOf(row.get("ver")),
                        row.get("verStatus"),
                        null));
            }
        }
        if (!externalKeys.isEmpty()) {
            ParameterizedSparqlString pss = Sparql.pss("SELECT DISTINCT ?extKey WHERE { GRAPH "
                    + G
                    + " { ?e a vm:ExternalVocabulary . { ?e vm:namespaceUriKey ?extKey } UNION { ?e vm:alias ?a . ?a vm:uriKey ?extKey } "
                    + Sparql.inFilter("extKey", "p_k", externalKeys.size())
                    + " } }");
            Sparql.setStrings(pss, "p_k", externalKeys);
            for (Map<String, String> row :
                    Sparql.bindings(fuseki.query(Sparql.withLimit(pss, externalKeys.size() + 1L, 0)))) {
                rows.add(new ReferenceRow(null, null, null, null, null, row.get("extKey")));
            }
        }
        return rows;
    }

    // ---------------------------------------------------------------- external reads

    public Page<ExternalRow> listExternal(int page, int pageSize) {
        ParameterizedSparqlString pss =
                Sparql.pss("SELECT ?e ?name ?namespaceUri ?sourceUri ?description ?createdBy ?creationDate"
                        + " WHERE { GRAPH "
                        + G
                        + " { ?e a vm:ExternalVocabulary ; vm:name ?name ; vm:namespaceUri ?namespaceUri ;"
                        + " vm:createdBy ?createdBy ; vm:creationDate ?creationDate ."
                        + " OPTIONAL { ?e vm:sourceUri ?sourceUri }"
                        + " OPTIONAL { ?e vm:description ?description } } } ORDER BY ?name");
        JsonNode result = fuseki.query(Sparql.withLimit(pss, pageSize, (long) (page - 1) * pageSize));
        List<Map<String, String>> rows = Sparql.bindings(result);
        List<ExternalRow> items = new ArrayList<>();
        List<String> iris = new ArrayList<>();
        for (Map<String, String> row : rows) {
            iris.add(row.get("e"));
            items.add(externalRow(row, List.of()));
        }
        Map<String, List<String>> aliases = aliasesOf(iris);
        List<ExternalRow> withAliases = new ArrayList<>();
        for (ExternalRow item : items) {
            withAliases.add(new ExternalRow(
                    item.iri(),
                    item.name(),
                    item.namespaceUri(),
                    aliases.getOrDefault(item.iri(), List.of()),
                    item.sourceUri(),
                    item.description(),
                    item.createdBy(),
                    item.creationDate()));
        }
        ParameterizedSparqlString count =
                Sparql.pss("SELECT (COUNT(?e) AS ?total) WHERE { GRAPH " + G + " { ?e a vm:ExternalVocabulary } }");
        List<Map<String, String>> countRows = Sparql.bindings(fuseki.query(Sparql.withLimit(count, 1, 0)));
        long total = countRows.isEmpty() ? 0 : Long.parseLong(countRows.get(0).get("total"));
        return new Page<>(total, withAliases);
    }

    private Map<String, List<String>> aliasesOf(List<String> iris) {
        Map<String, List<String>> result = new LinkedHashMap<>();
        if (iris.isEmpty()) {
            return result;
        }
        ParameterizedSparqlString pss = Sparql.pss("SELECT ?e ?uri ?idx WHERE { GRAPH "
                + G
                + " { ?e vm:alias ?a . ?a vm:uri ?uri ; vm:idx ?idx . "
                + Sparql.inFilter("e", "p_e", iris.size())
                + " } } ORDER BY ?idx");
        for (int i = 0; i < iris.size(); i++) {
            Sparql.setIri(pss, "p_e" + i, iris.get(i));
        }
        for (Map<String, String> row : Sparql.bindings(fuseki.query(Sparql.withLimit(pss, iris.size() * 21L + 1, 0)))) {
            result.computeIfAbsent(row.get("e"), k -> new ArrayList<>()).add(row.get("uri"));
        }
        return result;
    }

    private static ExternalRow externalRow(Map<String, String> row, List<String> aliases) {
        return new ExternalRow(
                row.get("e"),
                row.get("name"),
                row.get("namespaceUri"),
                aliases,
                row.get("sourceUri"),
                row.get("description"),
                row.get("createdBy"),
                row.get("creationDate"));
    }

    private static final String EXTERNAL_SELECT =
            "SELECT ?e ?name ?namespaceUri ?sourceUri ?description ?createdBy ?creationDate"
                    + " WHERE { GRAPH "
                    + G
                    + " { ?e a vm:ExternalVocabulary ; vm:name ?name ; vm:namespaceUri ?namespaceUri ;"
                    + " vm:createdBy ?createdBy ; vm:creationDate ?creationDate ."
                    + " OPTIONAL { ?e vm:sourceUri ?sourceUri }"
                    + " OPTIONAL { ?e vm:description ?description } ";

    public Optional<ExternalRow> getExternal(String name) {
        ParameterizedSparqlString pss = Sparql.pss(EXTERNAL_SELECT + "FILTER(?name = ?p_name) } }");
        Sparql.setString(pss, "p_name", name);
        List<Map<String, String>> rows = Sparql.bindings(fuseki.query(Sparql.withLimit(pss, 2, 0)));
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        Map<String, String> row = rows.get(0);
        Map<String, List<String>> aliases = aliasesOf(List.of(row.get("e")));
        return Optional.of(externalRow(row, aliases.getOrDefault(row.get("e"), List.of())));
    }

    /** External vocabularies matched by normalized namespace or alias keys: key to row. */
    public Map<String, ExternalRow> findExternalByKeys(List<String> keys) {
        Map<String, ExternalRow> result = new LinkedHashMap<>();
        if (keys.isEmpty()) {
            return result;
        }
        String select = "SELECT ?e ?key ?name ?namespaceUri ?sourceUri ?description ?createdBy ?creationDate"
                + " WHERE { GRAPH "
                + G
                + " { ?e a vm:ExternalVocabulary ; vm:name ?name ; vm:namespaceUri ?namespaceUri ;"
                + " vm:createdBy ?createdBy ; vm:creationDate ?creationDate ."
                + " OPTIONAL { ?e vm:sourceUri ?sourceUri }"
                + " OPTIONAL { ?e vm:description ?description } ";
        ParameterizedSparqlString pss = Sparql.pss(select
                + " { ?e vm:namespaceUriKey ?key } UNION { ?e vm:alias ?a . ?a vm:uriKey ?key } "
                + Sparql.inFilter("key", "p_k", keys.size())
                + " } }");
        Sparql.setStrings(pss, "p_k", keys);
        List<Map<String, String>> rows = Sparql.bindings(fuseki.query(Sparql.withLimit(pss, keys.size() + 1L, 0)));
        // A vocabulary can match several of the requested keys (its namespace and its aliases).
        // Keep every matched key so the service can order results by first matching URI (D38).
        Map<String, List<String>> keysByIri = new LinkedHashMap<>();
        List<String> iris = new ArrayList<>();
        for (Map<String, String> row : rows) {
            String iri = row.get("e");
            if (!keysByIri.containsKey(iri)) {
                iris.add(iri);
            }
            keysByIri.computeIfAbsent(iri, k -> new ArrayList<>()).add(row.get("key"));
        }
        Map<String, List<String>> aliases = aliasesOf(iris);
        Map<String, ExternalRow> rowByIri = new LinkedHashMap<>();
        for (Map<String, String> row : rows) {
            rowByIri.putIfAbsent(row.get("e"), externalRow(row, aliases.getOrDefault(row.get("e"), List.of())));
        }
        for (Map.Entry<String, List<String>> entry : keysByIri.entrySet()) {
            ExternalRow row = rowByIri.get(entry.getKey());
            for (String key : entry.getValue()) {
                result.putIfAbsent(key, row);
            }
        }
        return result;
    }

    /** Conflicts for external registration, as (kind, value) rows: name, namespace, alias. */
    public List<ExternalConflict> externalConflicts(String name, String namespaceKey, List<String> aliasKeys) {
        List<ExternalConflict> conflicts = new ArrayList<>();
        StringBuilder where = new StringBuilder();
        where.append("{ ?e a vm:ExternalVocabulary ; vm:name ?name .")
                .append(" FILTER(LCASE(STR(?name)) = LCASE(?p_name)) BIND(\"name\" AS ?kind) BIND(?name AS ?value) }")
                .append(" UNION { ?e a vm:ExternalVocabulary ; vm:name ?name ; vm:namespaceUriKey ?value .")
                .append(" FILTER(?value = ?p_nsKey) BIND(\"namespace\" AS ?kind) }");
        if (!aliasKeys.isEmpty()) {
            where.append(" UNION { ?e a vm:ExternalVocabulary ; vm:name ?name ; vm:alias ?a . ?a vm:uriKey ?value . ")
                    .append(Sparql.inFilter("value", "p_k", aliasKeys.size()))
                    .append(" BIND(\"alias\" AS ?kind) }");
        }
        ParameterizedSparqlString pss =
                Sparql.pss("SELECT DISTINCT ?kind ?value WHERE { GRAPH " + G + " { " + where + " } }");
        Sparql.setString(pss, "p_name", name);
        Sparql.setString(pss, "p_nsKey", namespaceKey);
        Sparql.setStrings(pss, "p_k", aliasKeys);
        for (Map<String, String> row : Sparql.bindings(fuseki.query(Sparql.withLimit(pss, 101, 0)))) {
            conflicts.add(new ExternalConflict(row.get("kind"), row.get("value")));
        }
        return conflicts;
    }

    public Optional<byte[]> getExternalContent(String name) {
        ParameterizedSparqlString pss = Sparql.pss("SELECT ?chunk WHERE { GRAPH "
                + G
                + " { ?e a vm:ExternalVocabulary ; vm:name ?p_name ; vm:contentChunk ?chunk } }"
                + " ORDER BY ?chunk");
        Sparql.setString(pss, "p_name", name);
        List<Map<String, String>> rows = Sparql.bindings(fuseki.query(Sparql.withLimit(pss, MAX_CHUNKS, 0)));
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(decodeChunks(rows));
    }

    // ---------------------------------------------------------------- writes

    /**
     * Conditional create of a vocabulary with version 1 (D82): the insert only happens when no
     * vocabulary with that name (case-insensitive) exists. Returns the receipt target when the write
     * happened, empty when the guard failed.
     */
    public Optional<ReceiptTarget> createVocabulary(
            String name,
            String description,
            String changelog,
            String createdBy,
            String now,
            String contentHash,
            String contentBase64,
            String receiptId) {
        List<String> chunks = contentChunks(contentBase64);
        StringBuilder insert = new StringBuilder();
        insert.append("?v a vm:InternalVocabulary ; vm:name ?p_name ; vm:status \"ACTIVE\" ;")
                .append(" vm:createdBy ?p_cb ; vm:creationDate ?p_now ; vm:lastUpdateDate ?p_now ;")
                .append(" vm:latestVersion 1 .")
                .append(" ?r a vm:InternalVocabularyVersion ; vm:vocabulary ?v ; vm:version 1 ;")
                .append(" vm:status \"ACTIVE\" ; vm:description ?p_desc ; vm:changelog ?p_chlog ;")
                .append(" vm:createdBy ?p_cb ; vm:creationDate ?p_now ; vm:lastUpdateDate ?p_now ;")
                .append(" vm:contentHash ?p_hash ; vm:statusReceipt ?rcNew .");
        appendChunkPlaceholders(insert, "?r", "p_c", chunks.size());
        insert.append(" ?rcNew vm:receiptId ?p_rid ; vm:receiptTime ?p_now .");
        ParameterizedSparqlString pss = Sparql.pss("INSERT { GRAPH "
                + G
                + " { "
                + insert
                + " } }"
                + " WHERE { GRAPH "
                + G
                + " { FILTER NOT EXISTS { GRAPH "
                + G
                + " { ?x a vm:InternalVocabulary ; vm:name ?existing ."
                + " FILTER(LCASE(STR(?existing)) = LCASE(?p_name)) } }"
                + " BIND(IRI(CONCAT(\"urn:vm:vocabulary:\", STR(?p_name))) AS ?v)"
                + " BIND(IRI(CONCAT(\"urn:vm:vocabulary:\", STR(?p_name), \":version:1\")) AS ?r)"
                + " BIND(IRI(CONCAT(\"urn:vm:receipt:\", STR(?p_rid))) AS ?rcNew) } }");
        Sparql.setString(pss, "p_name", name);
        Sparql.setString(pss, "p_desc", description);
        Sparql.setString(pss, "p_chlog", changelog);
        Sparql.setString(pss, "p_cb", createdBy);
        Sparql.setDateTime(pss, "p_now", now);
        Sparql.setString(pss, "p_hash", contentHash);
        setChunkParams(pss, "p_c", chunks);
        Sparql.setString(pss, "p_rid", receiptId);
        fuseki.update(Sparql.render(pss));
        return readReceipt(receiptId);
    }

    /**
     * Conditional create of the next version (D82, D4): guarded on the latest version number being
     * the one read; deprecates every older ACTIVE version in the same transaction; sets the
     * vocabulary status to ACTIVE (D213: a new version makes a DEPRECATED vocabulary ACTIVE
     * again); cleans status receipts older than one hour (D176).
     */
    public Optional<ReceiptTarget> createVersion(
            String name,
            int expectedLatest,
            String description,
            String changelog,
            String createdBy,
            String now,
            String cutoff,
            String contentHash,
            String contentBase64,
            String receiptId) {
        List<String> chunks = contentChunks(contentBase64);
        StringBuilder insert = new StringBuilder();
        insert.append("?v vm:latestVersion ?newVer ; vm:lastUpdateDate ?p_now ; vm:status \"ACTIVE\" .")
                .append(" ?r a vm:InternalVocabularyVersion ; vm:vocabulary ?v ; vm:version ?newVer ;")
                .append(" vm:status \"ACTIVE\" ; vm:description ?p_desc ; vm:changelog ?p_chlog ;")
                .append(" vm:createdBy ?p_cb ; vm:creationDate ?p_now ; vm:lastUpdateDate ?p_now ;")
                .append(" vm:contentHash ?p_hash ; vm:statusReceipt ?rcNew .");
        appendChunkPlaceholders(insert, "?r", "p_c", chunks.size());
        insert.append(" ?rcNew vm:receiptId ?p_rid ; vm:receiptTime ?p_now .")
                .append(" ?older vm:status \"DEPRECATED\" ; vm:lastUpdateDate ?p_now .");
        ParameterizedSparqlString pss = Sparql.pss("DELETE { GRAPH "
                + G
                + " { ?v vm:latestVersion ?oldVer ; vm:lastUpdateDate ?oldDate ; vm:status ?oldVocStatus ."
                + " ?older vm:status ?olderStatus ; vm:lastUpdateDate ?olderDate ."
                + " ?rc ?p ?o . ?rc2 ?p2 ?o2 . } }"
                + " INSERT { GRAPH "
                + G
                + " { "
                + insert
                + " } }"
                + " WHERE { GRAPH "
                + G
                + " { ?v a vm:InternalVocabulary ; vm:name ?p_name ; vm:latestVersion ?oldVer ;"
                + " vm:lastUpdateDate ?oldDate ; vm:status ?oldVocStatus . FILTER(?oldVer = ?p_expected)"
                + " OPTIONAL { ?older vm:vocabulary ?v ; vm:status ?olderStatus ;"
                + " vm:lastUpdateDate ?olderDate . FILTER(?olderStatus = \"ACTIVE\") }"
                + " OPTIONAL { ?v vm:statusReceipt ?rc . ?rc vm:receiptTime ?t ; ?p ?o ."
                + " FILTER(?t < ?p_cutoff) }"
                + " OPTIONAL { ?vh vm:vocabulary ?v ; vm:statusReceipt ?rc2 ."
                + " ?rc2 vm:receiptTime ?t2 ; ?p2 ?o2 . FILTER(?t2 < ?p_cutoff) }"
                + " BIND(?p_expected + 1 AS ?newVer)"
                + " BIND(IRI(CONCAT(\"urn:vm:vocabulary:\", STR(?p_name), \":version:\","
                + " STR(?newVer))) AS ?r)"
                + " BIND(IRI(CONCAT(\"urn:vm:receipt:\", STR(?p_rid))) AS ?rcNew) } }");
        Sparql.setString(pss, "p_name", name);
        Sparql.setInt(pss, "p_expected", expectedLatest);
        Sparql.setString(pss, "p_desc", description);
        Sparql.setString(pss, "p_chlog", changelog);
        Sparql.setString(pss, "p_cb", createdBy);
        Sparql.setDateTime(pss, "p_now", now);
        Sparql.setDateTime(pss, "p_cutoff", cutoff);
        Sparql.setString(pss, "p_hash", contentHash);
        setChunkParams(pss, "p_c", chunks);
        Sparql.setString(pss, "p_rid", receiptId);
        fuseki.update(Sparql.render(pss));
        return readReceipt(receiptId);
    }

    /**
     * Conditional vocabulary status change (D82, D214), guarded on the status read. The change
     * cascades to the versions in the same store transaction: to DEPRECATED every ACTIVE version
     * becomes DEPRECATED; to ACTIVE the latest version becomes ACTIVE and every other version
     * becomes DEPRECATED. A version whose status changes gets the vocabulary's new lastUpdateDate;
     * a version whose status does not change keeps everything as it was.
     */
    public Optional<ReceiptTarget> patchVocabularyStatus(
            String name, String expectedStatus, String newStatus, String now, String cutoff, String receiptId) {
        ParameterizedSparqlString pss = Sparql.pss("DELETE { GRAPH "
                + G
                + " { ?v vm:status ?oldStatus ; vm:lastUpdateDate ?oldDate ."
                + " ?depVer vm:status ?depStatus ; vm:lastUpdateDate ?depDate ."
                + " ?actVer vm:status ?actStatus ; vm:lastUpdateDate ?actDate ."
                + " ?rc ?p ?o . ?rc2 ?p2 ?o2 . } }"
                + " INSERT { GRAPH "
                + G
                + " { ?v vm:status ?p_newStatus ; vm:lastUpdateDate ?p_now ;"
                + " vm:statusReceipt ?rcNew ."
                + " ?rcNew vm:receiptId ?p_rid ; vm:receiptTime ?p_now ."
                + " ?depVer vm:status \"DEPRECATED\" ; vm:lastUpdateDate ?p_now ."
                + " ?actVer vm:status \"ACTIVE\" ; vm:lastUpdateDate ?p_now . } }"
                + " WHERE { GRAPH "
                + G
                + " { ?v a vm:InternalVocabulary ; vm:name ?p_name ; vm:status ?oldStatus ;"
                + " vm:lastUpdateDate ?oldDate ; vm:latestVersion ?lv . FILTER(?oldStatus = ?p_expectedStatus)"
                // Versions that become DEPRECATED: every ACTIVE version when the target is
                // DEPRECATED, every ACTIVE version but the latest when the target is ACTIVE.
                + " OPTIONAL { ?depVer vm:vocabulary ?v ; vm:version ?depNum ; vm:status ?depStatus ;"
                + " vm:lastUpdateDate ?depDate ."
                + " FILTER(?depStatus = \"ACTIVE\" && (?p_newStatus = \"DEPRECATED\" || ?depNum != ?lv)) }"
                // The latest version becomes ACTIVE when the target is ACTIVE and it is not already.
                + " OPTIONAL { ?actVer vm:vocabulary ?v ; vm:version ?actNum ; vm:status ?actStatus ;"
                + " vm:lastUpdateDate ?actDate ."
                + " FILTER(?p_newStatus = \"ACTIVE\" && ?actNum = ?lv && ?actStatus = \"DEPRECATED\") }"
                + " OPTIONAL { ?v vm:statusReceipt ?rc . ?rc vm:receiptTime ?t ; ?p ?o ."
                + " FILTER(?t < ?p_cutoff) }"
                + " OPTIONAL { ?vh vm:vocabulary ?v ; vm:statusReceipt ?rc2 ."
                + " ?rc2 vm:receiptTime ?t2 ; ?p2 ?o2 . FILTER(?t2 < ?p_cutoff) }"
                + " BIND(IRI(CONCAT(\"urn:vm:receipt:\", STR(?p_rid))) AS ?rcNew) } }");
        Sparql.setString(pss, "p_name", name);
        Sparql.setString(pss, "p_expectedStatus", expectedStatus);
        Sparql.setString(pss, "p_newStatus", newStatus);
        Sparql.setDateTime(pss, "p_now", now);
        Sparql.setDateTime(pss, "p_cutoff", cutoff);
        Sparql.setString(pss, "p_rid", receiptId);
        fuseki.update(Sparql.render(pss));
        return readReceipt(receiptId);
    }

    /**
     * Conditional version status change (D82, D160): also updates the vocabulary lastUpdateDate.
     * D216: a change to ACTIVE is guarded on the vocabulary status too, so a version is never
     * made ACTIVE in a vocabulary that is DEPRECATED, also when both requests arrive at the
     * same time; the service answers the refused guard with the D216 conflict.
     */
    public Optional<ReceiptTarget> patchVersionStatus(
            String name,
            int version,
            String expectedStatus,
            String newStatus,
            String now,
            String cutoff,
            String receiptId) {
        ParameterizedSparqlString pss = Sparql.pss("DELETE { GRAPH "
                + G
                + " { ?r vm:status ?oldStatus ; vm:lastUpdateDate ?oldDate ."
                + " ?v vm:lastUpdateDate ?vOldDate ."
                + " ?rc ?p ?o . ?rc2 ?p2 ?o2 . } }"
                + " INSERT { GRAPH "
                + G
                + " { ?r vm:status ?p_newStatus ; vm:lastUpdateDate ?p_now ;"
                + " vm:statusReceipt ?rcNew ."
                + " ?rcNew vm:receiptId ?p_rid ; vm:receiptTime ?p_now ."
                + " ?v vm:lastUpdateDate ?p_now . } }"
                + " WHERE { GRAPH "
                + G
                + " { ?v a vm:InternalVocabulary ; vm:name ?p_name ; vm:lastUpdateDate ?vOldDate ;"
                + " vm:status ?vocStatus ."
                + " ?r vm:vocabulary ?v ; vm:version ?p_version ; vm:status ?oldStatus ;"
                + " vm:lastUpdateDate ?oldDate . FILTER(?oldStatus = ?p_expectedStatus)"
                + " FILTER(?p_newStatus != \"ACTIVE\" || ?vocStatus = \"ACTIVE\")"
                + " OPTIONAL { ?v vm:statusReceipt ?rc . ?rc vm:receiptTime ?t ; ?p ?o ."
                + " FILTER(?t < ?p_cutoff) }"
                + " OPTIONAL { ?vh vm:vocabulary ?v ; vm:statusReceipt ?rc2 ."
                + " ?rc2 vm:receiptTime ?t2 ; ?p2 ?o2 . FILTER(?t2 < ?p_cutoff) }"
                + " BIND(IRI(CONCAT(\"urn:vm:receipt:\", STR(?p_rid))) AS ?rcNew) } }");
        Sparql.setString(pss, "p_name", name);
        Sparql.setInt(pss, "p_version", version);
        Sparql.setString(pss, "p_expectedStatus", expectedStatus);
        Sparql.setString(pss, "p_newStatus", newStatus);
        Sparql.setDateTime(pss, "p_now", now);
        Sparql.setDateTime(pss, "p_cutoff", cutoff);
        Sparql.setString(pss, "p_rid", receiptId);
        fuseki.update(Sparql.render(pss));
        return readReceipt(receiptId);
    }

    /** What a receipt proves: the vocabulary name and, for a version, the version number. */
    public Optional<ReceiptTarget> readReceipt(String receiptId) {
        ParameterizedSparqlString pss = Sparql.pss("SELECT ?name ?ver ?vname WHERE { GRAPH "
                + G
                + " { ?r vm:statusReceipt ?rc . ?rc vm:receiptId ?p_rid ."
                + " OPTIONAL { ?r vm:version ?ver }"
                + " OPTIONAL { ?r vm:name ?name }"
                + " OPTIONAL { ?r vm:vocabulary ?vv . ?vv vm:name ?vname } } }");
        Sparql.setString(pss, "p_rid", receiptId);
        List<Map<String, String>> rows = Sparql.bindings(fuseki.query(Sparql.withLimit(pss, 2, 0)));
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        Map<String, String> row = rows.get(0);
        String name = row.get("name") != null ? row.get("name") : row.get("vname");
        Integer version = row.get("ver") == null ? null : Integer.valueOf(row.get("ver"));
        return Optional.of(new ReceiptTarget(name, version));
    }

    /** Conditional registration of an external vocabulary (D30, D82). */
    public Optional<ReceiptTarget> registerExternal(
            String name,
            String namespaceUri,
            String namespaceKey,
            List<String> aliasUris,
            List<String> aliasKeys,
            String sourceUri,
            String description,
            String createdBy,
            String now,
            String cutoff,
            String contentHash,
            String contentBase64,
            String receiptId) {
        List<String> chunks = contentChunks(contentBase64);
        StringBuilder insert = new StringBuilder();
        insert.append("?e a vm:ExternalVocabulary ; vm:name ?p_name ; vm:namespaceUri ?p_ns ;")
                .append(" vm:namespaceUriKey ?p_nsKey ; vm:createdBy ?p_cb ; vm:creationDate ?p_now ;")
                .append(" vm:contentHash ?p_hash ; vm:statusReceipt ?rcNew .");
        appendChunkPlaceholders(insert, "?e", "p_c", chunks.size());
        if (sourceUri != null) {
            insert.append(" ?e vm:sourceUri ?p_source .");
        }
        if (description != null) {
            insert.append(" ?e vm:description ?p_desc .");
        }
        insert.append(" ?rcNew vm:receiptId ?p_rid ; vm:receiptTime ?p_now .");
        StringBuilder where = new StringBuilder();
        // BINDs first: SPARQL evaluates them sequentially, and the cleanup OPTIONAL needs ?e bound.
        where.append(" BIND(IRI(CONCAT(\"urn:vm:external:\", STR(?p_name))) AS ?e)");
        where.append(" BIND(IRI(CONCAT(\"urn:vm:receipt:\", STR(?p_rid))) AS ?rcNew)");
        for (int i = 0; i < aliasUris.size(); i++) {
            where.append(" BIND(IRI(CONCAT(\"urn:vm:external:\", STR(?p_name), \":alias:\", STR(")
                    .append(i)
                    .append("))) AS ?a")
                    .append(i)
                    .append(")");
        }
        where.append(" FILTER NOT EXISTS { GRAPH ")
                .append(G)
                .append(" { ?x a vm:ExternalVocabulary ; vm:name ?en .")
                .append(" FILTER(LCASE(STR(?en)) = LCASE(?p_name)) } }")
                .append(" FILTER NOT EXISTS { GRAPH ")
                .append(G)
                .append(" { ?x a vm:ExternalVocabulary ; vm:namespaceUriKey ?k .")
                .append(" FILTER(?k = ?p_nsKey) } }");
        for (int i = 0; i < aliasKeys.size(); i++) {
            where.append(" FILTER NOT EXISTS { GRAPH ")
                    .append(G)
                    .append(" { ?x a vm:ExternalVocabulary ; vm:alias ?ax . ?ax vm:uriKey ?ak .")
                    .append(" FILTER(?ak = ?p_ak")
                    .append(i)
                    .append(") } }");
        }
        where.append(" OPTIONAL { ?e vm:statusReceipt ?rc . ?rc vm:receiptTime ?t ; ?p ?o .")
                .append(" FILTER(?t < ?p_cutoff) }");
        StringBuilder delete = new StringBuilder();
        StringBuilder aliasInsert = new StringBuilder();
        for (int i = 0; i < aliasUris.size(); i++) {
            String aVar = "?a" + i;
            aliasInsert
                    .append(" ?e vm:alias ")
                    .append(aVar)
                    .append(" . ")
                    .append(aVar)
                    .append(" vm:uri ?p_a")
                    .append(i)
                    .append(" ; vm:uriKey ?p_ak")
                    .append(i)
                    .append(" ; vm:idx ")
                    .append(i)
                    .append(" .");
        }
        delete.append("DELETE { GRAPH ").append(G).append(" { ?rc ?p ?o . } } ");
        ParameterizedSparqlString pss = Sparql.pss(delete
                + "INSERT { GRAPH "
                + G
                + " { "
                + insert
                + aliasInsert
                + " } } WHERE { GRAPH "
                + G
                + " { "
                + where
                + " } }");
        Sparql.setString(pss, "p_name", name);
        Sparql.setString(pss, "p_ns", namespaceUri);
        Sparql.setString(pss, "p_nsKey", namespaceKey);
        Sparql.setString(pss, "p_cb", createdBy);
        Sparql.setDateTime(pss, "p_now", now);
        Sparql.setDateTime(pss, "p_cutoff", cutoff);
        Sparql.setString(pss, "p_hash", contentHash);
        setChunkParams(pss, "p_c", chunks);
        Sparql.setString(pss, "p_rid", receiptId);
        if (sourceUri != null) {
            Sparql.setString(pss, "p_source", sourceUri);
        }
        if (description != null) {
            Sparql.setString(pss, "p_desc", description);
        }
        for (int i = 0; i < aliasUris.size(); i++) {
            Sparql.setString(pss, "p_a" + i, aliasUris.get(i));
            Sparql.setString(pss, "p_ak" + i, aliasKeys.get(i));
        }
        fuseki.update(Sparql.render(pss));
        return readReceipt(receiptId);
    }

    /** Hard delete of an external vocabulary with its content and aliases (D41). */
    public void deleteExternal(String name) {
        ParameterizedSparqlString pss = Sparql.pss("DELETE { GRAPH "
                + G
                + " { ?a ?ap ?ao } } WHERE { GRAPH "
                + G
                + " { ?e a vm:ExternalVocabulary ; vm:name ?p_name ; vm:alias ?a . ?a ?ap ?ao } } ;"
                + " DELETE { GRAPH "
                + G
                + " { ?e ?p ?o } } WHERE { GRAPH "
                + G
                + " { ?e a vm:ExternalVocabulary ; vm:name ?p_name ; ?p ?o } }");
        Sparql.setString(pss, "p_name", name);
        fuseki.update(Sparql.render(pss));
    }

    // ---------------------------------------------------------------- health

    /** The one bounded call of the health view (D134). */
    public boolean storeAnswers() {
        try {
            fuseki.queryOnce("ASK { ?s ?p ?o }", java.time.Duration.ofSeconds(2));
            return true;
        } catch (StoreUnavailableException | StoreException e) {
            return false;
        }
    }
}
