package eu.europa.ec.simpl.vocabularymanager.store;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.jena.query.ParameterizedSparqlString;
import org.springframework.stereotype.Repository;

@Repository
public class ReferenceRepository {
    private final StoreClient store;

    public ReferenceRepository(StoreClient store) {
        this.store = store;
    }

    public record InternalKey(String name, Integer version) {}

    public record InternalRefInfo(
            boolean exists,
            String vocabStatus,
            Integer latestVersion,
            String latestVersionStatus,
            String requestedVersionStatus,
            Integer latestActiveVersion) {}

    public record LookupRequest(List<InternalKey> internalRefs, List<String> externalKeys) {}

    public record LookupResult(Map<InternalKey, InternalRefInfo> internal, Set<String> externalRegistered) {}

    public LookupResult lookup(LookupRequest request) {
        Map<InternalKey, InternalRefInfo> internalResult = new LinkedHashMap<>();
        Set<String> externalResult = new LinkedHashSet<>();
        if (request.internalRefs().isEmpty() && request.externalKeys().isEmpty()) {
            return new LookupResult(internalResult, externalResult);
        }
        ParameterizedSparqlString pss = new ParameterizedSparqlString();
        List<String> branches = new ArrayList<>();
        List<InternalKey> latestRefs = new ArrayList<>();
        List<InternalKey> versionRefs = new ArrayList<>();
        for (InternalKey key : request.internalRefs()) {
            if (key.version() == null) latestRefs.add(key);
            else versionRefs.add(key);
        }
        if (!latestRefs.isEmpty()) {
            StringBuilder values = new StringBuilder();
            for (int i = 0; i < latestRefs.size(); i++) {
                values.append("?pName").append(i).append(" ");
                pss.setLiteral("pName" + i, latestRefs.get(i).name());
            }
            branches.add("  {\n"
                    + "    VALUES ?refName { "
                    + values
                    + "}\n"
                    + "    OPTIONAL {\n"
                    + "      GRAPH <"
                    + RdfNames.GRAPH_INTERNAL
                    + "> {\n"
                    + "        ?vocab a vm:InternalVocabulary ; vm:name ?refName ; vm:status ?vocabStatus ; vm:latestVersion ?latestVersion .\n"
                    + "        ?latestVer a vm:InternalVocabularyVersion ; vm:vocabularyName ?refName ; vm:version ?latestVersion ; vm:status ?latestVersionStatus .\n"
                    + "      }\n"
                    + "    }\n"
                    + "    BIND(\"internal\" AS ?kind)\n"
                    + "  }");
        }
        if (!versionRefs.isEmpty()) {
            StringBuilder values = new StringBuilder();
            for (int i = 0; i < versionRefs.size(); i++) {
                values.append("(?pName").append(i).append(" ?pVer").append(i).append(") ");
                pss.setLiteral("pName" + i, versionRefs.get(i).name());
                pss.setLiteral("pVer" + i, versionRefs.get(i).version());
            }
            branches.add("  {\n"
                    + "    VALUES (?refName ?reqVersion) { "
                    + values
                    + "}\n"
                    + "    OPTIONAL {\n"
                    + "      GRAPH <"
                    + RdfNames.GRAPH_INTERNAL
                    + "> {\n"
                    + "        ?vocab a vm:InternalVocabulary ; vm:name ?refName ; vm:status ?vocabStatus ; vm:latestVersion ?latestVersion .\n"
                    + "        ?latestVer a vm:InternalVocabularyVersion ; vm:vocabularyName ?refName ; vm:version ?latestVersion ; vm:status ?latestVersionStatus .\n"
                    + "        ?req a vm:InternalVocabularyVersion ; vm:vocabularyName ?refName ; vm:version ?reqVersion ; vm:status ?versionStatus .\n"
                    + "      }\n"
                    + "    }\n"
                    + "    BIND(\"internal\" AS ?kind)\n"
                    + "  }");
        }
        if (!request.externalKeys().isEmpty()) {
            StringBuilder values = new StringBuilder();
            int index = 0;
            for (String key : request.externalKeys()) {
                values.append("?pExt").append(index).append(" ");
                pss.setLiteral("pExt" + index, key);
                index++;
            }
            branches.add("  {\n"
                    + "    VALUES ?extKey { "
                    + values
                    + "}\n"
                    + "    GRAPH <"
                    + RdfNames.GRAPH_EXTERNAL
                    + "> {\n"
                    + "      ?e a vm:ExternalVocabulary .\n"
                    + "      { ?e vm:namespaceKey ?extKey } UNION { ?e vm:aliasKey ?extKey }\n"
                    + "    }\n"
                    + "    BIND(\"external\" AS ?kind)\n"
                    + "  }");
        }
        StringBuilder query = new StringBuilder();
        query.append(RdfNames.PREFIXES);
        query.append(
                "SELECT ?kind ?refName ?reqVersion ?vocabStatus ?latestVersion ?latestVersionStatus ?versionStatus ?latestActive ?extKey WHERE {\n");
        query.append("  {\n    ");
        query.append(String.join("\n  } UNION {\n", branches));
        query.append("\n  }\n");
        if (!request.internalRefs().isEmpty()) {
            query.append("  OPTIONAL {\n"
                    + "    SELECT ?refName (MAX(?av) AS ?latestActive) WHERE {\n"
                    + "      GRAPH <"
                    + RdfNames.GRAPH_INTERNAL
                    + "> { ?v2 a vm:InternalVocabularyVersion ; vm:vocabularyName ?refName ; vm:status \"ACTIVE\" ; vm:version ?av . }\n"
                    + "    } GROUP BY ?refName\n"
                    + "  }\n");
        }
        query.append("} LIMIT 5000");
        pss.setCommandText(query.toString());
        for (SparqlRow row : store.select(pss.toString())) {
            String kind = row.str("kind");
            if ("internal".equals(kind)) {
                String name = row.str("refName");
                Integer reqVersion = row.integer("reqVersion");
                InternalKey key = new InternalKey(name, reqVersion);
                boolean exists = row.has("vocabStatus");
                InternalRefInfo info = new InternalRefInfo(
                        exists,
                        row.str("vocabStatus"),
                        row.integer("latestVersion"),
                        row.str("latestVersionStatus"),
                        row.str("versionStatus"),
                        row.integer("latestActive"));
                internalResult.putIfAbsent(key, info);
            } else if ("external".equals(kind)) {
                String extKey = row.str("extKey");
                if (extKey != null) externalResult.add(extKey);
            }
        }
        return new LookupResult(internalResult, externalResult);
    }
}
