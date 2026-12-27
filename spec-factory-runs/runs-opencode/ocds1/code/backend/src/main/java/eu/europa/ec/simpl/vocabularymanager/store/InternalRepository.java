package eu.europa.ec.simpl.vocabularymanager.store;

import eu.europa.ec.simpl.vocabularymanager.domain.PageResult;
import eu.europa.ec.simpl.vocabularymanager.domain.Status;
import eu.europa.ec.simpl.vocabularymanager.domain.VersionRow;
import eu.europa.ec.simpl.vocabularymanager.domain.VocabularyRow;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import org.apache.jena.query.ParameterizedSparqlString;
import org.springframework.stereotype.Repository;

@Repository
public class InternalRepository {
    private final StoreClient store;

    public InternalRepository(StoreClient store) {
        this.store = store;
    }

    public record VocabularyFilter(
            String nameLower,
            Status status,
            String creationStart,
            String creationEnd,
            String creationExact,
            String lastUpdatedStart,
            String lastUpdatedEnd,
            String lastUpdatedExact) {}

    public record NewVersionData(
            String name,
            int newVersion,
            int expectedLatest,
            String description,
            String changelog,
            String createdBy,
            String now,
            String contentBase64,
            String contentHash,
            String writeId) {}

    public List<VocabularyRow> listVocabularies(VocabularyFilter filter, String sort, int page, int pageSize) {
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        pss.setCommandText(RdfNames.PREFIXES
                + "SELECT ?name ?nameLower ?status ?latestVersion ?description ?createdBy ?creationDate ?lastUpdateDate WHERE {\n"
                + "  GRAPH <"
                + RdfNames.GRAPH_INTERNAL
                + "> {\n"
                + "    ?v a vm:InternalVocabulary ; vm:name ?name ; vm:nameLower ?nameLower ; vm:status ?status ; vm:latestVersion ?latestVersion ; vm:creationDate ?creationDate ; vm:lastUpdateDate ?lastUpdateDate ; vm:createdBy ?createdBy .\n"
                + "    ?ver a vm:InternalVocabularyVersion ; vm:vocabularyName ?name ; vm:version ?latestVersion ; vm:description ?description .\n"
                + filterClauses(filter, pss)
                + "  }\n"
                + "} ORDER BY "
                + orderBy(sort)
                + " LIMIT ?pLimit OFFSET ?pOffset");
        pss.setLiteral("pLimit", pageSize);
        pss.setLiteral("pOffset", ((long) page - 1L) * pageSize);
        List<SparqlRow> rows = store.select(pss.toString());
        List<VocabularyRow> items = new ArrayList<>();
        for (SparqlRow row : rows) {
            items.add(new VocabularyRow(
                    row.str("name"),
                    row.str("nameLower"),
                    row.str("status"),
                    row.integer("latestVersion") == null ? 0 : row.integer("latestVersion"),
                    row.str("description"),
                    row.str("createdBy"),
                    row.str("creationDate"),
                    row.str("lastUpdateDate")));
        }
        return items;
    }

    public long countVocabularies(VocabularyFilter filter) {
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        pss.setCommandText(RdfNames.PREFIXES
                + "SELECT (COUNT(?v) AS ?pTotal) WHERE {\n"
                + "  GRAPH <"
                + RdfNames.GRAPH_INTERNAL
                + "> {\n"
                + "    ?v a vm:InternalVocabulary ; vm:name ?name ; vm:nameLower ?nameLower ; vm:status ?status ; vm:creationDate ?creationDate ; vm:lastUpdateDate ?lastUpdateDate .\n"
                + filterClauses(filter, pss)
                + "  }\n"
                + "}");
        List<SparqlRow> rows = store.select(pss.toString());
        if (rows.isEmpty()) return 0L;
        Long total = rows.get(0).longValue("pTotal");
        return total == null ? 0L : total;
    }

