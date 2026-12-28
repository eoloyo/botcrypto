package eu.simpl.vocabularymanager.store;

import eu.simpl.vocabularymanager.store.StoreClient.Row;
import eu.simpl.vocabularymanager.validation.ReferenceData;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.apache.jena.datatypes.xsd.XSDDatatype;
import org.apache.jena.query.ParameterizedSparqlString;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.ResourceFactory;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Component
public class VocabularyStore {
  public static final String INTERNAL_GRAPH = "<urn:vocab:manager:internal>";
  public static final String CONTENT_GRAPH = "<urn:vocab:manager:content>";
  public static final String EXTERNAL_GRAPH = "<urn:vocab:manager:external>";
  public static final String EXTERNAL_CONTENT_GRAPH = "<urn:vocab:manager:external-content>";

  private static final String PREFIXES =
      "PREFIX vm: <urn:vocab:manager:>\n" + "PREFIX xsd: <http://www.w3.org/2001/XMLSchema#>\n";

  private static final int CHUNK_CHARS = 256 * 1024;
  private static final String CONTENT_TYPE = "urn:vocab:manager:Content";

  private final StoreClient client;
  private final ObjectMapper objectMapper;

  public VocabularyStore(StoreClient client, ObjectMapper objectMapper) {
    this.client = client;
    this.objectMapper = objectMapper;
  }

  public List<Row> rows(String query) {
    return client.query(query);
  }

  public void update(String update) {
    client.update(update);
  }

  private static String n(String s) {
    return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
  }

  public boolean internalNameExists(String name) {
    ParameterizedSparqlString ps = new ParameterizedSparqlString();
    ps.setCommandText(
        PREFIXES
            + "SELECT ?n WHERE { GRAPH "
            + INTERNAL_GRAPH
            + " { ?v a vm:Vocabulary ; vm:name ?n . } FILTER(LCASE(STR(?n)) = LCASE(?pName)) } LIMIT 1");
    ps.setLiteral("pName", name);
    return !client.query(ps.toString()).isEmpty();
  }

  public Optional<StoredRecords.VocabularyRecord> findVocabulary(String name) {
    ParameterizedSparqlString ps = new ParameterizedSparqlString();
    ps.setCommandText(
        PREFIXES
            + "SELECT ?name ?latestVersion ?status ?description ?createdBy ?creationDate ?lastUpdateDate WHERE { GRAPH "
            + INTERNAL_GRAPH
            + " { ?v a vm:Vocabulary ; vm:name ?pName ; vm:latestVersion ?latestVersion ; vm:status ?status ; vm:latestDescription ?description ; vm:createdBy ?createdBy ; vm:creationDate ?creationDate ; vm:lastUpdateDate ?lastUpdateDate . BIND(?pName AS ?name) } } LIMIT 1");
    ps.setLiteral("pName", name);
    List<Row> rows = client.query(ps.toString());
    if (rows.isEmpty()) {
      return Optional.empty();
    }
    Row r = rows.get(0);
    return Optional.of(
        new StoredRecords.VocabularyRecord(
            r.get("name"),
            r.intValue("latestVersion", 0),
            r.get("status"),
            r.get("description"),
            r.get("createdBy"),
            r.get("creationDate"),
            r.get("lastUpdateDate")));
  }

  public Optional<StoredRecords.VersionRecord> findVersion(String name, int version) {
    ParameterizedSparqlString ps = new ParameterizedSparqlString();
    ps.setCommandText(
        PREFIXES
            + "SELECT ?name ?version ?description ?changelog ?status ?createdBy ?creationDate ?lastUpdateDate ?sha WHERE { GRAPH "
            + INTERNAL_GRAPH
            + " { ?x a vm:Version ; vm:name ?pName ; vm:version ?pVersion ; vm:description ?description ; vm:changelog ?changelog ; vm:status ?status ; vm:createdBy ?createdBy ; vm:creationDate ?creationDate ; vm:lastUpdateDate ?lastUpdateDate ; vm:contentSha256 ?sha . BIND(?pName AS ?name) BIND(?pVersion AS ?version) } } LIMIT 1");
    ps.setLiteral("pName", name);
    ps.setLiteral("pVersion", version);
    List<Row> rows = client.query(ps.toString());
    if (rows.isEmpty()) {
      return Optional.empty();
    }
    Row r = rows.get(0);
    return Optional.of(
        new StoredRecords.VersionRecord(
            r.get("name"),
            r.intValue("version", 0),
            r.get("description"),
            r.get("changelog"),
            r.get("status"),
            r.get("createdBy"),
            r.get("creationDate"),
            r.get("lastUpdateDate"),
            r.get("sha")));
  }

  public Optional<String> latestChangeId(String name, boolean external) {
    String graph = external ? EXTERNAL_GRAPH : INTERNAL_GRAPH;
    String type = external ? "ExternalVocabulary" : "Vocabulary";
    ParameterizedSparqlString ps = new ParameterizedSparqlString();
    ps.setCommandText(
        PREFIXES
            + "SELECT ?token WHERE { GRAPH "
            + graph
            + " { ?v a vm:"
            + type
            + " ; vm:name ?pName ; vm:lastChangeId ?token . } } LIMIT 1");
    ps.setLiteral("pName", name);
    List<Row> rows = client.query(ps.toString());
    return rows.isEmpty() ? Optional.empty() : rows.stream().map(r -> r.get("token")).findFirst();
  }

  public Optional<String> versionChangeId(String name, int version) {
    ParameterizedSparqlString ps = new ParameterizedSparqlString();
    ps.setCommandText(
        PREFIXES
            + "SELECT ?token WHERE { GRAPH "
            + INTERNAL_GRAPH
            + " { ?v a vm:Version ; vm:name ?pName ; vm:version ?pVersion ; vm:lastChangeId ?token . } } LIMIT 1");
    ps.setLiteral("pName", name);
    ps.setLiteral("pVersion", version);
    List<Row> rows = client.query(ps.toString());
    return rows.isEmpty() ? Optional.empty() : rows.stream().map(r -> r.get("token")).findFirst();
  }

