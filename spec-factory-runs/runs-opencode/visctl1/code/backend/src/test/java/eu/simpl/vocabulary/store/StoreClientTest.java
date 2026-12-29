package eu.simpl.vocabulary.store;

import eu.simpl.vocabulary.store.Rows.ExternalRow;
import eu.simpl.vocabulary.store.Rows.NameVersion;
import eu.simpl.vocabulary.store.Rows.Page;
import eu.simpl.vocabulary.store.Rows.ReferenceData;
import eu.simpl.vocabulary.store.Rows.VocabRef;
import eu.simpl.vocabulary.store.Rows.VersionRow;
import eu.simpl.vocabulary.store.Rows.VocabularyRow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the SPARQL that StoreClient generates, captured by a fake StoreGateway.
 * ParameterizedSparqlString renders params inline: strings as escaped literals,
 * ints as bare integers, instants as "..."^^<...#dateTime>, IRIs as <...>.
 */
class StoreClientTest {

    private static final Duration READ_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration UPDATE_TIMEOUT = Duration.ofSeconds(45);
    private static final Duration HEALTH_TIMEOUT = Duration.ofSeconds(2);
    private static final String INTERNAL = "<" + Sparql.GRAPH_INTERNAL + ">";
    private static final String EXTERNAL = "<" + Sparql.GRAPH_EXTERNAL + ">";
    private static final String XSD_DATETIME = "^^<http://www.w3.org/2001/XMLSchema#dateTime>";
    private static final Instant NOW = Instant.parse("2024-05-05T10:15:30Z");
    private static final String NOW_LITERAL = "\"2024-05-05T10:15:30Z\"" + XSD_DATETIME;

    private FakeGateway gateway;
    private StoreClient client;

    @BeforeEach
    void setUp() {
        gateway = new FakeGateway();
        client = new StoreClient(gateway);
    }

    // ---------------------------------------------------------------- fake gateway and row builders

    private static final class FakeGateway implements StoreGateway {
        final List<String> queries = new ArrayList<>();
        final List<String> updates = new ArrayList<>();
        final List<String> asks = new ArrayList<>();
        final List<String> postedGraphs = new ArrayList<>();
        final List<String> postedTurtle = new ArrayList<>();
        final List<Duration> queryTimeouts = new ArrayList<>();
        final List<Duration> updateTimeouts = new ArrayList<>();
        final List<Duration> askTimeouts = new ArrayList<>();
        final List<Duration> postGraphTimeouts = new ArrayList<>();
        final Deque<List<Row>> queryResults = new ArrayDeque<>();
        boolean askResult = true;
        RuntimeException askError;
        RuntimeException postGraphError;

        void onQuery(List<Row> rows) {
            queryResults.add(rows);
        }

        @Override
        public List<Row> query(String sparql, Duration timeout) {
            queries.add(sparql);
            queryTimeouts.add(timeout);
            List<Row> result = queryResults.poll();
            return result != null ? result : List.of();
        }

        @Override
        public boolean ask(String sparql, Duration timeout) {
            asks.add(sparql);
            askTimeouts.add(timeout);
            if (askError != null) {
                throw askError;
            }
            return askResult;
        }

        @Override
        public void update(String sparql, Duration timeout) {
            updates.add(sparql);
            updateTimeouts.add(timeout);
        }

        @Override
        public void postGraph(String graphIri, String turtle, Duration timeout) {
            if (postGraphError != null) {
                throw postGraphError;
            }
            postedGraphs.add(graphIri);
            postedTurtle.add(turtle);
            postGraphTimeouts.add(timeout);
        }
    }

    private static Row row(Map<String, String> values, String... iriVars) {
        return new Row(values, new HashSet<>(Arrays.asList(iriVars)));
    }

    private static Map<String, String> vocabValues() {
        Map<String, String> v = new HashMap<>();
        v.put("iri", "http://x/v");
        v.put("name", "n");
        v.put("status", "ACTIVE");
        v.put("createdBy", "me");
        v.put("created", "2024-01-01T00:00:00Z");
        v.put("updated", "2024-01-02T03:04:05Z");
        v.put("latestVersion", "3");
        v.put("latestVersionIri", "http://x/v/versions/3");
        v.put("latestDescription", "d");
        v.put("lastRequestId", "req-1");
        return v;
    }

    private static Row vocabRow() {
        return row(vocabValues(), "iri", "latestVersionIri");
    }

    private static Map<String, String> versionValues() {
        Map<String, String> v = new HashMap<>();
        v.put("iri", "http://x/v/versions/2");
        v.put("name", "n");
        v.put("version", "2");
        v.put("description", "d");
        v.put("changelog", "c");
        v.put("status", "ACTIVE");
        v.put("createdBy", "me");
        v.put("created", "2024-01-01T00:00:00Z");
        v.put("updated", "2024-01-02T03:04:05Z");
        v.put("contentSha256", "sha");
        v.put("requestId", "req-2");
        return v;
    }