    private String filterClauses(VocabularyFilter filter, ParameterizedSparqlString pss) {
        StringBuilder clauses = new StringBuilder();
        if (filter.nameLower() != null) {
            clauses.append("    FILTER(CONTAINS(?nameLower, ?pNameFilter))\n");
            pss.setLiteral("pNameFilter", filter.nameLower());
        }
        if (filter.status() != null) {
            clauses.append("    FILTER(?status = ?pStatus)\n");
            pss.setLiteral("pStatus", filter.status().name());
        }
        if (filter.creationExact() != null) {
            clauses.append("    FILTER(?creationDate = ?pCreationExact)\n");
            pss.setLiteral("pCreationExact", filter.creationExact());
        }
        if (filter.creationStart() != null) {
            clauses.append("    FILTER(?creationDate >= ?pCreationStart && ?creationDate <= ?pCreationEnd)\n");
            pss.setLiteral("pCreationStart", filter.creationStart());
            pss.setLiteral("pCreationEnd", filter.creationEnd());
        }
        if (filter.lastUpdatedExact() != null) {
            clauses.append("    FILTER(?lastUpdateDate = ?pLastExact)\n");
            pss.setLiteral("pLastExact", filter.lastUpdatedExact());
        }
        if (filter.lastUpdatedStart() != null) {
            clauses.append("    FILTER(?lastUpdateDate >= ?pLastStart && ?lastUpdateDate <= ?pLastEnd)\n");
            pss.setLiteral("pLastStart", filter.lastUpdatedStart());
            pss.setLiteral("pLastEnd", filter.lastUpdatedEnd());
        }
        return clauses.toString();
    }

    private String orderBy(String sort) {
        String value = sort == null ? "name" : sort;
        boolean desc = value.startsWith("-");
        String field = desc ? value.substring(1) : value;
        String dir = desc ? "DESC" : "ASC";
        return switch (field) {
            case "status" -> dir + "(?status) ASC(?name)";
            case "creationDate" -> dir + "(?creationDate) ASC(?name)";
            case "lastUpdated" -> dir + "(?lastUpdateDate) ASC(?name)";
            default -> dir + "(?name) ASC(?name)";
        };
    }

    public Optional<VocabularyRow> findVocabulary(String name) {
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        pss.setCommandText(RdfNames.PREFIXES
                + "SELECT ?name ?nameLower ?status ?latestVersion ?description ?createdBy ?creationDate ?lastUpdateDate WHERE {\n"
                + "  GRAPH <"
                + RdfNames.GRAPH_INTERNAL
                + "> {\n"
                + "    ?v a vm:InternalVocabulary ; vm:name ?pName ; vm:nameLower ?nameLower ; vm:status ?status ; vm:latestVersion ?latestVersion ; vm:creationDate ?creationDate ; vm:lastUpdateDate ?lastUpdateDate ; vm:createdBy ?createdBy .\n"
                + "    ?ver a vm:InternalVocabularyVersion ; vm:vocabularyName ?pName ; vm:version ?latestVersion ; vm:description ?description .\n"
                + "    BIND(?pName AS ?name)\n"
                + "  }\n"
                + "} LIMIT 2");
        pss.setLiteral("pName", name);
        List<SparqlRow> rows = store.select(pss.toString());
        if (rows.isEmpty()) return Optional.empty();
        SparqlRow row = rows.get(0);
        return Optional.of(new VocabularyRow(
                row.str("name"),
                row.str("nameLower"),
                row.str("status"),
                row.integer("latestVersion") == null ? 0 : row.integer("latestVersion"),
                row.str("description"),
                row.str("createdBy"),
                row.str("creationDate"),
                row.str("lastUpdateDate")));
    }

    public boolean existsNameIgnoreCase(String nameLower) {
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        pss.setCommandText(RdfNames.PREFIXES
                + "ASK { GRAPH <"
                + RdfNames.GRAPH_INTERNAL
                + "> { ?v a vm:InternalVocabulary ; vm:nameLower ?pNameLower . } }");
        pss.setLiteral("pNameLower", nameLower);
        return store.ask(pss.toString());
    }

    public boolean creationSucceeded(String name, String creationId) {
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        pss.setCommandText(RdfNames.PREFIXES
                + "ASK { GRAPH <"
                + RdfNames.GRAPH_INTERNAL
                + "> { ?v a vm:InternalVocabulary ; vm:name ?pName ; vm:creationId ?pId . } }");
        pss.setLiteral("pName", name);
        pss.setLiteral("pId", creationId);
        return store.ask(pss.toString());
    }