  private boolean hasChangeToken(String name, boolean external, String changeToken) {
    String graph = external ? EXTERNAL_GRAPH : INTERNAL_GRAPH;
    String type = external ? "ExternalVocabulary" : "Vocabulary";
    ParameterizedSparqlString ps = new ParameterizedSparqlString();
    ps.setCommandText(
        PREFIXES
            + "SELECT ?token WHERE { GRAPH "
            + graph
            + " { ?v a vm:"
            + type
            + " ; vm:name ?pName ; vm:lastChangeId ?token . FILTER(STR(?token) = STR(?pToken)) } } LIMIT 1");
    ps.setLiteral("pName", name);
    ps.setLiteral("pToken", changeToken);
    return !client.query(ps.toString()).isEmpty();
  }

  private boolean hasVersionChangeToken(String name, int version, String changeToken) {
    ParameterizedSparqlString ps = new ParameterizedSparqlString();
    ps.setCommandText(
        PREFIXES
            + "SELECT ?token WHERE { GRAPH "
            + INTERNAL_GRAPH
            + " { ?v a vm:Version ; vm:name ?pName ; vm:version ?pVersion ; vm:lastChangeId ?token . FILTER(STR(?token) = STR(?pToken)) } } LIMIT 1");
    ps.setLiteral("pName", name);
    ps.setLiteral("pVersion", version);
    ps.setLiteral("pToken", changeToken);
    return !client.query(ps.toString()).isEmpty();
  }

  public boolean insertVocabulary(
      StoredRecords.VocabularyRecord vocab,
      StoredRecords.VersionRecord version,
      byte[] content,
      String changeToken) {
    ParameterizedSparqlString ps = new ParameterizedSparqlString();
    StringBuilder sb = new StringBuilder(PREFIXES);
    sb.append("INSERT { GRAPH ")
        .append(INTERNAL_GRAPH)
        .append(
            " { ?vocab a vm:Vocabulary ; vm:name ?pName ; vm:latestVersion ?pLatest ; vm:latestDescription ?pDesc ; vm:status ?pStatus ; vm:createdBy ?pCreator ; vm:creationDate ?pCreation ; vm:lastUpdateDate ?pUpdated ; vm:lastChangeId ?pToken . ")
        .append(
            "?ver a vm:Version ; vm:name ?pName ; vm:version ?pLatest ; vm:description ?pDesc ; vm:changelog ?pChangelog ; vm:status ?pStatus ; vm:createdBy ?pCreator ; vm:creationDate ?pCreation ; vm:lastUpdateDate ?pUpdated ; vm:contentSha256 ?pSha ; vm:lastChangeId ?pToken . } ")
        .append("GRAPH ")
        .append(CONTENT_GRAPH)
        .append(" { ");
    List<String> chunks = chunks(content);
    for (int i = 0; i < chunks.size(); i++) {
      sb.append("?content a vm:Content ; vm:name ?pName ; vm:version ?pLatest ; vm:chunk ?chunk")
          .append(i)
          .append(" . ?chunk")
          .append(i)
          .append(" a vm:ContentChunk ; vm:index ")
          .append(i)
          .append(" ; vm:data ?c")
          .append(i)
          .append(" . ");
    }
    sb.append(
        "} } WHERE { BIND(IRI(?pVocabIri) AS ?vocab) BIND(IRI(?pVersionIri) AS ?ver) BIND(IRI(?pContentIri) AS ?content) ");
    for (int i = 0; i < chunks.size(); i++) {
      sb.append("BIND(IRI(?pChunkIri").append(i).append(") AS ?chunk").append(i).append(") ");
    }
    sb.append("FILTER NOT EXISTS { GRAPH ")
        .append(INTERNAL_GRAPH)
        .append(
            " { ?other a vm:Vocabulary ; vm:name ?otherName . FILTER(LCASE(STR(?otherName)) = LCASE(?pName)) } } }");
    ps.setCommandText(sb.toString());
    ps.setLiteral("pName", vocab.name());
    ps.setIri("pVocabIri", "urn:vocab:manager:vocabulary:" + vocab.name());
    ps.setIri("pVersionIri", "urn:vocab:manager:version:" + vocab.name() + ":" + version.version());
    ps.setIri("pContentIri", "urn:vocab:manager:content:" + vocab.name() + ":" + version.version());
    ps.setLiteral("pLatest", version.version());
    ps.setLiteral("pDesc", version.description());
    ps.setLiteral("pChangelog", version.changelog());
    ps.setLiteral("pStatus", version.status());
    ps.setLiteral("pCreator", version.createdBy());
    ps.setLiteral("pCreation", version.creationDate());
    ps.setLiteral("pUpdated", version.lastUpdateDate());
    ps.setLiteral("pSha", version.contentSha256());
    ps.setLiteral("pToken", changeToken);
    for (int i = 0; i < chunks.size(); i++) {
      ps.setIri(
          "pChunkIri" + i,
          "urn:vocab:manager:chunk:" + vocab.name() + ":" + version.version() + ":" + i);
      ps.setLiteral("c" + i, chunks.get(i));
    }
    client.update(ps.toString());
    return client
        .query(
            PREFIXES
                + "SELECT ?token WHERE { GRAPH "
                + INTERNAL_GRAPH
                + " { ?v a vm:Vocabulary ; vm:name "
                + n(vocab.name())
                + " ; vm:lastChangeId ?token . } } LIMIT 1")
        .stream()
        .anyMatch(r -> changeToken.equals(r.get("token")));
  }

