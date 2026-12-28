package eu.simpl.vocabularymanager.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class OperationTableTest {

    private final OperationTable table = new OperationTable();

    @Test
    void splitPathDropsEmptySegments() {
        assertEquals(List.of("v1", "vocabularies"), OperationTable.splitPath("/v1/vocabularies"));
        assertEquals(List.of("v1", "vocabularies"), OperationTable.splitPath("/v1/vocabularies/"));
        assertEquals(List.of(), OperationTable.splitPath("/"));
        assertEquals(List.of("a"), OperationTable.splitPath("a"));
    }

    @Test
    void theTableDeclaresEveryOperation() {
        assertEquals(20, table.all().size());
        for (Operation op : table.all()) {
            assertNotNull(op.operationId());
            assertNotNull(op.method());
            assertNotNull(op.role());
            assertFalse(op.segments().isEmpty());
        }
    }

    @Test
    void aFixedSegmentWinsOverAPathParameter() {
        List<Operation> matched = table.match("/v1/vocabularies/searches");
        assertEquals(1, matched.size());
        assertEquals("searchVocabularies", matched.get(0).operationId());
    }

    @Test
    void matchReturnsAllTemplatesWithTheBestLiteralCount() {
        List<Operation> matched = table.match("/v1/vocabularies/SomeName");
        assertEquals(2, matched.size());
        assertEquals(
                List.of("getVocabulary", "updateVocabularyStatus"),
                matched.stream().map(Operation::operationId).toList());
    }

    @Test
    void matchHandlesVersionPaths() {
        List<Operation> matched = table.match("/v1/vocabularies/SomeName/versions/2");
        assertEquals(
                List.of("getVocabularyVersion", "updateVocabularyVersionStatus"),
                matched.stream().map(Operation::operationId).toList());
    }

    @Test
    void matchOfAnUnknownPathIsEmpty() {
        assertTrue(table.match("/v1/unknown").isEmpty());
        assertTrue(table.match("/v1/vocabularies/A/versions/1/extra").isEmpty());
        assertTrue(table.match("/").isEmpty());
    }

    @Test
    void findSelectsByMethod() {
        assertEquals("getVocabularies", table.find("/v1/vocabularies", "GET").operationId());
        assertEquals("createVocabulary", table.find("/v1/vocabularies", "POST").operationId());
        assertNull(table.find("/v1/vocabularies", "DELETE"));
        assertNull(table.find("/v1/unknown", "GET"));
        assertEquals("getHealth", table.find("/v1/health", "GET").operationId());
    }

    @Test
    void allowHeaderListsTheDeclaredMethodsInTableOrder() {
        List<Operation> matched = table.match("/v1/vocabularies");
        assertEquals("GET, POST", table.allowHeader(matched));
        assertEquals("GET", table.allowHeader(table.match("/v1/health")));
        assertEquals("", table.allowHeader(List.of()));
    }

    @Test
    void operationMatchesTemplates() {
        Operation op = new Operation(
                "op",
                List.of("v1", "vocabularies", "{name}"),
                "GET",
                Operation.Role.VIEWER,
                Operation.RequestKind.NONE,
                Operation.ResponseKind.JSON);
        assertTrue(op.matches(List.of("v1", "vocabularies", "Alpha")));
        assertFalse(op.matches(List.of("v1", "vocabularies")));
        assertFalse(op.matches(List.of("v1", "other", "Alpha")));
        assertFalse(op.matches(List.of("v1", "vocabularies", "")));
        assertEquals(2, op.literalCount());
    }

    @Test
    void isUploadOnlyForTheCreateOperations() {
        assertTrue(table.find("/v1/vocabularies", "POST").isUpload());
        assertTrue(table.find("/v1/vocabularies/A/versions", "POST").isUpload());
        assertFalse(table.find("/v1/vocabularies", "GET").isUpload());
        assertFalse(table.find("/v1/external-vocabularies", "POST").isUpload());
    }
}
