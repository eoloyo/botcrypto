package eu.europa.ec.simpl.vocabularymanager.store;

import eu.europa.ec.simpl.vocabularymanager.domain.ExternalVocabularyRow;
import eu.europa.ec.simpl.vocabularymanager.domain.PageResult;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.jena.query.ParameterizedSparqlString;
import org.springframework.stereotype.Repository;

@Repository
public class ExternalRepository {
    private final StoreClient store;

    public ExternalRepository(StoreClient store) {
        this.store = store;
    }

    public List<ExternalVocabularyRow> listExternalVocabularies(int page, int pageSize) {
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        pss.setCommandText(RdfNames.PREFIXES
                + "SELECT ?name ?nameLower ?namespaceUri ?namespaceKey ?aliasUrisText ?sourceUri ?description ?createdBy ?creationDate ?contentHash WHERE {\n"
                + "  GRAPH <"
                + RdfNames.GRAPH_EXTERNAL
                + "> {\n"
                + "    ?e a vm:ExternalVocabulary ; vm:name ?name ; vm:nameLower ?nameLower ; vm:namespaceUri ?namespaceUri ; vm:namespaceKey ?namespaceKey ; vm:aliasUrisText ?aliasUrisText ; vm:createdBy ?createdBy ; vm:creationDate ?creationDate ; vm:contentHash ?contentHash .\n"
                + "    OPTIONAL { ?e vm:sourceUri ?sourceUri }\n"
                + "    OPTIONAL { ?e vm:description ?description }\n"
                + "  }\n"
                + "} ORDER BY ASC(?name) LIMIT ?pLimit OFFSET ?pOffset");
        pss.setLiteral("pLimit", pageSize);
        pss.setLiteral("pOffset", ((long) page - 1L) * pageSize);
        return mapExternalRows(store.select(pss.toString()));
    }

    public long countExternalVocabularies() {
        List<SparqlRow> rows = store.select(RdfNames.PREFIXES
                + "SELECT (COUNT(?e) AS ?pTotal) WHERE { GRAPH <"
                + RdfNames.GRAPH_EXTERNAL
                + "> { ?e a vm:ExternalVocabulary . } }");
        if (rows.isEmpty()) return 0L;
        Long total = rows.get(0).longValue("pTotal");
        return total == null ? 0L : total;
    }

    public PageResult<ExternalVocabularyRow> pageExternalVocabularies(int page, int pageSize) {
        List<ExternalVocabularyRow> items = listExternalVocabularies(page, pageSize);
        long total = countExternalVocabularies();
        return new PageResult<>(items, total, page, pageSize);
    }

