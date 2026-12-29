package eu.simpl.vocabulary.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import eu.simpl.vocabulary.domain.ExternalVocabularyService.Content;
import eu.simpl.vocabulary.domain.ExternalVocabularyService.Registration;
import eu.simpl.vocabulary.problem.ProblemException;
import eu.simpl.vocabulary.problem.Problems;
import eu.simpl.vocabulary.store.Rows.ExternalRow;
import eu.simpl.vocabulary.store.Rows.Page;
import eu.simpl.vocabulary.store.Sparql;
import eu.simpl.vocabulary.store.StoreClient;
import eu.simpl.vocabulary.validation.TurtleSyntax;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.jena.graph.NodeFactory;
import org.apache.jena.graph.Triple;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ExternalVocabularyServiceTest {

    private static final Instant CREATED = Instant.parse("2025-01-01T00:00:00Z");
    private static final byte[] CONTENT = "@prefix ex: <http://example.org/> .".getBytes(StandardCharsets.UTF_8);

    private StoreClient store;
    private TurtleSyntax syntax;
    private ExternalVocabularyService service;

    @BeforeEach
    void setUp() {
        store = mock(StoreClient.class);
        syntax = mock(TurtleSyntax.class);
        service = new ExternalVocabularyService(store, syntax);
    }

    private static ExternalRow ext(String name, String namespace, List<String> aliases, String requestId) {
        return new ExternalRow(Sparql.externalIri(name), name, namespace, aliases, "http://source.example",
                "description", "creator", CREATED, requestId);
    }

    private static TurtleSyntax.Parsed parsedWithOneTriple() {
        Triple triple = Triple.create(NodeFactory.createURI("http://example.org/s"),
                NodeFactory.createURI("http://example.org/p"), NodeFactory.createURI("http://example.org/o"));
        return new TurtleSyntax.Parsed(List.of(triple), List.of());
    }

    private static Registration registration(String name, String namespace, List<String> aliases) {
        return new Registration(name, namespace, aliases, "http://source.example", "description", CONTENT);
    }

    private static void assertProblem(ProblemException ex, int status, String type) {
        assertThat(ex.getStatus()).isEqualTo(status);
        assertThat(ex.getType()).isEqualTo(type);
    }

    // ------------------------------------------------------------ list, require, content

    @Test
    void listDelegatesToTheStore() {
        Page<ExternalRow> page = new Page<>(List.of(ext("Ext", "http://ns.example", List.of(), "r")), 4);
        when(store.listExternal(2, 10)).thenReturn(page);
        assertThat(service.list(2, 10)).isSameAs(page);
    }

    @Test
    void requireReturnsTheRow() {
        ExternalRow row = ext("Ext", "http://ns.example", List.of(), "r");
        when(store.findExternal("Ext")).thenReturn(Optional.of(row));
        assertThat(service.require("Ext")).isSameAs(row);
    }

    @Test
    void requireMissingIs404() {
        when(store.findExternal("Ext")).thenReturn(Optional.empty());
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.require("Ext"))
                .satisfies(ex -> {
                    assertProblem(ex, 404, Problems.BELGIF + "resourceNotFound");
                    assertThat(ex.getDetail()).isEqualTo("External vocabulary with name 'Ext' was not found.");
                });
    }

    @Test
    void contentByNameReturnsTheBytesAndTheFilename() {
        ExternalRow row = ext("Ext", "http://ns.example", List.of(), "r");
        when(store.findExternal("Ext")).thenReturn(Optional.of(row));
        when(store.externalContent(row.iri())).thenReturn(Optional.of("ttl text"));

        Content content = service.contentByName("Ext");

        assertThat(new String(content.bytes(), StandardCharsets.UTF_8)).isEqualTo("ttl text");
        assertThat(content.filename()).isEqualTo("Ext.ttl");
    }

    @Test
    void contentByNameMissingIs404() {
        when(store.findExternal("Ext")).thenReturn(Optional.empty());
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.contentByName("Ext"))
                .satisfies(ex -> assertProblem(ex, 404, Problems.BELGIF + "resourceNotFound"));
    }

    @Test
    void contentByNameMissingInStoreIs500() {
        ExternalRow row = ext("Ext", "http://ns.example", List.of(), "r");
        when(store.findExternal("Ext")).thenReturn(Optional.of(row));
        when(store.externalContent(row.iri())).thenReturn(Optional.empty());
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.contentByName("Ext"))
                .satisfies(ex -> assertProblem(ex, 500, Problems.BELGIF + "internalServerError"));
    }

    @Test
    void contentByNamespaceMatchesWithTrailingMarkerNormalization() {
        ExternalRow row = ext("Ext", "http://ns.example#", List.of(), "r");
        when(store.allExternal()).thenReturn(List.of(row));
        when(store.externalContent(row.iri())).thenReturn(Optional.of("ttl text"));

        Content content = service.contentByNamespace("http://ns.example");

        assertThat(content.filename()).isEqualTo("Ext.ttl");
        assertThat(new String(content.bytes(), StandardCharsets.UTF_8)).isEqualTo("ttl text");
    }

    @Test
    void contentByNamespaceMatchesAnAlias() {
        ExternalRow row = ext("Ext", "http://other.example", List.of("http://alias.example/x/"), "r");
        when(store.allExternal()).thenReturn(List.of(row));
        when(store.externalContent(row.iri())).thenReturn(Optional.of("ttl text"));

        Content content = service.contentByNamespace("http://alias.example/x");

        assertThat(content.filename()).isEqualTo("Ext.ttl");
    }

    @Test
    void contentByNamespaceUnknownIs404() {
        when(store.allExternal()).thenReturn(List.of(ext("Ext", "http://ns.example", List.of(), "r")));
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.contentByNamespace("http://unknown.example"))
                .satisfies(ex -> {
                    assertProblem(ex, 404, Problems.BELGIF + "resourceNotFound");
                    assertThat(ex.getDetail()).contains("http://unknown.example");
                });
    }

    @Test
    void contentByNamespaceMatchedButMissingInStoreIs500() {
        ExternalRow row = ext("Ext", "http://ns.example", List.of(), "r");
        when(store.allExternal()).thenReturn(List.of(row));
        when(store.externalContent(row.iri())).thenReturn(Optional.empty());
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.contentByNamespace("http://ns.example"))
                .satisfies(ex -> assertProblem(ex, 500, Problems.BELGIF + "internalServerError"));
    }

    // ------------------------------------------------------------ search

    @Test
    void searchOrdersByFirstMatchingUriAndCollapsesRepeats() {
        ExternalRow r1 = ext("One", "http://n1.example", List.of("http://a1.example"), "r1");
        ExternalRow r2 = ext("Two", "http://n2.example", List.of(), "r2");
        when(store.allExternal()).thenReturn(List.of(r1, r2));

        List<ExternalRow> results = service.search(
                List.of("http://n2.example", "http://n1.example"),
                List.of("http://a1.example", "http://n2.example"));

        // namespaceUris first, in request order; the alias and namespace repeats appear only once
        assertThat(results).containsExactly(r2, r1);
    }

    @Test
    void searchMatchesAliasesOnlyInTheAliasLoop() {
        ExternalRow r1 = ext("One", "http://n1.example", List.of("http://a1.example"), "r1");
        when(store.allExternal()).thenReturn(List.of(r1));

        assertThat(service.search(List.of(), List.of("http://a1.example"))).containsExactly(r1);
        assertThat(service.search(List.of("http://a1.example"), List.of())).isEmpty();
    }

    @Test
    void searchNormalizesTrailingMarkers() {
        ExternalRow r1 = ext("One", "http://n1.example#", List.of(), "r1");
        when(store.allExternal()).thenReturn(List.of(r1));
        assertThat(service.search(List.of("http://n1.example"), List.of())).containsExactly(r1);
        assertThat(service.search(List.of("http://n1.example/"), List.of())).containsExactly(r1);
    }

    @Test
    void searchWithoutMatchesIsEmpty() {
        when(store.allExternal()).thenReturn(List.of(ext("One", "http://n1.example", List.of(), "r1")));
        assertThat(service.search(List.of("http://nope.example"), List.of("http://nope2.example"))).isEmpty();
    }

    @Test
    void searchCollapsesUrisThatNormalizeToTheSameNamespace() {
        ExternalRow r1 = ext("One", "http://n1.example#", List.of(), "r1");
        when(store.allExternal()).thenReturn(List.of(r1));
        // both request URIs normalize to the same namespace: the row appears only once
        assertThat(service.search(List.of("http://n1.example", "http://n1.example/"), List.of()))
                .containsExactly(r1);
    }

    // ------------------------------------------------------------ register conflicts

    @Test
    void registerDuplicateNameIs409BeforeAnyOtherCheck() {
        when(store.findExternalIgnoreCase("Ext")).thenReturn(Optional.of(ext("Ext", "http://ns.example",
                List.of(), "r")));
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.register(registration("Ext", "http://ns.example", List.of()), "alice"))
                .satisfies(ex -> {
                    assertProblem(ex, 409, Problems.SIMPL + "conflict");
                    assertThat(ex.getDetail()).contains("name 'Ext'");
                });
        verify(store, never()).allExternal();
        verifyNoInteractions(syntax);
    }

    @Test
    void registerDuplicateNamespaceIs409() {
        when(store.findExternalIgnoreCase("Ext")).thenReturn(Optional.empty());
        when(store.allExternal()).thenReturn(List.of(ext("Other", "http://ns.example#", List.of(), "r")));
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.register(registration("Ext", "http://ns.example", List.of()), "alice"))
                .satisfies(ex -> {
                    assertProblem(ex, 409, Problems.SIMPL + "conflict");
                    assertThat(ex.getDetail()).contains("http://ns.example");
                });
        verifyNoInteractions(syntax);
    }

    @Test
    void registerAliasEqualToTheNamespaceIs400() {
        when(store.findExternalIgnoreCase("Ext")).thenReturn(Optional.empty());
        when(store.allExternal()).thenReturn(List.of());
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.register(
                        registration("Ext", "http://ns.example", List.of("http://ns.example/")), "alice"))
                .satisfies(ex -> {
                    assertProblem(ex, 400, Problems.BELGIF + "badRequest");
                    assertThat(ex.getIssues()).hasSize(1);
                    assertThat(ex.getIssues().get(0).type()).isEqualTo(Problems.SCHEMA_VIOLATION);
                    assertThat(ex.getIssues().get(0).name()).isEqualTo("aliasUris");
                });
        verifyNoInteractions(syntax);
    }

    @Test
    void registerRepeatedAliasIs400() {
        when(store.findExternalIgnoreCase("Ext")).thenReturn(Optional.empty());
        when(store.allExternal()).thenReturn(List.of());
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.register(registration("Ext", "http://ns.example",
                        List.of("http://a.example/x", "http://a.example/x/")), "alice"))
                .satisfies(ex -> assertProblem(ex, 400, Problems.BELGIF + "badRequest"));
        verifyNoInteractions(syntax);
    }

    @Test
    void registerAliasConflictingWithAnExistingRowIs409() {
        when(store.findExternalIgnoreCase("Ext")).thenReturn(Optional.empty());
        when(store.allExternal()).thenReturn(List.of(ext("Other", "http://other.example",
                List.of("http://alias.example/x"), "r")));
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.register(registration("Ext", "http://ns.example",
                        List.of("http://alias.example/x/")), "alice"))
                .satisfies(ex -> {
                    assertProblem(ex, 409, Problems.SIMPL + "conflict");
                    assertThat(ex.getDetail()).contains("http://alias.example/x/");
                });
        verifyNoInteractions(syntax);
    }

    // ------------------------------------------------------------ register validation

    @Test
    void registerSyntaxErrorWithColumnIs400() {
        when(store.findExternalIgnoreCase("Ext")).thenReturn(Optional.empty());
        when(store.allExternal()).thenReturn(List.of());
        when(syntax.parse(any(), eq("http://ns.example")))
                .thenThrow(new TurtleSyntax.SyntaxError(3, 7L, "bad token"));
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.register(registration("Ext", "http://ns.example", List.of()), "alice"))
                .satisfies(ex -> {
                    assertProblem(ex, 400, Problems.BELGIF + "badRequest");
                    assertThat(ex.getIssues()).hasSize(1);
                    assertThat(ex.getIssues().get(0).type()).isEqualTo(Problems.INVALID_INPUT);
                    assertThat(ex.getIssues().get(0).detail()).isEqualTo("Encountered invalid Turtle syntax.");
                    assertThat(ex.getIssues().get(0).location()).isEqualTo("line 3, column 7");
                    assertThat(ex.isTruncated()).isFalse();
                });
        verify(store, never()).insertExternalConditional(any(), any(), any(), any());
    }

    @Test
    void registerSyntaxErrorWithoutColumnIs400() {
        when(store.findExternalIgnoreCase("Ext")).thenReturn(Optional.empty());
        when(store.allExternal()).thenReturn(List.of());
        when(syntax.parse(any(), any())).thenThrow(new TurtleSyntax.SyntaxError(5, null, "bad token"));
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.register(registration("Ext", "http://ns.example", List.of()), "alice"))
                .satisfies(ex -> assertThat(ex.getIssues().get(0).location()).isEqualTo("line 5"));
    }

    @Test
    void registerEmptyDocumentIs400() {
        when(store.findExternalIgnoreCase("Ext")).thenReturn(Optional.empty());
        when(store.allExternal()).thenReturn(List.of());
        when(syntax.parse(any(), any())).thenReturn(new TurtleSyntax.Parsed(List.of(), List.of()));
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.register(registration("Ext", "http://ns.example", List.of()), "alice"))
                .satisfies(ex -> {
                    assertProblem(ex, 400, Problems.BELGIF + "badRequest");
                    assertThat(ex.getIssues().get(0).detail()).isEqualTo("Vocabulary contains no statements");
                    assertThat(ex.getIssues().get(0).location()).isEqualTo("document");
                });
        verify(store, never()).insertExternalConditional(any(), any(), any(), any());
    }

    // ------------------------------------------------------------ register write

    @Test
    void registerSuccess() {
        AtomicReference<String> requestId = new AtomicReference<>();
        when(store.findExternalIgnoreCase("Ext")).thenAnswer(inv -> requestId.get() == null
                ? Optional.empty()
                : Optional.of(ext("Ext", "http://ns.example", List.of("http://a.example/x"), requestId.get())));
        // an unrelated registered vocabulary must not conflict with the new registration
        when(store.allExternal()).thenReturn(List.of(ext("Other", "http://unrelated.example",
                List.of("http://unrelated-alias.example"), "r")));
        when(syntax.parse(any(), eq("http://ns.example"))).thenReturn(parsedWithOneTriple());
        doAnswer(inv -> {
            requestId.set(inv.getArgument(3));
            return null;
        }).when(store).insertExternalConditional(any(), any(), any(), any());

        ExternalRow row = service.register(
                registration("Ext", "http://ns.example", List.of("http://a.example/x")), "alice");

        assertThat(row.name()).isEqualTo("Ext");
        assertThat(row.requestId()).isEqualTo(requestId.get());
        verify(store).insertExternalConditional(
                org.mockito.ArgumentMatchers.argThat(r -> r.iri().equals(Sparql.externalIri("Ext"))
                        && r.name().equals("Ext")
                        && r.namespaceUri().equals("http://ns.example")
                        && r.aliasUris().equals(List.of("http://a.example/x"))
                        && r.createdBy().equals("alice")),
                eq(new String(CONTENT, StandardCharsets.UTF_8)), any(), any());
    }

    @Test
    void registerReadBackMissingIs503() {
        when(store.findExternalIgnoreCase("Ext")).thenReturn(Optional.empty(), Optional.empty());
        when(store.allExternal()).thenReturn(List.of());
        when(syntax.parse(any(), any())).thenReturn(parsedWithOneTriple());
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.register(registration("Ext", "http://ns.example", List.of()), "alice"))
                .satisfies(ex -> assertProblem(ex, 503, Problems.BELGIF + "serviceUnavailable"));
    }

    @Test
    void registerLostRaceReportsTheConflictOfD147() {
        ExternalRow other = ext("Ext", "http://ns.example", List.of(), "other-request");
        // confirm: empty; read back: the other request's row; re-check: the row is there now
        when(store.findExternalIgnoreCase("Ext"))
                .thenReturn(Optional.empty(), Optional.of(other), Optional.of(other));
        when(store.allExternal()).thenReturn(List.of());
        when(syntax.parse(any(), any())).thenReturn(parsedWithOneTriple());
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.register(registration("Ext", "http://ns.example", List.of()), "alice"))
                .satisfies(ex -> {
                    assertProblem(ex, 409, Problems.SIMPL + "conflict");
                    assertThat(ex.getDetail()).contains("name 'Ext'");
                });
    }

    @Test
    void registerLostRaceWithoutConflictIs503() {
        ExternalRow other = ext("Ext", "http://ns.example", List.of(), "other-request");
        // confirm: empty; read back: the other request's row; re-check: nothing found, no conflict
        when(store.findExternalIgnoreCase("Ext"))
                .thenReturn(Optional.empty(), Optional.of(other), Optional.empty());
        when(store.allExternal()).thenReturn(List.of());
        when(syntax.parse(any(), any())).thenReturn(parsedWithOneTriple());
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.register(registration("Ext", "http://ns.example", List.of()), "alice"))
                .satisfies(ex -> assertProblem(ex, 503, Problems.BELGIF + "serviceUnavailable"));
    }

    // ------------------------------------------------------------ delete

    @Test
    void deleteRemovesTheRow() {
        ExternalRow row = ext("Ext", "http://ns.example", List.of(), "r");
        when(store.findExternal("Ext")).thenReturn(Optional.of(row));
        service.delete("Ext");
        verify(store).deleteExternal(row.iri());
    }

    @Test
    void deleteMissingIs404() {
        when(store.findExternal("Ext")).thenReturn(Optional.empty());
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.delete("Ext"))
                .satisfies(ex -> assertProblem(ex, 404, Problems.BELGIF + "resourceNotFound"));
        verify(store, never()).deleteExternal(any());
    }
}