    private static Map<String, String> externalValues(String iri, String name, String ns) {
        Map<String, String> v = new HashMap<>();
        v.put("iri", iri);
        v.put("name", name);
        v.put("ns", ns);
        v.put("createdBy", "me");
        v.put("created", "2024-01-01T00:00:00Z");
        return v;
    }

    private static StoreClient.VocabFilter filter(String sort) {
        return new StoreClient.VocabFilter(null, null, null, null, null, null, null, null, sort);
    }

    // ---------------------------------------------------------------- vocabulary reads

    @Test
    void findVocabularyReturnsEmptyWhenTheStoreHasNoRows() {
        Optional<VocabularyRow> result = client.findVocabulary("n");

        assertTrue(result.isEmpty());
        assertEquals(1, gateway.queries.size());
        String q = gateway.queries.get(0);
        assertTrue(q.startsWith("PREFIX vm: <" + Sparql.NS + ">\n"
                + "PREFIX xsd: <http://www.w3.org/2001/XMLSchema#>\n"), q);
        assertTrue(q.contains("GRAPH " + INTERNAL), q);
        assertTrue(q.contains("FILTER(?name = \"n\")"), q);
        assertTrue(q.contains("LIMIT 2"), q);
        assertEquals(List.of(READ_TIMEOUT), gateway.queryTimeouts);
    }

    @Test
    void findVocabularyMapsTheFirstRow() {
        gateway.onQuery(List.of(vocabRow(), vocabRow()));

        Optional<VocabularyRow> result = client.findVocabulary("n");

        assertTrue(result.isPresent());
        assertEquals(new VocabularyRow("http://x/v", "n", "ACTIVE", "me",
                Instant.parse("2024-01-01T00:00:00Z"), Instant.parse("2024-01-02T03:04:05Z"),
                3, "http://x/v/versions/3", "d", "req-1"), result.get());
    }

    @Test
    void findVocabularyEscapesParameterValuesInsteadOfConcatenatingThem() {
        client.findVocabulary("my\"voc\\ab");
        String q = gateway.queries.get(0);
        assertTrue(q.contains("FILTER(?name = \"my\\\"voc\\\\ab\")"), q);
        assertFalse(q.contains("my\"voc\\ab"), q);

        gateway.queries.clear();
        client.findVocabulary("x\" ) ?evil } #");
        q = gateway.queries.get(0);
        assertTrue(q.contains("FILTER(?name = \"x\\\" ) ?evil } #\")"), q);
    }

    @Test
    void findVocabularyIgnoreCaseMatchesWithLcase() {
        gateway.onQuery(List.of(vocabRow()));

        Optional<VocabularyRow> result = client.findVocabularyIgnoreCase("Name");

        assertTrue(result.isPresent());
        assertTrue(gateway.queries.get(0).contains("FILTER(LCASE(?name) = LCASE(\"Name\"))"),
                gateway.queries.get(0));
    }

    @Test
    void listVocabulariesPagesWithLimitAndOffsetAndRunsACountQuery() {
        gateway.onQuery(List.of(vocabRow()));
        gateway.onQuery(List.of(row(Map.of("total", "42"))));

        Page<VocabularyRow> page = client.listVocabularies(filter("name"), 2, 10);

        assertEquals(2, gateway.queries.size());
        String select = gateway.queries.get(0);
        assertTrue(select.contains("ORDER BY ?name LIMIT 10 OFFSET 10"), select);
        String count = gateway.queries.get(1);
        assertTrue(count.contains("SELECT (COUNT(?iri) AS ?total)"), count);
        assertTrue(count.contains("GRAPH " + INTERNAL), count);
        assertEquals(1, page.items().size());
        assertEquals("n", page.items().get(0).name());
        assertEquals(42, page.total());
        assertEquals(List.of(READ_TIMEOUT, READ_TIMEOUT), gateway.queryTimeouts);
    }

    @Test
    void listVocabulariesFirstPageHasZeroOffset() {
        gateway.onQuery(List.of());
        gateway.onQuery(List.of(row(Map.of("total", "0"))));

        client.listVocabularies(filter("name"), 1, 5);

        assertTrue(gateway.queries.get(0).contains("LIMIT 5 OFFSET 0"), gateway.queries.get(0));
    }

    @Test
    void listVocabulariesUsesALongOffsetForTheLargestIntPage() {
        // D91, D22: page 2147483647 with pageSize 100 must not overflow an int.
        gateway.onQuery(List.of());
        gateway.onQuery(List.of(row(Map.of("total", "42"))));

        Page<VocabularyRow> page = client.listVocabularies(filter("name"), Integer.MAX_VALUE, 100);

        assertTrue(gateway.queries.get(0).contains("LIMIT 100 OFFSET 214748364600"), gateway.queries.get(0));
        assertEquals(0, page.items().size());
        assertEquals(42, page.total());
    }