  public boolean insertVersion(
      String name,
      int expectedLatest,
      StoredRecords.VersionRecord version,
      byte[] content,
      String changeToken) {
    ParameterizedSparqlString ps = new ParameterizedSparqlString();
    StringBuilder sb = new StringBuilder(PREFIXES);
    sb.append("DELETE { GRAPH ")
        .append(INTERNAL_GRAPH)
        .append(
            " { ?vocab vm:latestVersion ?currentLatest ; vm:latestDescription ?oldDesc ; vm:lastUpdateDate ?oldUpdated ; vm:lastChangeId ?oldToken . ?older vm:status ?oldStatus ; vm:lastUpdateDate ?oldOlderUpdated . } } INSERT { GRAPH ")
        .append(INTERNAL_GRAPH)
        .append(
            " { ?vocab vm:latestVersion ?pNewVersion ; vm:latestDescription ?pDesc ; vm:lastUpdateDate ?pUpdated ; vm:lastChangeId ?pToken . ?newVer a vm:Version ; vm:name ?pName ; vm:version ?pNewVersion ; vm:description ?pDesc ; vm:changelog ?pChangelog ; vm:status ?pStatus ; vm:createdBy ?pCreator ; vm:creationDate ?pUpdated ; vm:lastUpdateDate ?pUpdated ; vm:contentSha256 ?pSha ; vm:lastChangeId ?pToken . ?older vm:status \"DEPRECATED\" ; vm:lastUpdateDate ?pUpdated . } ")
        .append("GRAPH ")
        .append(CONTENT_GRAPH)
        .append(" { ");
    List<String> chunks = chunks(content);
    for (int i = 0; i < chunks.size(); i++) {
      sb.append(
              "?content a vm:Content ; vm:name ?pName ; vm:version ?pNewVersion ; vm:chunk ?chunk")
          .append(i)
          .append(" . ?chunk")
          .append(i)
          .append(" a vm:ContentChunk ; vm:index ")
          .append(i)
          .append(" ; vm:data ?c")
          .append(i)
          .append(" . ");
    }
    sb.append("} } WHERE { GRAPH ")
        .append(INTERNAL_GRAPH)
        .append(
            " { ?vocab a vm:Vocabulary ; vm:name ?pName ; vm:latestVersion ?currentLatest ; vm:latestDescription ?oldDesc ; vm:lastUpdateDate ?oldUpdated ; vm:lastChangeId ?oldToken . FILTER(STR(?currentLatest) = STR(?expected)) OPTIONAL { GRAPH ")
        .append(INTERNAL_GRAPH)
        .append(
            " { ?older a vm:Version ; vm:name ?pName ; vm:status ?oldStatus ; vm:lastUpdateDate ?oldOlderUpdated . FILTER(STR(?oldStatus) = \"ACTIVE\") } } } ");
    for (int i = 0; i < chunks.size(); i++) {
      sb.append("BIND(IRI(?pChunkIri").append(i).append(") AS ?chunk").append(i).append(") ");
    }
    sb.append("BIND(IRI(?pVersionIri) AS ?newVer) BIND(IRI(?pContentIri) AS ?content) }");
    ps.setCommandText(sb.toString());
    ps.setLiteral("pName", name);
    ps.setLiteral("expected", expectedLatest);
    ps.setIri("pVersionIri", "urn:vocab:manager:version:" + name + ":" + version.version());
    ps.setIri("pContentIri", "urn:vocab:manager:content:" + name + ":" + version.version());
    ps.setLiteral("pNewVersion", version.version());
    ps.setLiteral("pDesc", version.description());
    ps.setLiteral("pChangelog", version.changelog());
    ps.setLiteral("pStatus", version.status());
    ps.setLiteral("pCreator", version.createdBy());
    ps.setLiteral("pUpdated", version.lastUpdateDate());
    ps.setLiteral("pSha", version.contentSha256());
    ps.setLiteral("pToken", changeToken);
    for (int i = 0; i < chunks.size(); i++) {
      ps.setIri(
          "pChunkIri" + i, "urn:vocab:manager:chunk:" + name + ":" + version.version() + ":" + i);
      ps.setLiteral("c" + i, chunks.get(i));
    }
    client.update(ps.toString());
    return hasChangeToken(name, false, changeToken);
  }

  public boolean updateVocabularyStatus(
      String name, String expectedStatus, String newStatus, String now, String changeToken) {
    ParameterizedSparqlString ps = new ParameterizedSparqlString();
    ps.setCommandText(
        PREFIXES
            + "DELETE { GRAPH "
            + INTERNAL_GRAPH
            + " { ?v vm:status ?old ; vm:lastUpdateDate ?oldDate ; vm:lastChangeId ?oldToken . } } INSERT { GRAPH "
            + INTERNAL_GRAPH
            + " { ?v vm:status ?pNew ; vm:lastUpdateDate ?pNow ; vm:lastChangeId ?pToken . } } WHERE { GRAPH "
            + INTERNAL_GRAPH
            + " { ?v a vm:Vocabulary ; vm:name ?pName ; vm:status ?old ; vm:lastUpdateDate ?oldDate ; vm:lastChangeId ?oldToken . FILTER(STR(?old) = STR(?pExpected)) } }");
    ps.setLiteral("pName", name);
    ps.setLiteral("pExpected", expectedStatus);
    ps.setLiteral("pNew", newStatus);
    ps.setLiteral("pNow", now);
    ps.setLiteral("pToken", changeToken);
    client.update(ps.toString());
    return hasChangeToken(name, false, changeToken);
  }

  public boolean updateVersionStatus(
      String name,
      int version,
      String expectedStatus,
      String newStatus,
      String now,
      String changeToken) {
    ParameterizedSparqlString ps = new ParameterizedSparqlString();
    ps.setCommandText(
        PREFIXES
            + "DELETE { GRAPH "
            + INTERNAL_GRAPH
            + " { ?ver vm:status ?old ; vm:lastUpdateDate ?oldDate ; vm:lastChangeId ?oldToken . ?vocab vm:lastUpdateDate ?oldVocabDate . } } INSERT { GRAPH "
            + INTERNAL_GRAPH
            + " { ?ver vm:status ?pNew ; vm:lastUpdateDate ?pNow ; vm:lastChangeId ?pToken . ?vocab vm:lastUpdateDate ?pNow . } } WHERE { GRAPH "
            + INTERNAL_GRAPH
            + " { ?vocab a vm:Vocabulary ; vm:name ?pName ; vm:lastUpdateDate ?oldVocabDate . ?ver a vm:Version ; vm:name ?pName ; vm:version ?pVersion ; vm:status ?old ; vm:lastUpdateDate ?oldDate ; vm:lastChangeId ?oldToken . FILTER(STR(?old) = STR(?pExpected)) } }");
    ps.setLiteral("pName", name);
    ps.setLiteral("pVersion", version);
    ps.setLiteral("pExpected", expectedStatus);
    ps.setLiteral("pNew", newStatus);
    ps.setLiteral("pNow", now);
    ps.setLiteral("pToken", changeToken);
    client.update(ps.toString());
    return hasVersionChangeToken(name, version, changeToken);
  }