    public void createVocabulary(
            String name,
            String nameLower,
            String description,
            String changelog,
            String createdBy,
            String now,
            String contentBase64,
            String contentHash,
            String creationId) {
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        pss.setCommandText(RdfNames.PREFIXES
                + "INSERT {\n"
                + "  GRAPH <"
                + RdfNames.GRAPH_INTERNAL
                + "> {\n"
                + "    ?pVocab a vm:InternalVocabulary ; vm:name ?pName ; vm:nameLower ?pNameLower ; vm:status \"ACTIVE\" ; vm:latestVersion 1 ; vm:creationDate ?pNow ; vm:lastUpdateDate ?pNow ; vm:createdBy ?pCreatedBy ; vm:creationId ?pCreationId .\n"
                + "    ?pVersion a vm:InternalVocabularyVersion ; vm:vocabularyName ?pName ; vm:version 1 ; vm:description ?pDescription ; vm:changelog ?pChangelog ; vm:status \"ACTIVE\" ; vm:creationDate ?pNow ; vm:lastUpdateDate ?pNow ; vm:createdBy ?pCreatedBy ; vm:contentBase64 ?pContent ; vm:contentHash ?pHash ; vm:writeId ?pCreationId .\n"
                + "  }\n"
                + "} WHERE {\n"
                + "  GRAPH <"
                + RdfNames.GRAPH_INTERNAL
                + "> { FILTER NOT EXISTS { ?existing a vm:InternalVocabulary ; vm:nameLower ?pNameLower . } }\n"
                + "}");
        pss.setIri("pVocab", RdfNames.vocabularyUri(name));
        pss.setIri("pVersion", RdfNames.versionUri(name, 1));
        pss.setLiteral("pName", name);
        pss.setLiteral("pNameLower", nameLower);
        pss.setLiteral("pDescription", description);
        pss.setLiteral("pChangelog", changelog);
        pss.setLiteral("pCreatedBy", createdBy);
        pss.setLiteral("pNow", now);
        pss.setLiteral("pContent", contentBase64);
        pss.setLiteral("pHash", contentHash);
        pss.setLiteral("pCreationId", creationId);
        store.update(pss.toString());
    }

    public void createVersion(NewVersionData data, String cutoff) {
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        pss.setCommandText(RdfNames.PREFIXES
                + "DELETE {\n"
                + "  GRAPH <"
                + RdfNames.GRAPH_INTERNAL
                + "> {\n"
                + "    ?old vm:status \"ACTIVE\" ; vm:lastUpdateDate ?pOldLast .\n"
                + "    ?vocab vm:status ?pVocabStatus ; vm:lastUpdateDate ?pOldVocabLast ; vm:latestVersion ?pExpectedLatest .\n"
                + "    ?deadReceipt a vm:Receipt ; vm:receiptVocabulary ?pName ; vm:receiptTime ?pDeadReceiptTime .\n"
                + "  }\n"
                + "} INSERT {\n"
                + "  GRAPH <"
                + RdfNames.GRAPH_INTERNAL
                + "> {\n"
                + "    ?vocab vm:status ?pVocabStatus ; vm:lastUpdateDate ?pNow ; vm:latestVersion ?pNewVersion .\n"
                + "    ?pNew a vm:InternalVocabularyVersion ; vm:vocabularyName ?pName ; vm:version ?pNewVersion ; vm:description ?pDescription ; vm:changelog ?pChangelog ; vm:status \"ACTIVE\" ; vm:creationDate ?pNow ; vm:lastUpdateDate ?pNow ; vm:createdBy ?pCreatedBy ; vm:contentBase64 ?pContent ; vm:contentHash ?pHash ; vm:writeId ?pWriteId .\n"
                + "    ?old vm:status \"DEPRECATED\" ; vm:lastUpdateDate ?pNow .\n"
                + "  }\n"
                + "} WHERE {\n"
                + "  GRAPH <"
                + RdfNames.GRAPH_INTERNAL
                + "> {\n"
                + "    ?vocab a vm:InternalVocabulary ; vm:name ?pName ; vm:latestVersion ?pLatest ; vm:status ?pVocabStatus ; vm:lastUpdateDate ?pOldVocabLast .\n"
                + "    FILTER(?pLatest = ?pExpectedLatest)\n"
                + "    OPTIONAL {\n"
                + "      ?old a vm:InternalVocabularyVersion ; vm:vocabularyName ?pName ; vm:version ?pOldVersion ; vm:status \"ACTIVE\" ; vm:lastUpdateDate ?pOldLast .\n"
                + "      FILTER(?pOldVersion < ?pNewVersion)\n"
                + "    }\n"
                + "    OPTIONAL {\n"
                + "      ?deadReceipt a vm:Receipt ; vm:receiptVocabulary ?pName ; vm:receiptTime ?pDeadReceiptTime .\n"
                + "      FILTER(?pDeadReceiptTime < ?pCutoff)\n"
                + "    }\n"
                + "  }\n"
                + "}");
        pss.setIri("pNew", RdfNames.versionUri(data.name(), data.newVersion()));
        pss.setLiteral("pName", data.name());
        pss.setLiteral("pNewVersion", data.newVersion());
        pss.setLiteral("pExpectedLatest", data.expectedLatest());
        pss.setLiteral("pDescription", data.description());
        pss.setLiteral("pChangelog", data.changelog());
        pss.setLiteral("pCreatedBy", data.createdBy());
        pss.setLiteral("pNow", data.now());
        pss.setLiteral("pContent", data.contentBase64());
        pss.setLiteral("pHash", data.contentHash());
        pss.setLiteral("pWriteId", data.writeId());
        pss.setLiteral("pCutoff", cutoff);
        store.update(pss.toString());
    }