    public Optional<ExternalVocabularyRow> findExternalVocabulary(String name) {
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        pss.setCommandText(RdfNames.PREFIXES
                + "SELECT ?name ?nameLower ?namespaceUri ?namespaceKey ?aliasUrisText ?sourceUri ?description ?createdBy ?creationDate ?contentHash WHERE {\n"
                + "  GRAPH <"
                + RdfNames.GRAPH_EXTERNAL
                + "> {\n"
                + "    ?e a vm:ExternalVocabulary ; vm:name ?pName ; vm:nameLower ?nameLower ; vm:namespaceUri ?namespaceUri ; vm:namespaceKey ?namespaceKey ; vm:aliasUrisText ?aliasUrisText ; vm:createdBy ?createdBy ; vm:creationDate ?creationDate ; vm:contentHash ?contentHash .\n"
                + "    OPTIONAL { ?e vm:sourceUri ?sourceUri }\n"
                + "    OPTIONAL { ?e vm:description ?description }\n"
                + "    BIND(?pName AS ?name)\n"
                + "  }\n"
                + "} LIMIT 2");
        pss.setLiteral("pName", name);
        List<ExternalVocabularyRow> rows = mapExternalRows(store.select(pss.toString()));
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    public Optional<ExternalVocabularyRow> findExternalByNameLower(String nameLower) {
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        pss.setCommandText(RdfNames.PREFIXES
                + "SELECT ?name ?nameLower ?namespaceUri ?namespaceKey ?aliasUrisText ?sourceUri ?description ?createdBy ?creationDate ?contentHash WHERE {\n"
                + "  GRAPH <"
                + RdfNames.GRAPH_EXTERNAL
                + "> {\n"
                + "    ?e a vm:ExternalVocabulary ; vm:name ?name ; vm:nameLower ?pNameLower ; vm:namespaceUri ?namespaceUri ; vm:namespaceKey ?namespaceKey ; vm:aliasUrisText ?aliasUrisText ; vm:createdBy ?createdBy ; vm:creationDate ?creationDate ; vm:contentHash ?contentHash .\n"
                + "    OPTIONAL { ?e vm:sourceUri ?sourceUri }\n"
                + "    OPTIONAL { ?e vm:description ?description }\n"
                + "  }\n"
                + "} LIMIT 2");
        pss.setLiteral("pNameLower", nameLower);
        List<ExternalVocabularyRow> rows = mapExternalRows(store.select(pss.toString()));
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    public Map<String, ExternalVocabularyRow> findByKeys(List<String> keys) {
        Map<String, ExternalVocabularyRow> result = new LinkedHashMap<>();
        if (keys.isEmpty()) return result;
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        StringBuilder values = new StringBuilder();
        for (int i = 0; i < keys.size(); i++) {
            values.append("?pKey").append(i).append(" ");
            pss.setLiteral("pKey" + i, keys.get(i));
        }
        pss.setCommandText(RdfNames.PREFIXES
                + "SELECT DISTINCT ?key ?name ?nameLower ?namespaceUri ?namespaceKey ?aliasUrisText ?sourceUri ?description ?createdBy ?creationDate ?contentHash WHERE {\n"
                + "  VALUES ?key { "
                + values
                + "}\n"
                + "  GRAPH <"
                + RdfNames.GRAPH_EXTERNAL
                + "> {\n"
                + "    ?e a vm:ExternalVocabulary ; vm:name ?name ; vm:nameLower ?nameLower ; vm:namespaceUri ?namespaceUri ; vm:namespaceKey ?namespaceKey ; vm:aliasUrisText ?aliasUrisText ; vm:createdBy ?createdBy ; vm:creationDate ?creationDate ; vm:contentHash ?contentHash .\n"
                + "    OPTIONAL { ?e vm:sourceUri ?sourceUri }\n"
                + "    OPTIONAL { ?e vm:description ?description }\n"
                + "    { ?e vm:namespaceKey ?key } UNION { ?e vm:aliasKey ?key }\n"
                + "  }\n"
                + "} LIMIT 101");
        for (SparqlRow row : store.select(pss.toString())) {
            ExternalVocabularyRow vocab = rowToExternal(row);
            String key = row.str("key");
            if (key != null) result.putIfAbsent(key, vocab);
        }
        return result;
    }

    public Optional<ExternalVocabularyRow> findByKey(String key) {
        Map<String, ExternalVocabularyRow> found = findByKeys(List.of(key));
        return Optional.ofNullable(found.get(key));
    }

    public Optional<ExternalVocabularyRow> findExternalContentByKey(String key) {
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        pss.setCommandText(RdfNames.PREFIXES
                + "SELECT ?name ?nameLower ?namespaceUri ?namespaceKey ?aliasUrisText ?sourceUri ?description ?createdBy ?creationDate ?contentHash ?contentBase64 WHERE {\n"
                + "  GRAPH <"
                + RdfNames.GRAPH_EXTERNAL
                + "> {\n"
                + "    ?e a vm:ExternalVocabulary ; vm:name ?name ; vm:nameLower ?nameLower ; vm:namespaceUri ?namespaceUri ; vm:namespaceKey ?namespaceKey ; vm:aliasUrisText ?aliasUrisText ; vm:createdBy ?createdBy ; vm:creationDate ?creationDate ; vm:contentHash ?contentHash ; vm:contentBase64 ?contentBase64 .\n"
                + "    OPTIONAL { ?e vm:sourceUri ?sourceUri }\n"
                + "    OPTIONAL { ?e vm:description ?description }\n"
                + "    { ?e vm:namespaceKey ?pKey } UNION { ?e vm:aliasKey ?pKey }\n"
                + "  }\n"
                + "} LIMIT 2");
        pss.setLiteral("pKey", key);
        List<ExternalVocabularyRow> rows = mapExternalRows(store.select(pss.toString()));
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    public Optional<ExternalVocabularyRow> findExternalContentByName(String name) {
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        pss.setCommandText(RdfNames.PREFIXES
                + "SELECT ?name ?nameLower ?namespaceUri ?namespaceKey ?aliasUrisText ?sourceUri ?description ?createdBy ?creationDate ?contentHash ?contentBase64 WHERE {\n"
                + "  GRAPH <"
                + RdfNames.GRAPH_EXTERNAL
                + "> {\n"
                + "    ?e a vm:ExternalVocabulary ; vm:name ?pName ; vm:nameLower ?nameLower ; vm:namespaceUri ?namespaceUri ; vm:namespaceKey ?namespaceKey ; vm:aliasUrisText ?aliasUrisText ; vm:createdBy ?createdBy ; vm:creationDate ?creationDate ; vm:contentHash ?contentHash ; vm:contentBase64 ?contentBase64 .\n"
                + "    OPTIONAL { ?e vm:sourceUri ?sourceUri }\n"
                + "    OPTIONAL { ?e vm:description ?description }\n"
                + "    BIND(?pName AS ?name)\n"
                + "  }\n"
                + "} LIMIT 2");
        pss.setLiteral("pName", name);
        List<ExternalVocabularyRow> rows = mapExternalRows(store.select(pss.toString()));
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    public void createExternalVocabulary(
            String name,
            String nameLower,
            String namespaceUri,
            String namespaceKey,
            List<String> aliasUris,
            List<String> aliasKeys,
            String sourceUri,
            String description,
            String createdBy,
            String now,
            String contentBase64,
            String contentHash,
            String creationId) {
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        List<String> allKeys = new ArrayList<>();
        allKeys.add(namespaceKey);
        allKeys.addAll(aliasKeys);
        StringBuilder values = new StringBuilder();
        for (int i = 0; i < allKeys.size(); i++) {
            values.append("?pNewKey").append(i).append(" ");
            pss.setLiteral("pNewKey" + i, allKeys.get(i));
        }
        StringBuilder insert = new StringBuilder();
        insert.append(
                "    ?pResource a vm:ExternalVocabulary ; vm:name ?pName ; vm:nameLower ?pNameLower ; vm:namespaceUri ?pNamespaceUri ; vm:namespaceKey ?pNamespaceKey ; vm:aliasUrisText ?pAliasText ; vm:createdBy ?pCreatedBy ; vm:creationDate ?pNow ; vm:contentBase64 ?pContent ; vm:contentHash ?pHash ; vm:creationId ?pCreationId .\n");
        if (sourceUri != null) {
            insert.append("    ?pResource vm:sourceUri ?pSourceUri .\n");
            pss.setLiteral("pSourceUri", sourceUri);
        }
        if (description != null) {
            insert.append("    ?pResource vm:description ?pDescription .\n");
            pss.setLiteral("pDescription", description);
        }
        for (int i = 0; i < aliasKeys.size(); i++) {
            insert.append("    ?pResource vm:aliasKey ?pAliasKey").append(i).append(" .\n");
            pss.setLiteral("pAliasKey" + i, aliasKeys.get(i));
        }
        pss.setCommandText(RdfNames.PREFIXES
                + "INSERT {\n  GRAPH <"
                + RdfNames.GRAPH_EXTERNAL
                + "> {\n"
                + insert
                + "  }\n"
                + "} WHERE {\n"
                + "  GRAPH <"
                + RdfNames.GRAPH_EXTERNAL
                + "> {\n"
                + "    VALUES ?newKey { "
                + values
                + "}\n"
                + "    FILTER NOT EXISTS { ?existing a vm:ExternalVocabulary ; vm:nameLower ?pNameLower . }\n"
                + "    FILTER NOT EXISTS { ?other a vm:ExternalVocabulary . { ?other vm:namespaceKey ?newKey } UNION { ?other vm:aliasKey ?newKey } }\n"
                + "  }\n"
                + "}");
        pss.setIri("pResource", RdfNames.externalUri(name));
        pss.setLiteral("pName", name);
        pss.setLiteral("pNameLower", nameLower);
        pss.setLiteral("pNamespaceUri", namespaceUri);
        pss.setLiteral("pNamespaceKey", namespaceKey);
        pss.setLiteral("pAliasText", String.join("\n", aliasUris));
        pss.setLiteral("pCreatedBy", createdBy);
        pss.setLiteral("pNow", now);
        pss.setLiteral("pContent", contentBase64);
        pss.setLiteral("pHash", contentHash);
        pss.setLiteral("pCreationId", creationId);
        store.update(pss.toString());
    }

    public boolean creationSucceeded(String name, String creationId) {
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        pss.setCommandText(RdfNames.PREFIXES
                + "ASK { GRAPH <"
                + RdfNames.GRAPH_EXTERNAL
                + "> { ?e a vm:ExternalVocabulary ; vm:name ?pName ; vm:creationId ?pId . } }");
        pss.setLiteral("pName", name);
        pss.setLiteral("pId", creationId);
        return store.ask(pss.toString());
    }

    public void deleteExternalVocabulary(String name) {
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        pss.setCommandText(RdfNames.PREFIXES
                + "DELETE { GRAPH <"
                + RdfNames.GRAPH_EXTERNAL
                + "> { ?e ?p ?o . } } WHERE { GRAPH <"
                + RdfNames.GRAPH_EXTERNAL
                + "> { ?e ?p ?o . FILTER(?e = ?pResource) } }");
        pss.setIri("pResource", RdfNames.externalUri(name));
        store.update(pss.toString());
    }

    private List<ExternalVocabularyRow> mapExternalRows(List<SparqlRow> rows) {
        List<ExternalVocabularyRow> result = new ArrayList<>();
        for (SparqlRow row : rows) {
            result.add(rowToExternal(row));
        }
        return result;
    }

    private ExternalVocabularyRow rowToExternal(SparqlRow row) {
        List<String> aliases = parseAliases(row.str("aliasUrisText"));
        List<String> aliasKeys = new ArrayList<>();
        for (String alias : aliases) {
            aliasKeys.add(normalizeKey(alias));
        }
        return new ExternalVocabularyRow(
                row.str("name"),
                row.str("nameLower"),
                row.str("namespaceUri"),
                row.str("namespaceKey"),
                aliases,
                aliasKeys,
                row.str("sourceUri"),
                row.str("description"),
                row.str("createdBy"),
                row.str("creationDate"),
                row.str("contentHash"),
                row.str("contentBase64"));
    }

    private List<String> parseAliases(String value) {
        if (value == null || value.isEmpty()) return List.of();
        return Arrays.asList(value.split("\n", -1));
    }

    public static String normalizeKey(String uri) {
        if (uri == null) return "";
        String result = uri;
        while (result.endsWith("#") || result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }
}