  public List<StoredRecords.VocabularyRecord> listVocabularies(
      String nameFilter,
      String statusFilter,
      String creationDatePrefix,
      String creationDateTime,
      String lastUpdatedPrefix,
      String lastUpdatedTime,
      String sort,
      int page,
      int pageSize) {
    StringBuilder where = new StringBuilder();
    where
        .append("GRAPH ")
        .append(INTERNAL_GRAPH)
        .append(
            " { ?v a vm:Vocabulary ; vm:name ?name ; vm:latestVersion ?latestVersion ; vm:status ?status ; vm:latestDescription ?description ; vm:createdBy ?createdBy ; vm:creationDate ?creationDate ; vm:lastUpdateDate ?lastUpdateDate . ");
    if (nameFilter != null) {
      where.append("FILTER(CONTAINS(LCASE(STR(?name)), LCASE(?pNameFilter))) ");
    }
    if (statusFilter != null) {
      where.append("FILTER(STR(?status) = ?pStatusFilter) ");
    }
    if (creationDatePrefix != null) {
      where.append("FILTER(STRSTARTS(STR(?creationDate), ?pCreationPrefix)) ");
    }
    if (creationDateTime != null) {
      where.append("FILTER(STR(?creationDate) = ?pCreationTime) ");
    }
    if (lastUpdatedPrefix != null) {
      where.append("FILTER(STRSTARTS(STR(?lastUpdateDate), ?pLastUpdatedPrefix)) ");
    }
    if (lastUpdatedTime != null) {
      where.append("FILTER(STR(?lastUpdateDate) = ?pLastUpdatedTime) ");
    }
    where.append("} ");
    String order = orderByVocabulary(sort);
    String query =
        PREFIXES
            + "SELECT ?name ?latestVersion ?status ?description ?createdBy ?creationDate ?lastUpdateDate WHERE { "
            + where
            + "} ORDER BY "
            + order
            + " LIMIT ?pLimit OFFSET ?pOffset";
    ParameterizedSparqlString ps = new ParameterizedSparqlString();
    ps.setCommandText(query);
    bindFilters(
        ps,
        nameFilter,
        statusFilter,
        creationDatePrefix,
        creationDateTime,
        lastUpdatedPrefix,
        lastUpdatedTime);
    ps.setLiteral("pLimit", pageSize);
    long offset = (long) (Math.max(page, 1) - 1) * pageSize;
    ps.setLiteral("pOffset", offset);
    List<StoredRecords.VocabularyRecord> out = new ArrayList<>();
    for (Row r : client.query(ps.toString())) {
      out.add(
          new StoredRecords.VocabularyRecord(
              r.get("name"),
              r.intValue("latestVersion", 0),
              r.get("status"),
              r.get("description"),
              r.get("createdBy"),
              r.get("creationDate"),
              r.get("lastUpdateDate")));
    }
    return out;
  }

  public long countVocabularies(
      String nameFilter,
      String statusFilter,
      String creationDatePrefix,
      String creationDateTime,
      String lastUpdatedPrefix,
      String lastUpdatedTime) {
    StringBuilder where = new StringBuilder();
    where
        .append("GRAPH ")
        .append(INTERNAL_GRAPH)
        .append(
            " { ?v a vm:Vocabulary ; vm:name ?name ; vm:status ?status ; vm:creationDate ?creationDate ; vm:lastUpdateDate ?lastUpdateDate . ");
    if (nameFilter != null) {
      where.append("FILTER(CONTAINS(LCASE(STR(?name)), LCASE(?pNameFilter))) ");
    }
    if (statusFilter != null) {
      where.append("FILTER(STR(?status) = ?pStatusFilter) ");
    }
    if (creationDatePrefix != null) {
      where.append("FILTER(STRSTARTS(STR(?creationDate), ?pCreationPrefix)) ");
    }
    if (creationDateTime != null) {
      where.append("FILTER(STR(?creationDate) = ?pCreationTime) ");
    }
    if (lastUpdatedPrefix != null) {
      where.append("FILTER(STRSTARTS(STR(?lastUpdateDate), ?pLastUpdatedPrefix)) ");
    }
    if (lastUpdatedTime != null) {
      where.append("FILTER(STR(?lastUpdateDate) = ?pLastUpdatedTime) ");
    }
    where.append("} ");
    String query = PREFIXES + "SELECT (COUNT(?v) AS ?total) WHERE { " + where + "} LIMIT 1";
    ParameterizedSparqlString ps = new ParameterizedSparqlString();
    ps.setCommandText(query);
    bindFilters(
        ps,
        nameFilter,
        statusFilter,
        creationDatePrefix,
        creationDateTime,
        lastUpdatedPrefix,
        lastUpdatedTime);
    List<Row> rows = client.query(ps.toString());
    return rows.isEmpty() ? 0L : Long.parseLong(rows.get(0).get("total"));
  }

  private void bindFilters(
      ParameterizedSparqlString ps,
      String nameFilter,
      String statusFilter,
      String creationPrefix,
      String creationTime,
      String lastUpdatedPrefix,
      String lastUpdatedTime) {
    if (nameFilter != null) {
      ps.setLiteral("pNameFilter", nameFilter);
    }
    if (statusFilter != null) {
      ps.setLiteral("pStatusFilter", statusFilter);
    }
    if (creationPrefix != null) {
      ps.setLiteral("pCreationPrefix", creationPrefix);
    }
    if (creationTime != null) {
      ps.setLiteral("pCreationTime", creationTime);
    }
    if (lastUpdatedPrefix != null) {
      ps.setLiteral("pLastUpdatedPrefix", lastUpdatedPrefix);
    }
    if (lastUpdatedTime != null) {
      ps.setLiteral("pLastUpdatedTime", lastUpdatedTime);
    }
  }