    public boolean versionWriteSucceeded(String name, int version, String writeId) {
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        pss.setCommandText(
                RdfNames.PREFIXES
                        + "ASK { GRAPH <"
                        + RdfNames.GRAPH_INTERNAL
                        + "> { ?v a vm:InternalVocabularyVersion ; vm:vocabularyName ?pName ; vm:version ?pVersion ; vm:writeId ?pWriteId . } }");
        pss.setLiteral("pName", name);
        pss.setLiteral("pVersion", version);
        pss.setLiteral("pWriteId", writeId);
        return store.ask(pss.toString());
    }

    public void updateVocabularyStatusConditional(
            String name, String oldStatus, String newStatus, String now, String receiptId, String cutoff) {
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        pss.setCommandText(RdfNames.PREFIXES
                + "DELETE {\n"
                + "  GRAPH <"
                + RdfNames.GRAPH_INTERNAL
                + "> {\n"
                + "    ?vocab vm:status ?pOldStatus ; vm:lastUpdateDate ?pOldLast .\n"
                + "    ?deadReceipt a vm:Receipt ; vm:receiptVocabulary ?pName ; vm:receiptTime ?pDeadTime .\n"
                + "  }\n"
                + "} INSERT {\n"
                + "  GRAPH <"
                + RdfNames.GRAPH_INTERNAL
                + "> {\n"
                + "    ?vocab vm:status ?pNewStatus ; vm:lastUpdateDate ?pNow .\n"
                + "    ?pReceipt a vm:Receipt ; vm:receiptVocabulary ?pName ; vm:receiptTime ?pNow ; vm:receiptId ?pReceiptId .\n"
                + "  }\n"
                + "} WHERE {\n"
                + "  GRAPH <"
                + RdfNames.GRAPH_INTERNAL
                + "> {\n"
                + "    ?vocab a vm:InternalVocabulary ; vm:name ?pName ; vm:status ?pCurrentStatus ; vm:lastUpdateDate ?pOldLast .\n"
                + "    FILTER(?pCurrentStatus = ?pOldStatus)\n"
                + "    OPTIONAL {\n"
                + "      ?deadReceipt a vm:Receipt ; vm:receiptVocabulary ?pName ; vm:receiptTime ?pDeadTime .\n"
                + "      FILTER(?pDeadTime < ?pCutoff)\n"
                + "    }\n"
                + "  }\n"
                + "}");
        pss.setIri("pReceipt", RdfNames.receiptUri(receiptId));
        pss.setLiteral("pName", name);
        pss.setLiteral("pOldStatus", oldStatus);
        pss.setLiteral("pNewStatus", newStatus);
        pss.setLiteral("pNow", now);
        pss.setLiteral("pReceiptId", receiptId);
        pss.setLiteral("pCutoff", cutoff);
        store.update(pss.toString());
    }