    @Test
    void listVocabulariesAppliesEveryFilterToSelectAndCount() {
        gateway.onQuery(List.of());
        gateway.onQuery(List.of(row(Map.of("total", "0"))));
        StoreClient.VocabFilter filter = new StoreClient.VocabFilter("abc", "DRAFT",
                Instant.parse("2024-01-01T00:00:00Z"), Instant.parse("2024-02-01T00:00:00Z"),
                Instant.parse("2024-01-15T00:00:00Z"),
                Instant.parse("2024-03-01T00:00:00Z"), Instant.parse("2024-04-01T00:00:00Z"),
                Instant.parse("2024-03-15T00:00:00Z"), "-creationDate");

        client.listVocabularies(filter, 1, 5);

        String select = gateway.queries.get(0);
        assertTrue(select.contains("FILTER(CONTAINS(LCASE(?name), LCASE(\"abc\")))"), select);
        assertTrue(select.contains("FILTER(?status = \"DRAFT\")"), select);
        assertTrue(select.contains("FILTER(?created >= \"2024-01-01T00:00:00Z\"" + XSD_DATETIME
                + " && ?created < \"2024-02-01T00:00:00Z\"" + XSD_DATETIME + ")"), select);
        assertTrue(select.contains("FILTER(?created = \"2024-01-15T00:00:00Z\"" + XSD_DATETIME + ")"), select);
        assertTrue(select.contains("FILTER(?updated >= \"2024-03-01T00:00:00Z\"" + XSD_DATETIME
                + " && ?updated < \"2024-04-01T00:00:00Z\"" + XSD_DATETIME + ")"), select);
        assertTrue(select.contains("FILTER(?updated = \"2024-03-15T00:00:00Z\"" + XSD_DATETIME + ")"), select);
        assertTrue(select.contains("ORDER BY DESC(?created) ?name LIMIT 5 OFFSET 0"), select);

        String count = gateway.queries.get(1);
        assertTrue(count.contains("FILTER(CONTAINS(LCASE(?name), LCASE(\"abc\")))"), count);
        assertTrue(count.contains("FILTER(?status = \"DRAFT\")"), count);
        assertTrue(count.contains("FILTER(?created = \"2024-01-15T00:00:00Z\"" + XSD_DATETIME + ")"), count);
        assertTrue(count.contains("FILTER(?updated = \"2024-03-15T00:00:00Z\"" + XSD_DATETIME + ")"), count);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "name | ORDER BY ?name",
            "-name | ORDER BY DESC(?name)",
            "status | ORDER BY ?status ?name",
            "-status | ORDER BY DESC(?status) ?name",
            "creationDate | ORDER BY ?created ?name",
            "-creationDate | ORDER BY DESC(?created) ?name",
            "lastUpdated | ORDER BY ?updated ?name",
            "-lastUpdated | ORDER BY DESC(?updated) ?name",
            "bogus | ORDER BY ?name"
    })
    void listVocabulariesSorts(String sort, String expectedOrderBy) {
        gateway.onQuery(List.of());
        gateway.onQuery(List.of(row(Map.of("total", "0"))));

        client.listVocabularies(filter(sort.trim()), 1, 5);

        assertTrue(gateway.queries.get(0).contains(expectedOrderBy.trim() + " LIMIT 5 OFFSET 0"),
                gateway.queries.get(0));
    }

    @Test
    void listVocabulariesCountDefaultsToZeroWhenTheCountQueryReturnsNothing() {
        gateway.onQuery(List.of());
        gateway.onQuery(List.of()); // no count row at all
        assertEquals(0, client.listVocabularies(filter("name"), 1, 5).total());

        gateway.onQuery(List.of());
        gateway.onQuery(List.of(row(Map.of("other", "x")))); // count row without the total var
        assertEquals(0, client.listVocabularies(filter("name"), 1, 5).total());
    }

    // ---------------------------------------------------------------- version reads

    @Test
    void listVersionsPagesSortsAndCounts() {
        gateway.onQuery(List.of(row(versionValues(), "iri")));
        gateway.onQuery(List.of(row(Map.of("total", "7"))));

        Page<VersionRow> page = client.listVersions("n", "name", 3, 20);

        assertEquals(2, gateway.queries.size());
        String select = gateway.queries.get(0);
        assertTrue(select.contains("FILTER(?name = \"n\")"), select);
        assertTrue(select.contains("ORDER BY DESC(?version) LIMIT 20 OFFSET 40"), select);
        String count = gateway.queries.get(1);
        assertTrue(count.contains("SELECT (COUNT(?iri) AS ?total)"), count);
        assertTrue(count.contains("FILTER(?name = \"n\")"), count);
        assertEquals(7, page.total());
        assertEquals(List.of(new VersionRow("http://x/v/versions/2", "n", 2, "d", "c", "ACTIVE", "me",
                Instant.parse("2024-01-01T00:00:00Z"), Instant.parse("2024-01-02T03:04:05Z"),
                "sha", "req-2")), page.items());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "status | ORDER BY ?status DESC(?version)",
            "-status | ORDER BY DESC(?status) DESC(?version)",
            "creationDate | ORDER BY ?created DESC(?version)",
            "-creationDate | ORDER BY DESC(?created) DESC(?version)",
            "name | ORDER BY DESC(?version)",
            "bogus | ORDER BY DESC(?version)"
    })
    void listVersionsSorts(String sort, String expectedOrderBy) {
        gateway.onQuery(List.of());
        gateway.onQuery(List.of(row(Map.of("total", "0"))));

        client.listVersions("n", sort.trim(), 1, 5);

        assertTrue(gateway.queries.get(0).contains(expectedOrderBy.trim() + " LIMIT 5 OFFSET 0"),
                gateway.queries.get(0));
    }

    @Test
    void findVersionFiltersByVersionAndMapsTheRow() {
        gateway.onQuery(List.of(row(versionValues(), "iri")));

        Optional<VersionRow> result = client.findVersion("n", 7);

        String q = gateway.queries.get(0);
        assertTrue(q.contains("FILTER(?name = \"n\")"), q);
        assertTrue(q.contains("FILTER(?version = 7)"), q);
        assertTrue(q.contains("LIMIT 2"), q);
        assertTrue(result.isPresent());
        assertEquals(2, result.get().version());
        assertEquals("sha", result.get().contentSha256());

        gateway.onQuery(List.of());
        assertTrue(client.findVersion("n", 7).isEmpty());
    }

    @Test
    void contentReadsTheContentLiteralOfAVersionIri() {
        gateway.onQuery(List.of(row(Map.of("content", "abc"))));
        assertEquals(Optional.of("abc"), client.content("http://x/v/versions/1"));
        String q = gateway.queries.get(0);
        assertTrue(q.contains("GRAPH " + INTERNAL), q);
        assertTrue(q.contains("<http://x/v/versions/1> vm:content ?content"), q);
        assertTrue(q.contains("LIMIT 1"), q);

        gateway.onQuery(List.of());
        assertTrue(client.content("http://x/v/versions/1").isEmpty());

        gateway.onQuery(List.of(row(Map.of("other", "x")))); // unbound content var
        assertTrue(client.content("http://x/v/versions/1").isEmpty());
    }

    @Test
    void vocabulariesByNamesDoesNotQueryForAnEmptyList() {
        assertEquals(List.of(), client.vocabulariesByNames(List.of()));
        assertTrue(gateway.queries.isEmpty());
    }

    @Test
    void vocabulariesByNamesBuildsAValuesClause() {
        gateway.onQuery(List.of(vocabRow()));

        List<VocabularyRow> result = client.vocabulariesByNames(List.of("a", "b\"c"));

        assertEquals(1, result.size());
        assertEquals("n", result.get(0).name());
        assertTrue(gateway.queries.get(0).contains("VALUES ?name { \"a\" \"b\\\"c\" }"),
                gateway.queries.get(0));
    }

    @Test
    void versionsByRefsDoesNotQueryForAnEmptyList() {
        assertEquals(List.of(), client.versionsByRefs(List.of()));
        assertTrue(gateway.queries.isEmpty());
    }

    @Test
    void versionsByRefsBuildsAValuesClauseOfNameVersionPairs() {
        gateway.onQuery(List.of(row(versionValues(), "iri")));

        List<VersionRow> result = client.versionsByRefs(
                List.of(new NameVersion("a", 1), new NameVersion("b", 2)));

        assertEquals(1, result.size());
        assertEquals(2, result.get(0).version());
        assertTrue(gateway.queries.get(0).contains("VALUES (?name ?ver) { (\"a\" 1) (\"b\" 2) }"),
                gateway.queries.get(0));
    }

    @Test
    void referenceDataBuildsTheUnionQueryAndMapsInternalAndExternalRows() {
        gateway.onQuery(List.of(
                row(Map.of("kind", "internal", "name", "vocA", "vocStatus", "ACTIVE")),
                row(Map.of("kind", "internal", "name", "vocB", "vocStatus", "DRAFT")),
                row(Map.of("kind", "external", "ns", "http://ns1")),
                row(Map.of("kind", "external", "ns", "http://alias1")),
                row(Map.of("kind", "external")), // no ns: ignored
                row(Map.of("kind", "other", "ns", "http://ns2"))));

        ReferenceData data = client.referenceData(List.of("vocA", "vocB"));

        String q = gateway.queries.get(0);
        assertTrue(q.contains("VALUES ?name { \"vocA\" \"vocB\" }"), q);
        assertTrue(q.contains("BIND(\"internal\" AS ?kind)"), q);
        assertTrue(q.contains("UNION"), q);
        assertTrue(q.contains("GRAPH " + INTERNAL), q);
        assertTrue(q.contains("GRAPH " + EXTERNAL), q);
        assertTrue(q.contains("LIMIT 100000"), q);

        assertEquals(Set.of("http://ns1", "http://alias1", "http://ns2"), data.externalUris());
        assertEquals(2, data.vocabularies().size());
        assertEquals(new VocabRef("ACTIVE", List.of()), data.vocabularies().get("vocA"));
        assertEquals(new VocabRef("DRAFT", List.of()), data.vocabularies().get("vocB"));
    }

    // ---------------------------------------------------------------- external reads

    @Test
    void allExternalAssemblesAliasesPerIri() {
        Map<String, String> first = externalValues("http://e1", "e1", "http://ns1");
        first.put("alias", "http://a1");
        first.put("src", "http://src");
        first.put("desc", "dd");
        first.put("requestId", "r1");
        Map<String, String> second = externalValues("http://e1", "e1", "http://ns1");
        second.put("alias", "http://a2");
        Map<String, String> third = new HashMap<>();
        third.put("iri", "http://e2");
        third.put("name", "e2");
        third.put("ns", "http://ns2");
        third.put("createdBy", "me");
        gateway.onQuery(List.of(row(first, "iri"), row(second, "iri"), row(third, "iri")));

        List<ExternalRow> result = client.allExternal();

        assertTrue(gateway.queries.get(0).contains("GRAPH " + EXTERNAL), gateway.queries.get(0));
        assertTrue(gateway.queries.get(0).contains("LIMIT 10000"), gateway.queries.get(0));
        assertEquals(2, result.size());
        ExternalRow e1 = result.get(0);
        assertEquals("http://e1", e1.iri());
        assertEquals(List.of("http://a1", "http://a2"), e1.aliasUris());
        assertEquals("http://src", e1.sourceUri());
        assertEquals("dd", e1.description());
        assertEquals(Instant.parse("2024-01-01T00:00:00Z"), e1.creationDate());
        assertEquals("r1", e1.requestId());
        ExternalRow e2 = result.get(1);
        assertEquals("http://e2", e2.iri());
        assertEquals(List.of(), e2.aliasUris());
        assertEquals(null, e2.sourceUri());
        assertEquals(null, e2.creationDate());
        assertEquals(null, e2.requestId());
    }

    @Test
    void findExternalFiltersByNameAndMapsAliases() {
        Map<String, String> values = externalValues("http://e1", "e1", "http://ns1");
        values.put("alias", "http://a1");
        gateway.onQuery(List.of(row(values, "iri")));

        Optional<ExternalRow> result = client.findExternal("e1");

        String q = gateway.queries.get(0);
        assertTrue(q.contains("GRAPH " + EXTERNAL), q);
        assertTrue(q.contains("FILTER(?name = \"e1\")"), q);
        assertTrue(q.contains("LIMIT 1000"), q);
        assertTrue(result.isPresent());
        assertEquals(List.of("http://a1"), result.get().aliasUris());

        gateway.onQuery(List.of());
        assertTrue(client.findExternal("e1").isEmpty());
    }

    @Test
    void findExternalIgnoreCaseMatchesWithLcase() {
        gateway.onQuery(List.of());
        assertTrue(client.findExternalIgnoreCase("E1").isEmpty());
        assertTrue(gateway.queries.get(0).contains("FILTER(LCASE(?name) = LCASE(\"E1\"))"),
                gateway.queries.get(0));
    }

    @Test
    void listExternalPagesByIdThenFetchesAndSortsTheFullRows() {
        gateway.onQuery(List.of(row(Map.of("iri", "http://e2"), "iri"),
                row(Map.of("iri", "http://e1"), "iri")));
        gateway.onQuery(List.of(row(Map.of("total", "42"))));
        gateway.onQuery(List.of(
                row(externalValues("http://e2", "zz", "http://ns2"), "iri"),
                row(externalValues("http://e1", "aa", "http://ns1"), "iri")));

        Page<ExternalRow> page = client.listExternal(2, 5);

        assertEquals(3, gateway.queries.size());
        String ids = gateway.queries.get(0);
        assertTrue(ids.contains("SELECT ?iri WHERE"), ids);
        assertTrue(ids.contains("ORDER BY ?name LIMIT 5 OFFSET 5"), ids);
        assertTrue(gateway.queries.get(1).contains("SELECT (COUNT(?iri) AS ?total)"),
                gateway.queries.get(1));
        assertTrue(gateway.queries.get(2).contains("VALUES ?iri { <http://e2> <http://e1> }"),
                gateway.queries.get(2));
        assertEquals(42, page.total());
        assertEquals(List.of("aa", "zz"), page.items().stream().map(ExternalRow::name).toList());
    }

    @Test
    void listExternalSkipsTheFullQueryWhenThePageHasNoIds() {
        gateway.onQuery(List.of());
        gateway.onQuery(List.of(row(Map.of("total", "3"))));

        Page<ExternalRow> page = client.listExternal(1, 5);

        assertEquals(2, gateway.queries.size());
        assertTrue(gateway.queries.get(0).contains("LIMIT 5 OFFSET 0"), gateway.queries.get(0));
        assertTrue(page.items().isEmpty());
        assertEquals(3, page.total());
    }

    @Test
    void externalContentReadsTheContentLiteralFromTheExternalGraph() {
        gateway.onQuery(List.of(row(Map.of("content", "abc"))));
        assertEquals(Optional.of("abc"), client.externalContent("http://e1"));
        String q = gateway.queries.get(0);
        assertTrue(q.contains("GRAPH " + EXTERNAL), q);
        assertTrue(q.contains("<http://e1> vm:content ?content"), q);

        gateway.onQuery(List.of());
        assertTrue(client.externalContent("http://e1").isEmpty());
    }

    // ---------------------------------------------------------------- writes

    @Test
    void insertVocabularyConditionalBuildsAGuardedInsertWithRequestIdMarkers() {
        client.insertVocabularyConditional("n", "me", NOW, "desc", "chg", "content", "sha", "req-9");

        assertEquals(1, gateway.updates.size());
        String u = gateway.updates.get(0);
        assertTrue(u.contains("INSERT { GRAPH " + INTERNAL), u);
        assertTrue(u.contains("<" + Sparql.vocabularyIri("n") + "> a vm:Vocabulary"), u);
        assertTrue(u.contains("vm:name \"n\""), u);
        assertTrue(u.contains("vm:status \"ACTIVE\""), u);
        assertTrue(u.contains("vm:createdBy \"me\""), u);
        assertTrue(u.contains("vm:creationDate " + NOW_LITERAL), u);
        assertTrue(u.contains("vm:lastUpdateDate " + NOW_LITERAL), u);
        assertTrue(u.contains("vm:latestVersion 1"), u);
        assertTrue(u.contains("vm:latestVersionIri <" + Sparql.versionIri("n", 1) + ">"), u);
        assertTrue(u.contains("vm:latestDescription \"desc\""), u);
        assertTrue(u.contains("vm:lastRequestId \"req-9\""), u);
        assertTrue(u.contains("<" + Sparql.versionIri("n", 1) + "> a vm:VocabularyVersion"), u);
        assertTrue(u.contains("vm:version 1"), u);
        assertTrue(u.contains("vm:changelog \"chg\""), u);
        assertTrue(u.contains("vm:content ?c"), u);
        assertTrue(u.contains("vm:contentSha256 \"sha\""), u);
        assertTrue(u.contains("vm:requestId \"req-9\""), u);
        // the content is staged through the Graph Store protocol under a request-unique IRI
        assertEquals(List.of(Sparql.GRAPH_STAGING), gateway.postedGraphs);
        assertEquals(List.of(UPDATE_TIMEOUT), gateway.postGraphTimeouts);
        String turtle = gateway.postedTurtle.get(0);
        assertTrue(turtle.contains("<" + Sparql.ID_BASE + "staging/req-9>"), turtle);
        assertTrue(turtle.contains("content"), turtle);
        // the guarded update moves the staged content and cleans the staging graph
        assertTrue(u.contains("WHERE { GRAPH <" + Sparql.GRAPH_STAGING + "> { <"
                + Sparql.ID_BASE + "staging/req-9> vm:content ?c }"), u);
        assertTrue(u.contains("FILTER NOT EXISTS { GRAPH " + INTERNAL), u);
        assertTrue(u.contains("FILTER(LCASE(?existing) = LCASE(\"n\"))"), u);
        assertTrue(u.contains("DELETE WHERE { GRAPH <" + Sparql.GRAPH_STAGING + "> { <"
                + Sparql.ID_BASE + "staging/req-9> ?p ?o } }"), u);
        assertEquals(List.of(UPDATE_TIMEOUT), gateway.updateTimeouts);
    }

    @Test
    void insertVocabularyConditionalEscapesValuesAndIris() {
        client.insertVocabularyConditional("my\"voc", "me", NOW, "d", "c", "cont\"ent", "sha", "req-9");

        String u = gateway.updates.get(0);
        assertTrue(u.contains("vm:name \"my\\\"voc\""), u);
        assertTrue(u.contains("FILTER(LCASE(?existing) = LCASE(\"my\\\"voc\"))"), u);
        assertTrue(u.contains("<" + Sparql.ID_BASE + "vocabulary/my\\\"voc>"), u);
        assertTrue(u.contains("<" + Sparql.ID_BASE + "vocabulary/my\\\"voc/versions/1>"), u);
        // the content literal is escaped by the Turtle writer, not by the SPARQL string
        String turtle = gateway.postedTurtle.get(0);
        assertTrue(turtle.contains("cont\\\"ent"), turtle);
    }

    @Test
    void insertVocabularyConditionalStopsBeforeTheUpdateWhenTheStagingPostFails() {
        // D8, D44: a store failure while staging means nothing is written and the error propagates.
        gateway.postGraphError = new StoreUnavailableException("store down");

        assertThrows(StoreUnavailableException.class,
                () -> client.insertVocabularyConditional("n", "me", NOW, "d", "c", "content", "sha", "req-9"));
        assertEquals(0, gateway.updates.size());
    }

    @Test
    void insertVersionConditionalDeprecatesOldVersionsAndInsertsTheNewOneUnderTheExpectedVersionGuard() {
        client.insertVersionConditional("n", 3, 4, "me", NOW, "d", "c", "content", "sha", "req-10");

        assertEquals(1, gateway.updates.size());
        String u = gateway.updates.get(0);
        String newVerIri = "<" + Sparql.versionIri("n", 4) + ">";
        // part B: deprecate the older ACTIVE versions, guarded by latestVersion = expected
        assertTrue(u.contains("DELETE { GRAPH " + INTERNAL
                + " { ?oldVer vm:status \"ACTIVE\" ; vm:lastUpdateDate ?oldDate . } }"), u);
        assertTrue(u.contains("INSERT { GRAPH " + INTERNAL
                + " { ?oldVer vm:status \"DEPRECATED\" ; vm:lastUpdateDate " + NOW_LITERAL + " . } }"), u);
        assertTrue(u.contains("?vocab a vm:Vocabulary ; vm:name \"n\" ; vm:latestVersion 3 ."), u);
        assertTrue(u.contains("FILTER(?oldVer != " + newVerIri + ")"), u);
        // the two conditional operations are separated in one update request
        assertTrue(u.contains("} } ; DELETE {"), u);
        // part A: move the vocabulary row and insert the new version, same guard
        assertTrue(u.contains("vm:latestVersion 4"), u);
        assertTrue(u.contains("vm:latestVersionIri " + newVerIri), u);
        assertTrue(u.contains(newVerIri + " a vm:VocabularyVersion"), u);
        assertTrue(u.contains("vm:version 4"), u);
        assertTrue(u.contains("vm:lastRequestId \"req-10\""), u);
        assertTrue(u.contains("vm:requestId \"req-10\""), u);
        assertTrue(u.contains("vm:content ?c"), u);
        assertTrue(u.contains("vm:contentSha256 \"sha\""), u);
        assertTrue(u.contains("vm:name \"n\" ; vm:latestVersion 3 ; vm:lastUpdateDate ?vd"), u);
        // the staged content joins the guard of part A, and the staging graph is cleaned afterwards
        assertTrue(u.contains("GRAPH <" + Sparql.GRAPH_STAGING + "> { <"
                + Sparql.ID_BASE + "staging/req-10> vm:content ?c } }"), u);
        assertTrue(u.contains("DELETE WHERE { GRAPH <" + Sparql.GRAPH_STAGING + "> { <"
                + Sparql.ID_BASE + "staging/req-10> ?p ?o } }"), u);
        assertEquals(List.of(Sparql.GRAPH_STAGING), gateway.postedGraphs);
        assertEquals(List.of(UPDATE_TIMEOUT), gateway.updateTimeouts);
    }

    @Test
    void updateVocabularyStatusConditionalIsGuardedByTheExpectedStatus() {
        client.updateVocabularyStatusConditional("n", "ACTIVE", "RETIRED", NOW, "req-11");

        assertEquals(1, gateway.updates.size());
        String u = gateway.updates.get(0);
        assertTrue(u.contains("DELETE { GRAPH " + INTERNAL
                + " { ?vocab vm:status \"ACTIVE\" ; vm:lastUpdateDate ?vd ; vm:lastRequestId ?lr . } }"), u);
        assertTrue(u.contains("INSERT { GRAPH " + INTERNAL
                + " { ?vocab vm:status \"RETIRED\" ; vm:lastUpdateDate " + NOW_LITERAL
                + " ; vm:lastRequestId \"req-11\" . } }"), u);
        assertTrue(u.contains("WHERE { GRAPH " + INTERNAL
                + " { ?vocab a vm:Vocabulary ; vm:name \"n\" ; vm:status \"ACTIVE\""
                + " ; vm:lastUpdateDate ?vd ; vm:lastRequestId ?lr . } }"), u);
    }

    @Test
    void updateVersionStatusConditionalIsGuardedByTheVersionStatus() {
        client.updateVersionStatusConditional("n", 2, "ACTIVE", "DEPRECATED", NOW, "req-12");

        assertEquals(1, gateway.updates.size());
        String u = gateway.updates.get(0);
        String verIri = "<" + Sparql.versionIri("n", 2) + ">";
        // part B2: the vocabulary date, guarded by the version status
        assertTrue(u.contains(verIri + " vm:status \"ACTIVE\" ; vm:vocabulary ?vocab ."), u);
        assertTrue(u.contains("?vocab a vm:Vocabulary ; vm:name \"n\""
                + " ; vm:lastUpdateDate ?vd ; vm:lastRequestId ?lr ."), u);
        assertTrue(u.contains("vm:lastRequestId \"req-12\""), u);
        // part B1: the version itself, same guard
        assertTrue(u.contains("} } ; DELETE {"), u);
        assertTrue(u.contains("DELETE { GRAPH " + INTERNAL + " { " + verIri
                + " vm:status \"ACTIVE\" ; vm:lastUpdateDate ?d ; vm:requestId ?r . } }"), u);
        assertTrue(u.contains("INSERT { GRAPH " + INTERNAL + " { " + verIri
                + " vm:status \"DEPRECATED\" ; vm:lastUpdateDate " + NOW_LITERAL
                + " ; vm:requestId \"req-12\" . } }"), u);
    }

    @Test
    void insertExternalConditionalInsertsAllFieldsWithBothNotExistsGuards() {
        ExternalRow external = new ExternalRow("http://e1", "e1", "http://ns1",
                List.of("http://a1", "http://a2"), "http://src", "desc", "me",
                Instant.parse("2024-01-01T00:00:00Z"), "r1");

        client.insertExternalConditional(external, "content", NOW, "req-13");

        assertEquals(1, gateway.updates.size());
        String u = gateway.updates.get(0);
        assertTrue(u.contains("INSERT { GRAPH " + EXTERNAL
                + " { <http://e1> a vm:ExternalVocabulary ; vm:name \"e1\""
                + " ; vm:namespaceUri \"http://ns1\" ;"), u);
        assertTrue(u.contains("vm:aliasUri \"http://a1\" ; vm:aliasUri \"http://a2\" ;"), u);
        assertTrue(u.contains("vm:sourceUri \"http://src\" ;"), u);
        assertTrue(u.contains("vm:description \"desc\" ;"), u);
        assertTrue(u.contains("vm:createdBy \"me\" ; vm:creationDate " + NOW_LITERAL), u);
        assertTrue(u.contains("vm:content ?c ; vm:requestId \"req-13\" ."), u);
        assertTrue(u.contains("WHERE { GRAPH <" + Sparql.GRAPH_STAGING + "> { <"
                + Sparql.ID_BASE + "staging/req-13> vm:content ?c }"), u);
        assertTrue(u.contains("FILTER NOT EXISTS { GRAPH " + EXTERNAL
                + " { ?e a vm:ExternalVocabulary ; vm:name ?en ."
                + " FILTER(LCASE(?en) = LCASE(\"e1\")) } }"), u);
        assertTrue(u.contains("FILTER NOT EXISTS { GRAPH " + EXTERNAL
                + " { ?e2 a vm:ExternalVocabulary ; vm:namespaceUri ?n2 ."
                + " FILTER(?n2 = \"http://ns1\") } }"), u);
    }

    @Test
    void insertExternalConditionalOmitsMissingOptionalFields() {
        ExternalRow external = new ExternalRow("http://e1", "e1", "http://ns1",
                List.of(), null, null, "me", null, null);

        client.insertExternalConditional(external, "content", NOW, "req-14");

        String u = gateway.updates.get(0);
        assertFalse(u.contains("vm:aliasUri"), u);
        assertFalse(u.contains("vm:sourceUri"), u);
        assertFalse(u.contains("vm:description"), u);
        assertTrue(u.contains("vm:namespaceUri \"http://ns1\" ; vm:createdBy \"me\" ;"), u);
        assertTrue(u.contains("vm:requestId \"req-14\""), u);
    }

    @Test
    void deleteExternalDeletesEveryTripleOfTheIri() {
        client.deleteExternal("http://e1");

        assertEquals(1, gateway.updates.size());
        assertEquals("PREFIX vm: <" + Sparql.NS + ">\n"
                + "PREFIX xsd: <http://www.w3.org/2001/XMLSchema#>\n"
                + "DELETE WHERE { GRAPH " + EXTERNAL + " { <http://e1> ?p ?o } }",
                gateway.updates.get(0));
        assertEquals(List.of(UPDATE_TIMEOUT), gateway.updateTimeouts);
    }

    // ---------------------------------------------------------------- health

    @Test
    void storeAnswersAsksTheStoreWithTheHealthTimeout() {
        assertTrue(client.storeAnswers());
        assertEquals(List.of("ASK { ?s ?p ?o }"), gateway.asks);
        assertEquals(List.of(HEALTH_TIMEOUT), gateway.askTimeouts);
    }

    @Test
    void storeAnswersIsFalseWhenTheAskFails() {
        gateway.askError = new StoreUnavailableException("down");
        assertFalse(client.storeAnswers());

        gateway.askError = new RuntimeException("boom");
        assertFalse(client.storeAnswers());

        gateway.askError = null;
        gateway.askResult = false;
        // the ASK result itself is ignored: any answer means the store is reachable
        assertTrue(client.storeAnswers());
    }
}