  private String orderByVocabulary(String sort) {
    return switch (sort == null ? "name" : sort) {
      case "name" -> "ASC(STR(?name)) ASC(STR(?name))";
      case "-name" -> "DESC(STR(?name)) ASC(STR(?name))";
      case "status" -> "ASC(STR(?status)) ASC(STR(?name))";
      case "-status" -> "DESC(STR(?status)) ASC(STR(?name))";
      case "creationDate" -> "ASC(STR(?creationDate)) ASC(STR(?name))";
      case "-creationDate" -> "DESC(STR(?creationDate)) ASC(STR(?name))";
      case "lastUpdated" -> "ASC(STR(?lastUpdateDate)) ASC(STR(?name))";
      case "-lastUpdated" -> "DESC(STR(?lastUpdateDate)) ASC(STR(?name))";
      default -> "ASC(STR(?name)) ASC(STR(?name))";
    };
  }

  public List<StoredRecords.VersionRecord> listVersions(
      String name, String sort, int page, int pageSize) {
    String order =
        switch (sort == null ? "version" : sort) {
          case "name" -> "DESC(?version)";
          case "-name" -> "DESC(?version)";
          case "status" -> "ASC(STR(?status)) DESC(?version)";
          case "-status" -> "DESC(STR(?status)) DESC(?version)";
          case "creationDate" -> "ASC(STR(?creationDate)) DESC(?version)";
          case "-creationDate" -> "DESC(STR(?creationDate)) DESC(?version)";
          default -> "DESC(?version)";
        };
    ParameterizedSparqlString ps = new ParameterizedSparqlString();
    ps.setCommandText(
        PREFIXES
            + "SELECT ?name ?version ?description ?changelog ?status ?createdBy ?creationDate ?lastUpdateDate ?sha WHERE { GRAPH "
            + INTERNAL_GRAPH
            + " { ?x a vm:Version ; vm:name ?pName ; vm:version ?version ; vm:description ?description ; vm:changelog ?changelog ; vm:status ?status ; vm:createdBy ?createdBy ; vm:creationDate ?creationDate ; vm:lastUpdateDate ?lastUpdateDate ; vm:contentSha256 ?sha . BIND(?pName AS ?name) } } ORDER BY "
            + order
            + " LIMIT ?pLimit OFFSET ?pOffset");
    ps.setLiteral("pName", name);
    ps.setLiteral("pLimit", pageSize);
    ps.setLiteral("pOffset", (long) (Math.max(page, 1) - 1) * pageSize);
    List<StoredRecords.VersionRecord> out = new ArrayList<>();
    for (Row r : client.query(ps.toString())) {
      out.add(
          new StoredRecords.VersionRecord(
              r.get("name"),
              r.intValue("version", 0),
              r.get("description"),
              r.get("changelog"),
              r.get("status"),
              r.get("createdBy"),
              r.get("creationDate"),
              r.get("lastUpdateDate"),
              r.get("sha")));
    }
    return out;
  }

  public long countVersions(String name) {
    ParameterizedSparqlString ps = new ParameterizedSparqlString();
    ps.setCommandText(
        PREFIXES
            + "SELECT (COUNT(?x) AS ?total) WHERE { GRAPH "
            + INTERNAL_GRAPH
            + " { ?x a vm:Version ; vm:name ?pName . } } LIMIT 1");
    ps.setLiteral("pName", name);
    List<Row> rows = client.query(ps.toString());
    return rows.isEmpty() ? 0L : Long.parseLong(rows.get(0).get("total"));
  }

  public Optional<byte[]> readInternalContent(String name, int version) {
    return readContent(CONTENT_GRAPH, name, version);
  }

  public Optional<byte[]> readExternalContent(String name) {
    return readContent(EXTERNAL_CONTENT_GRAPH, name, null);
  }

  private Optional<byte[]> readContent(String graph, String name, Integer version) {
    ParameterizedSparqlString ps = new ParameterizedSparqlString();
    String versionClause = version == null ? "" : " ; vm:version ?pVersion";
    ps.setCommandText(
        PREFIXES
            + "SELECT ?index ?data WHERE { GRAPH "
            + graph
            + " { ?c a vm:Content ; vm:name ?pName"
            + versionClause
            + " ; vm:chunk ?chunk . ?chunk vm:index ?index ; vm:data ?data . } } ORDER BY ?index LIMIT 100");
    ps.setLiteral("pName", name);
    if (version != null) {
      ps.setLiteral("pVersion", version);
    }
    List<Row> rows = client.query(ps.toString());
    if (rows.isEmpty()) {
      return Optional.empty();
    }
    rows.sort(Comparator.comparingInt(r -> r.intValue("index", 0)));
    StringBuilder b64 = new StringBuilder();
    for (Row r : rows) {
      b64.append(r.get("data"));
    }
    return Optional.of(Base64.getDecoder().decode(b64.toString()));
  }