    public void updateVersionStatusConditional(
            String name, int version, String oldStatus, String newStatus, String now, String receiptId, String cutoff) {
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        pss.setCommandText(RdfNames.PREFIXES
                + "DELETE {\n"
                + "  GRAPH <"
                + RdfNames.GRAPH_INTERNAL
                + "> {\n"
                + "    ?ver vm:status ?pOldStatus ; vm:lastUpdateDate ?pOldVerLast .\n"
                + "    ?vocab vm:lastUpdateDate ?pOldVocabLast .\n"
                + "    ?deadReceipt a vm:Receipt ; vm:receiptVocabulary ?pName ; vm:receiptTime ?pDeadTime .\n"
                + "  }\n"
                + "} INSERT {\n"
                + "  GRAPH <"
                + RdfNames.GRAPH_INTERNAL
                + "> {\n"
                + "    ?ver vm:status ?pNewStatus ; vm:lastUpdateDate ?pNow .\n"
                + "    ?vocab vm:lastUpdateDate ?pNow .\n"
                + "    ?pReceipt a vm:Receipt ; vm:receiptVocabulary ?pName ; vm:receiptTime ?pNow ; vm:receiptId ?pReceiptId .\n"
                + "  }\n"
                + "} WHERE {\n"
                + "  GRAPH <"
                + RdfNames.GRAPH_INTERNAL
                + "> {\n"
                + "    ?vocab a vm:InternalVocabulary ; vm:name ?pName ; vm:lastUpdateDate ?pOldVocabLast .\n"
                + "    ?ver a vm:InternalVocabularyVersion ; vm:vocabularyName ?pName ; vm:version ?pVersion ; vm:status ?pCurrentStatus ; vm:lastUpdateDate ?pOldVerLast .\n"
                + "    FILTER(?pCurrentStatus = ?pOldStatus)\n"
                + "    OPTIONAL {\n"
                + "      ?deadReceipt a vm:Receipt ; vm:receiptVocabulary ?pName ; vm:receiptTime ?pDeadTime .\n"
                + "      FILTER(?pDeadTime < ?pCutoff)\n"
                + "    }\n"
                + "  }\n"
                + "}");
        pss.setIri("pReceipt", RdfNames.receiptUri(receiptId));
        pss.setLiteral("pName", name);
        pss.setLiteral("pVersion", version);
        pss.setLiteral("pOldStatus", oldStatus);
        pss.setLiteral("pNewStatus", newStatus);
        pss.setLiteral("pNow", now);
        pss.setLiteral("pReceiptId", receiptId);
        pss.setLiteral("pCutoff", cutoff);
        store.update(pss.toString());
    }

    public boolean receiptExists(String receiptId) {
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        pss.setCommandText(RdfNames.PREFIXES
                + "ASK { GRAPH <"
                + RdfNames.GRAPH_INTERNAL
                + "> { ?r a vm:Receipt ; vm:receiptId ?pReceiptId . } }");
        pss.setLiteral("pReceiptId", receiptId);
        return store.ask(pss.toString());
    }

    public List<VersionRow> listVersions(
            String name, int latestVersion, String vocabularyStatus, String sort, int page, int pageSize) {
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        pss.setCommandText(RdfNames.PREFIXES
                + "SELECT ?name ?version ?description ?changelog ?status ?createdBy ?creationDate ?lastUpdateDate ?contentHash ?latestVersion ?vocabStatus WHERE {\n"
                + "  GRAPH <"
                + RdfNames.GRAPH_INTERNAL
                + "> {\n"
                + "    ?ver a vm:InternalVocabularyVersion ; vm:vocabularyName ?pName ; vm:version ?version ; vm:description ?description ; vm:changelog ?changelog ; vm:status ?status ; vm:createdBy ?createdBy ; vm:creationDate ?creationDate ; vm:lastUpdateDate ?lastUpdateDate ; vm:contentHash ?contentHash .\n"
                + "    BIND(?pName AS ?name)\n"
                + "    BIND(?pLatest AS ?latestVersion)\n"
                + "    BIND(?pVocabStatus AS ?vocabStatus)\n"
                + "  }\n"
                + "} ORDER BY "
                + versionOrderBy(sort)
                + " LIMIT ?pLimit OFFSET ?pOffset");
        pss.setLiteral("pName", name);
        pss.setLiteral("pLatest", latestVersion);
        pss.setLiteral("pVocabStatus", vocabularyStatus);
        pss.setLiteral("pLimit", pageSize);
        pss.setLiteral("pOffset", ((long) page - 1L) * pageSize);
        return mapVersionRows(store.select(pss.toString()));
    }