  public boolean insertExternal(
      StoredRecords.ExternalRecord record,
      List<String> normalizedKeys,
      byte[] content,
      String changeToken) {
    String aliasJson = objectMapper.writeValueAsString(record.aliasUris());
    StringBuilder sb = new StringBuilder(PREFIXES);
    sb.append("INSERT { GRAPH ")
        .append(EXTERNAL_GRAPH)
        .append(
            " { ?e a vm:ExternalVocabulary ; vm:name ?pName ; vm:namespaceUri ?pNamespace ; vm:aliasUrisJson ?pAliases ; vm:createdBy ?pCreator ; vm:creationDate ?pCreation ; vm:lastChangeId ?pToken . ");
    if (record.sourceUri() != null) {
      sb.append("?e vm:sourceUri ?pSource . ");
    }
    if (record.description() != null) {
      sb.append("?e vm:description ?pDescription . ");
    }
    for (int i = 0; i < normalizedKeys.size(); i++) {
      sb.append("?e vm:normalizedKey ?k").append(i).append(" . ");
    }
    sb.append("} GRAPH ").append(EXTERNAL_CONTENT_GRAPH).append(" { ");
    List<String> chunks = chunks(content);
    for (int i = 0; i < chunks.size(); i++) {
      sb.append("?content a vm:Content ; vm:name ?pName ; vm:chunk ?chunk")
          .append(i)
          .append(" . ?chunk")
          .append(i)
          .append(" a vm:ContentChunk ; vm:index ")
          .append(i)
          .append(" ; vm:data ?c")
          .append(i)
          .append(" . ");
    }
    sb.append("} } WHERE { BIND(IRI(?pExternalIri) AS ?e) BIND(IRI(?pContentIri) AS ?content) ");
    for (int i = 0; i < chunks.size(); i++) {
      sb.append("BIND(IRI(?pChunkIri").append(i).append(") AS ?chunk").append(i).append(") ");
    }
    sb.append("FILTER NOT EXISTS { GRAPH ")
        .append(EXTERNAL_GRAPH)
        .append(
            " { ?other a vm:ExternalVocabulary ; vm:name ?otherName . FILTER(LCASE(STR(?otherName)) = LCASE(?pName)) } } ");
    if (!normalizedKeys.isEmpty()) {
      sb.append("FILTER NOT EXISTS { GRAPH ")
          .append(EXTERNAL_GRAPH)
          .append(
              " { ?other2 a vm:ExternalVocabulary ; vm:normalizedKey ?otherKey . FILTER(?otherKey IN (");
      for (int i = 0; i < normalizedKeys.size(); i++) {
        if (i > 0) {
          sb.append(", ");
        }
        sb.append("?k").append(i);
      }
      sb.append(")) } } ");
    }
    sb.append("}");
    ParameterizedSparqlString ps = new ParameterizedSparqlString();
    ps.setCommandText(sb.toString());
    ps.setLiteral("pName", record.name());
    ps.setIri("pExternalIri", "urn:vocab:manager:external:" + record.name());
    ps.setIri("pContentIri", "urn:vocab:manager:external-content:" + record.name());
    ps.setLiteral("pNamespace", record.namespaceUri());
    ps.setLiteral("pAliases", aliasJson);
    ps.setLiteral("pCreator", record.createdBy());
    ps.setLiteral("pCreation", record.creationDate());
    ps.setLiteral("pToken", changeToken);
    if (record.sourceUri() != null) {
      ps.setLiteral("pSource", record.sourceUri());
    }
    if (record.description() != null) {
      ps.setLiteral("pDescription", record.description());
    }
    for (int i = 0; i < normalizedKeys.size(); i++) {
      ps.setLiteral("k" + i, normalizedKeys.get(i));
    }
    for (int i = 0; i < chunks.size(); i++) {
      ps.setIri("pChunkIri" + i, "urn:vocab:manager:external-chunk:" + record.name() + ":" + i);
      ps.setLiteral("c" + i, chunks.get(i));
    }
    client.update(ps.toString());
    return hasChangeToken(record.name(), true, changeToken);
  }

  public boolean externalNameExists(String name) {
    ParameterizedSparqlString ps = new ParameterizedSparqlString();
    ps.setCommandText(
        PREFIXES
            + "SELECT ?n WHERE { GRAPH "
            + EXTERNAL_GRAPH
            + " { ?e a vm:ExternalVocabulary ; vm:name ?n . } FILTER(LCASE(STR(?n)) = LCASE(?pName)) } LIMIT 1");
    ps.setLiteral("pName", name);
    return !client.query(ps.toString()).isEmpty();
  }

  public boolean externalNormalizedKeyExists(String key) {
    ParameterizedSparqlString ps = new ParameterizedSparqlString();
    ps.setCommandText(
        PREFIXES
            + "SELECT ?e WHERE { GRAPH "
            + EXTERNAL_GRAPH
            + " { ?e a vm:ExternalVocabulary ; vm:normalizedKey ?pKey . } } LIMIT 1");
    ps.setLiteral("pKey", key);
    return !client.query(ps.toString()).isEmpty();
  }

  public Optional<StoredRecords.ExternalRecord> findExternalByName(String name) {
    ParameterizedSparqlString ps = new ParameterizedSparqlString();
    ps.setCommandText(
        PREFIXES
            + "SELECT ?name ?namespaceUri ?aliasUrisJson ?sourceUri ?description ?createdBy ?creationDate WHERE { GRAPH "
            + EXTERNAL_GRAPH
            + " { ?e a vm:ExternalVocabulary ; vm:name ?pName ; vm:namespaceUri ?namespaceUri ; vm:aliasUrisJson ?aliasUrisJson ; vm:createdBy ?createdBy ; vm:creationDate ?creationDate . OPTIONAL { ?e vm:sourceUri ?sourceUri } OPTIONAL { ?e vm:description ?description } BIND(?pName AS ?name) } } LIMIT 1");
    ps.setLiteral("pName", name);
    List<Row> rows = client.query(ps.toString());
    if (rows.isEmpty()) {
      return Optional.empty();
    }
    Row r = rows.get(0);
    return Optional.of(parseExternalRow(r));
  }

  public Optional<String> findExternalNameByNormalizedKey(String key) {
    ParameterizedSparqlString ps = new ParameterizedSparqlString();
    ps.setCommandText(
        PREFIXES
            + "SELECT ?name WHERE { GRAPH "
            + EXTERNAL_GRAPH
            + " { ?e a vm:ExternalVocabulary ; vm:name ?name ; vm:normalizedKey ?pKey . } } LIMIT 1");
    ps.setLiteral("pKey", key);
    List<Row> rows = client.query(ps.toString());
    return rows.isEmpty() ? Optional.empty() : Optional.ofNullable(rows.get(0).get("name"));
  }

  public boolean deleteExternal(String name) {
    ParameterizedSparqlString ps = new ParameterizedSparqlString();
    ps.setCommandText(
        PREFIXES
            + "DELETE { GRAPH "
            + EXTERNAL_GRAPH
            + " { ?e ?p ?o . } GRAPH "
            + EXTERNAL_CONTENT_GRAPH
            + " { ?c ?cp ?co . ?chunk ?hp ?ho . } } WHERE { GRAPH "
            + EXTERNAL_GRAPH
            + " { ?e a vm:ExternalVocabulary ; vm:name ?pName . ?e ?p ?o . } OPTIONAL { GRAPH "
            + EXTERNAL_CONTENT_GRAPH
            + " { ?c a vm:Content ; vm:name ?pName ; vm:chunk ?chunk . ?c ?cp ?co . ?chunk ?hp ?ho . } } }");
    ps.setLiteral("pName", name);
    client.update(ps.toString());
    return findExternalByName(name).isEmpty();
  }

  public List<StoredRecords.ExternalRecord> listExternal(int page, int pageSize) {
    ParameterizedSparqlString ps = new ParameterizedSparqlString();
    ps.setCommandText(
        PREFIXES
            + "SELECT ?name ?namespaceUri ?aliasUrisJson ?sourceUri ?description ?createdBy ?creationDate WHERE { GRAPH "
            + EXTERNAL_GRAPH
            + " { ?e a vm:ExternalVocabulary ; vm:name ?name ; vm:namespaceUri ?namespaceUri ; vm:aliasUrisJson ?aliasUrisJson ; vm:createdBy ?createdBy ; vm:creationDate ?creationDate . OPTIONAL { ?e vm:sourceUri ?sourceUri } OPTIONAL { ?e vm:description ?description } } } ORDER BY ASC(STR(?name)) LIMIT ?pLimit OFFSET ?pOffset");
    ps.setLiteral("pLimit", pageSize);
    ps.setLiteral("pOffset", (long) (Math.max(page, 1) - 1) * pageSize);
    List<StoredRecords.ExternalRecord> out = new ArrayList<>();
    for (Row r : client.query(ps.toString())) {
      out.add(parseExternalRow(r));
    }
    return out;
  }

  private StoredRecords.ExternalRecord parseExternalRow(Row r) {
    List<String> aliases;
    String json = r.get("aliasUrisJson");
    if (json == null || json.isBlank()) {
      aliases = List.of();
    } else {
      aliases = objectMapper.readValue(json, new TypeReference<List<String>>() {});
    }
    return new StoredRecords.ExternalRecord(
        r.get("name"),
        r.get("namespaceUri"),
        List.copyOf(aliases),
        r.get("sourceUri"),
        r.get("description"),
        r.get("createdBy"),
        r.get("creationDate"));
  }

  public long countExternal() {
    List<Row> rows =
        client.query(
            PREFIXES
                + "SELECT (COUNT(?e) AS ?total) WHERE { GRAPH "
                + EXTERNAL_GRAPH
                + " { ?e a vm:ExternalVocabulary . } } LIMIT 1");
    return rows.isEmpty() ? 0L : Long.parseLong(rows.get(0).get("total"));
  }

  public ReferenceData lookupReferences(
      List<String> internalNames,
      List<Map.Entry<String, Integer>> explicitVersions,
      List<String> externalKeys) {
    List<Map<String, String>> vocabMaps = new ArrayList<>();
    List<Map<String, String>> versionMaps = new ArrayList<>();
    Set<String> externalFound = new LinkedHashSet<>();
    if (internalNames.isEmpty() && explicitVersions.isEmpty() && externalKeys.isEmpty()) {
      return new ReferenceData(Map.of(), Map.of(), Set.of());
    }
    List<String> branches = new ArrayList<>();
    if (!internalNames.isEmpty()) {
      branches.add(
          "{ VALUES (?pName) { ?pNames } GRAPH "
              + INTERNAL_GRAPH
              + " { ?v a vm:Vocabulary ; vm:name ?pName ; vm:latestVersion ?latestVersion ; vm:status ?vocabStatus . OPTIONAL { GRAPH "
              + INTERNAL_GRAPH
              + " { ?lv a vm:Version ; vm:name ?pName ; vm:version ?latestVersion ; vm:status ?latestVersionStatus . } } OPTIONAL { SELECT ?pName (MAX(?av) AS ?latestActive) WHERE { GRAPH "
              + INTERNAL_GRAPH
              + " { ?avv a vm:Version ; vm:name ?pName ; vm:version ?av ; vm:status \"ACTIVE\" . } } GROUP BY ?pName } BIND(\"vocab\" AS ?kind) } }");
    }
    if (!explicitVersions.isEmpty()) {
      branches.add(
          "{ VALUES (?pName ?pVersion) { ?pPairs } GRAPH "
              + INTERNAL_GRAPH
              + " { ?v a vm:Vocabulary ; vm:name ?pName ; vm:latestVersion ?latestVersion ; vm:status ?vocabStatus . ?ver a vm:Version ; vm:name ?pName ; vm:version ?pVersion ; vm:status ?versionStatus . OPTIONAL { SELECT ?pName (MAX(?av) AS ?latestActive) WHERE { GRAPH "
              + INTERNAL_GRAPH
              + " { ?avv a vm:Version ; vm:name ?pName ; vm:version ?av ; vm:status \"ACTIVE\" . } } GROUP BY ?pName } BIND(\"version\" AS ?kind) } }");
    }
    if (!externalKeys.isEmpty()) {
      branches.add(
          "{ VALUES (?pKey) { ?pKeys } GRAPH "
              + EXTERNAL_GRAPH
              + " { ?e a vm:ExternalVocabulary ; vm:normalizedKey ?pKey . } BIND(\"external\" AS ?kind) }");
    }
    String query =
        PREFIXES
            + "SELECT ?kind ?pName ?pVersion ?versionStatus ?vocabStatus ?latestVersion ?latestVersionStatus ?latestActive ?pKey WHERE { "
            + String.join(" UNION ", branches)
            + " } LIMIT 1001";
    ParameterizedSparqlString ps = new ParameterizedSparqlString();
    ps.setCommandText(query);
    if (!internalNames.isEmpty()) {
      List<RDFNode> vals = new ArrayList<>();
      for (String name : internalNames) {
        vals.add(ResourceFactory.createPlainLiteral(name));
      }
      ps.setValues("pNames", vals);
    }
    if (!explicitVersions.isEmpty()) {
      java.util.Collection<List<? extends RDFNode>> rows = new ArrayList<>();
      for (Map.Entry<String, Integer> e : explicitVersions) {
        rows.add(
            List.of(
                ResourceFactory.createPlainLiteral(e.getKey()),
                ResourceFactory.createTypedLiteral(
                    String.valueOf(e.getValue()), XSDDatatype.XSDinteger)));
      }
      ps.setRowValues("pPairs", rows);
    }
    if (!externalKeys.isEmpty()) {
      List<RDFNode> vals = new ArrayList<>();
      for (String key : externalKeys) {
        vals.add(ResourceFactory.createPlainLiteral(key));
      }
      ps.setValues("pKeys", vals);
    }
    List<Row> rows = client.query(ps.toString());
    Map<String, ReferenceData.VocabInfo> vocabularies = new HashMap<>();
    Map<String, Map<Integer, ReferenceData.VersionInfo>> versions = new HashMap<>();
    for (Row r : rows) {
      String kind = r.get("kind");
      if ("vocab".equals(kind)) {
        String name = r.get("pName");
        int latest = r.intValue("latestVersion", 0);
        Integer active = r.integer("latestActive");
        vocabularies.put(
            name,
            new ReferenceData.VocabInfo(
                name, latest, r.get("vocabStatus"), r.get("latestVersionStatus"), active));
      } else if ("version".equals(kind)) {
        String name = r.get("pName");
        int ver = r.intValue("pVersion", 0);
        ReferenceData.VersionInfo vi =
            new ReferenceData.VersionInfo(
                name,
                ver,
                r.get("versionStatus"),
                r.get("vocabStatus"),
                r.intValue("latestVersion", 0),
                r.integer("latestActive"));
        versions.computeIfAbsent(name, k -> new HashMap<>()).put(ver, vi);
        vocabularies.putIfAbsent(
            name,
            new ReferenceData.VocabInfo(
                name, vi.latestVersion(), vi.vocabularyStatus(), null, vi.latestActiveVersion()));
      } else if ("external".equals(kind)) {
        externalFound.add(r.get("pKey"));
      }
    }
    return new ReferenceData(vocabularies, versions, externalFound);
  }