    private String versionOrderBy(String sort) {
        String value = sort == null ? "-version" : sort;
        boolean desc = value.startsWith("-");
        String field = desc ? value.substring(1) : value;
        if ("version".equals(field)) return "DESC(?version)";
        String dir = desc ? "DESC" : "ASC";
        return switch (field) {
            case "status" -> dir + "(?status) DESC(?version)";
            case "creationDate" -> dir + "(?creationDate) DESC(?version)";
            default -> dir + "(?name) DESC(?version)";
        };
    }

    public long countVersions(String name) {
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        pss.setCommandText(RdfNames.PREFIXES
                + "SELECT (COUNT(?ver) AS ?pTotal) WHERE { GRAPH <"
                + RdfNames.GRAPH_INTERNAL
                + "> { ?ver a vm:InternalVocabularyVersion ; vm:vocabularyName ?pName . } }");
        pss.setLiteral("pName", name);
        List<SparqlRow> rows = store.select(pss.toString());
        if (rows.isEmpty()) return 0L;
        Long total = rows.get(0).longValue("pTotal");
        return total == null ? 0L : total;
    }

    public Optional<VersionRow> findVersion(String name, int version) {
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        pss.setCommandText(RdfNames.PREFIXES
                + "SELECT ?name ?version ?description ?changelog ?status ?createdBy ?creationDate ?lastUpdateDate ?contentHash ?latestVersion ?vocabStatus WHERE {\n"
                + "  GRAPH <"
                + RdfNames.GRAPH_INTERNAL
                + "> {\n"
                + "    ?vocab a vm:InternalVocabulary ; vm:name ?pName ; vm:latestVersion ?latestVersion ; vm:status ?vocabStatus .\n"
                + "    ?ver a vm:InternalVocabularyVersion ; vm:vocabularyName ?pName ; vm:version ?pVersion ; vm:description ?description ; vm:changelog ?changelog ; vm:status ?status ; vm:createdBy ?createdBy ; vm:creationDate ?creationDate ; vm:lastUpdateDate ?lastUpdateDate ; vm:contentHash ?contentHash .\n"
                + "    BIND(?pName AS ?name)\n"
                + "    BIND(?pVersion AS ?version)\n"
                + "  }\n"
                + "} LIMIT 2");
        pss.setLiteral("pName", name);
        pss.setLiteral("pVersion", version);
        List<VersionRow> rows = mapVersionRows(store.select(pss.toString()));
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    public Optional<VersionRow> findLatestVersion(String name) {
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        pss.setCommandText(RdfNames.PREFIXES
                + "SELECT ?name ?version ?description ?changelog ?status ?createdBy ?creationDate ?lastUpdateDate ?contentHash ?latestVersion ?vocabStatus WHERE {\n"
                + "  GRAPH <"
                + RdfNames.GRAPH_INTERNAL
                + "> {\n"
                + "    ?vocab a vm:InternalVocabulary ; vm:name ?pName ; vm:latestVersion ?latestVersion ; vm:status ?vocabStatus .\n"
                + "    ?ver a vm:InternalVocabularyVersion ; vm:vocabularyName ?pName ; vm:version ?latestVersion ; vm:description ?description ; vm:changelog ?changelog ; vm:status ?status ; vm:createdBy ?createdBy ; vm:creationDate ?creationDate ; vm:lastUpdateDate ?lastUpdateDate ; vm:contentHash ?contentHash .\n"
                + "    BIND(?pName AS ?name)\n"
                + "    BIND(?latestVersion AS ?version)\n"
                + "  }\n"
                + "} LIMIT 2");
        pss.setLiteral("pName", name);
        List<VersionRow> rows = mapVersionRows(store.select(pss.toString()));
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    public Optional<String> findContentBase64(String name, Integer version) {
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        String versionClause = version == null ? "vm:version ?latestVersion ;" : "vm:version ?pVersion ;";
        pss.setCommandText(RdfNames.PREFIXES
                + "SELECT ?contentBase64 WHERE { GRAPH <"
                + RdfNames.GRAPH_INTERNAL
                + "> { ?vocab a vm:InternalVocabulary ; vm:name ?pName ; vm:latestVersion ?latestVersion . ?ver a vm:InternalVocabularyVersion ; vm:vocabularyName ?pName ; "
                + versionClause
                + " vm:contentBase64 ?contentBase64 . } } LIMIT 2");
        pss.setLiteral("pName", name);
        if (version != null) pss.setLiteral("pVersion", version);
        List<SparqlRow> rows = store.select(pss.toString());
        if (rows.isEmpty()) return Optional.empty();
        return Optional.ofNullable(rows.get(0).str("contentBase64"));
    }

    private List<VersionRow> mapVersionRows(List<SparqlRow> rows) {
        List<VersionRow> result = new ArrayList<>();
        for (SparqlRow row : rows) {
            result.add(new VersionRow(
                    row.str("name"),
                    row.integer("version") == null ? 0 : row.integer("version"),
                    row.str("description"),
                    row.str("changelog"),
                    row.str("status"),
                    row.str("createdBy"),
                    row.str("creationDate"),
                    row.str("lastUpdateDate"),
                    row.str("contentHash"),
                    row.str("contentBase64"),
                    row.integer("latestVersion") == null ? 0 : row.integer("latestVersion"),
                    row.str("vocabStatus")));
        }
        return result;
    }

    public PageResult<VersionRow> pageVersions(
            String name, int latestVersion, String vocabStatus, String sort, int page, int pageSize) {
        List<VersionRow> items = listVersions(name, latestVersion, vocabStatus, sort, page, pageSize);
        long total = countVersions(name);
        return new PageResult<>(items, total, page, pageSize);
    }

    public record SearchRow(
            String name, Integer requestedVersion, String vocabStatus, Integer latestVersion, String versionStatus) {}

    public java.util.Map<ReferenceRepository.InternalKey, SearchRow> search(
            java.util.List<ReferenceRepository.InternalKey> refs) {
        java.util.Map<ReferenceRepository.InternalKey, SearchRow> result = new LinkedHashMap<>();
        if (refs.isEmpty()) return result;
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        List<ReferenceRepository.InternalKey> latestRefs = new ArrayList<>();
        List<ReferenceRepository.InternalKey> versionRefs = new ArrayList<>();
        for (ReferenceRepository.InternalKey key : refs) {
            if (key.version() == null) latestRefs.add(key);
            else versionRefs.add(key);
        }
        StringBuilder branches = new StringBuilder();
        if (!latestRefs.isEmpty()) {
            StringBuilder values = new StringBuilder();
            for (int i = 0; i < latestRefs.size(); i++) {
                values.append("?pName").append(i).append(" ");
                pss.setLiteral("pName" + i, latestRefs.get(i).name());
            }
            branches.append("  {\n"
                    + "    VALUES ?refName { "
                    + values
                    + "}\n"
                    + "    GRAPH <"
                    + RdfNames.GRAPH_INTERNAL
                    + "> {\n"
                    + "      ?vocab a vm:InternalVocabulary ; vm:name ?refName ; vm:status ?vocabStatus ; vm:latestVersion ?latestVersion .\n"
                    + "    }\n"
                    + "  }");
        }
        if (!versionRefs.isEmpty()) {
            if (branches.length() > 0) branches.append("\n  UNION\n");
            StringBuilder values = new StringBuilder();
            for (int i = 0; i < versionRefs.size(); i++) {
                values.append("(?pName").append(i).append(" ?pVer").append(i).append(") ");
                pss.setLiteral("pName" + i, versionRefs.get(i).name());
                pss.setLiteral("pVer" + i, versionRefs.get(i).version());
            }
            branches.append("  {\n"
                    + "    VALUES (?refName ?reqVersion) { "
                    + values
                    + "}\n"
                    + "    GRAPH <"
                    + RdfNames.GRAPH_INTERNAL
                    + "> {\n"
                    + "      ?vocab a vm:InternalVocabulary ; vm:name ?refName ; vm:status ?vocabStatus ; vm:latestVersion ?latestVersion .\n"
                    + "      ?ver a vm:InternalVocabularyVersion ; vm:vocabularyName ?refName ; vm:version ?reqVersion ; vm:status ?versionStatus .\n"
                    + "    }\n"
                    + "  }");
        }
        pss.setCommandText(RdfNames.PREFIXES
                + "SELECT ?refName ?reqVersion ?vocabStatus ?latestVersion ?versionStatus WHERE {\n"
                + branches
                + "\n} LIMIT 101");
        for (SparqlRow row : store.select(pss.toString())) {
            String name = row.str("refName");
            Integer req = row.integer("reqVersion");
            SearchRow searchRow = new SearchRow(
                    name, req, row.str("vocabStatus"), row.integer("latestVersion"), row.str("versionStatus"));
            result.putIfAbsent(new ReferenceRepository.InternalKey(name, req), searchRow);
        }
        return result;
    }
}