  public List<Row> searchInternal(List<String> names, List<Map.Entry<String, Integer>> versions) {
    List<String> branches = new ArrayList<>();
    if (!names.isEmpty()) {
      branches.add(
          "{ VALUES (?pName) { ?pNames } GRAPH "
              + INTERNAL_GRAPH
              + " { ?v a vm:Vocabulary ; vm:name ?pName ; vm:latestVersion ?version ; vm:status ?status . BIND(\"latest\" AS ?kind) BIND(?pName AS ?name) } }");
    }
    if (!versions.isEmpty()) {
      branches.add(
          "{ VALUES (?pName ?pVersion) { ?pPairs } GRAPH "
              + INTERNAL_GRAPH
              + " { ?ver a vm:Version ; vm:name ?pName ; vm:version ?pVersion ; vm:status ?status . BIND(\"version\" AS ?kind) BIND(?pName AS ?name) BIND(?pVersion AS ?version) } }");
    }
    if (branches.isEmpty()) {
      return List.of();
    }
    String query =
        PREFIXES
            + "SELECT ?kind ?name ?version ?status WHERE { "
            + String.join(" UNION ", branches)
            + " } LIMIT 100";
    ParameterizedSparqlString ps = new ParameterizedSparqlString();
    ps.setCommandText(query);
    if (!names.isEmpty()) {
      List<RDFNode> vals = new ArrayList<>();
      for (String name : names) {
        vals.add(ResourceFactory.createPlainLiteral(name));
      }
      ps.setValues("pNames", vals);
    }
    if (!versions.isEmpty()) {
      java.util.Collection<List<? extends RDFNode>> rows = new ArrayList<>();
      for (Map.Entry<String, Integer> e : versions) {
        rows.add(
            List.of(
                ResourceFactory.createPlainLiteral(e.getKey()),
                ResourceFactory.createTypedLiteral(
                    String.valueOf(e.getValue()), XSDDatatype.XSDinteger)));
      }
      ps.setRowValues("pPairs", rows);
    }
    return client.query(ps.toString());
  }

  public List<Row> searchExternal(List<String> keys) {
    if (keys.isEmpty()) {
      return List.of();
    }
    ParameterizedSparqlString ps = new ParameterizedSparqlString();
    ps.setCommandText(
        PREFIXES
            + "SELECT ?pKey ?name ?namespaceUri ?aliasUrisJson ?sourceUri ?description ?createdBy ?creationDate WHERE { VALUES (?pKey) { ?pKeys } GRAPH "
            + EXTERNAL_GRAPH
            + " { ?e a vm:ExternalVocabulary ; vm:name ?name ; vm:namespaceUri ?namespaceUri ; vm:aliasUrisJson ?aliasUrisJson ; vm:createdBy ?createdBy ; vm:creationDate ?creationDate ; vm:normalizedKey ?pKey . OPTIONAL { ?e vm:sourceUri ?sourceUri } OPTIONAL { ?e vm:description ?description } } } LIMIT 100");
    List<RDFNode> vals = new ArrayList<>();
    for (String key : keys) {
      vals.add(ResourceFactory.createPlainLiteral(key));
    }
    ps.setValues("pKeys", vals);
    return client.query(ps.toString());
  }

  private static List<String> chunks(byte[] content) {
    String b64 = Base64.getEncoder().encodeToString(content);
    List<String> out = new ArrayList<>();
    for (int i = 0; i < b64.length(); i += CHUNK_CHARS) {
      out.add(b64.substring(i, Math.min(b64.length(), i + CHUNK_CHARS)));
    }
    if (out.isEmpty()) {
      out.add("");
    }
    return out;
  }
}
