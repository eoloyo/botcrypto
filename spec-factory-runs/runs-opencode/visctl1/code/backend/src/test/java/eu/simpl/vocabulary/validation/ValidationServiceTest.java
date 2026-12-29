package eu.simpl.vocabulary.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import eu.simpl.vocabulary.problem.Issue;
import eu.simpl.vocabulary.problem.ProblemException;
import eu.simpl.vocabulary.problem.Problems;
import eu.simpl.vocabulary.store.Rows.ReferenceData;
import eu.simpl.vocabulary.store.Rows.VocabRef;
import eu.simpl.vocabulary.store.Rows.VersionRef;
import eu.simpl.vocabulary.store.StoreClient;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ValidationServiceTest {

    private static final String CONTENT_BASE = "https://authority.example/vocabulary-manager";
    private static final String CURRENT = "Current";
    private static final String BASE = CONTENT_BASE + "/content/" + CURRENT + "/versions/1";

    private final StoreClient store = mock(StoreClient.class);
    private final ValidationService service = new ValidationService(
            new TurtleSyntax(), new SemanticValidator(), new ReferenceChecker(), store);

    private static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static ReferenceData emptyData() {
        return new ReferenceData(Map.of(), Set.of());
    }

    /** A file with the given number of S1 violations (literal object of an object property). */
    private static String s1Violations(int count) {
        StringBuilder sb = new StringBuilder();
        sb.append("@prefix ex: <http://example.org/> .\n");
        sb.append("ex:p a <http://www.w3.org/2002/07/owl#ObjectProperty> .\n");
        for (int i = 0; i < count; i++) {
            sb.append("ex:s").append(i).append(" ex:p \"v").append(i).append("\" .\n");
        }
        return sb.toString();
    }

    @Test
    void syntaxErrorYieldsOneIssueAndSkipsTheStore() {
        ValidationService.Outcome outcome = service.validate(utf8(
                "@prefix ex: <http://example.org/> .\nex:s ex:p .\n"), BASE, CURRENT, CONTENT_BASE);

        assertThat(outcome.issues()).hasSize(1);
        Issue issue = outcome.issues().get(0);
        assertThat(issue.type()).isEqualTo(Problems.INVALID_INPUT);
        assertThat(issue.in()).isEqualTo("body");
        assertThat(issue.name()).isEqualTo("vocabularyFile");
        assertThat(issue.detail()).isEqualTo("Encountered invalid Turtle syntax.");
        assertThat(issue.location()).isEqualTo("line 2, column 11");
        assertThat(outcome.warnings()).isEmpty();
        assertThat(outcome.truncated()).isFalse();
        assertThat(outcome.hasErrors()).isTrue();
        verifyNoInteractions(store);
    }

    @Test
    void syntaxErrorWithoutColumnOmitsTheColumnFromTheLocation() {
        TurtleSyntax syntax = mock(TurtleSyntax.class);
        when(syntax.parse(any(byte[].class), any(String.class)))
                .thenThrow(new TurtleSyntax.SyntaxError(3, null, "boom"));
        ValidationService serviceWithMock = new ValidationService(
                syntax, new SemanticValidator(), new ReferenceChecker(), store);

        ValidationService.Outcome outcome =
                serviceWithMock.validate(utf8("x"), BASE, CURRENT, CONTENT_BASE);

        assertThat(outcome.issues()).hasSize(1);
        assertThat(outcome.issues().get(0).location()).isEqualTo("line 3");
        verifyNoInteractions(store);
    }

    @Test
    void validateOrThrowThrowsTheValidationProblemOnSemanticErrors() {
        when(store.referenceData(anyList())).thenReturn(emptyData());

        // Only a prefix declaration: no triples, so S6 fires.
        assertThatThrownBy(() -> service.validateOrThrow(
                utf8("@prefix ex: <http://example.org/> .\n"), BASE, CURRENT, CONTENT_BASE))
                .isInstanceOfSatisfying(ProblemException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(400);
                    assertThat(e.getType()).isEqualTo(Problems.BELGIF + "badRequest");
                    assertThat(e.getTitle()).isEqualTo("Bad Request");
                    assertThat(e.getDetail()).isEqualTo("The input message is incorrect");
                    assertThat(e.isTruncated()).isFalse();
                    assertThat(e.getIssues()).hasSize(1);
                    assertThat(e.getIssues().get(0).detail()).isEqualTo("Vocabulary contains no statements");
                    assertThat(e.getIssues().get(0).location()).isEqualTo("document");
                });
    }

    @Test
    void validateOrThrowReturnsTheWarningsOfACleanFile() {
        when(store.referenceData(anyList())).thenReturn(emptyData());

        List<ReferenceChecker.Warning> warnings = service.validateOrThrow(utf8(
                "@prefix ex: <http://example.org/own#> .\n"
                        + "@prefix ext: <http://unknown.example/ns#> .\n"
                        + "ex:s ex:p ext:o .\n"), BASE, CURRENT, CONTENT_BASE);

        assertThat(warnings).hasSize(1);
        assertThat(warnings.get(0).code()).isEqualTo("externalReferenceSkipped");
        assertThat(warnings.get(0).location()).isEqualTo("prefix 'ext' -> 'http://unknown.example/ns#'");
    }

    @Test
    void cleanFileHasNoErrors() {
        when(store.referenceData(anyList())).thenReturn(emptyData());

        ValidationService.Outcome outcome = service.validate(utf8(
                "@prefix ex: <http://example.org/own#> .\n"
                        + "ex:s ex:p ex:o .\n"), BASE, CURRENT, CONTENT_BASE);

        assertThat(outcome.issues()).isEmpty();
        assertThat(outcome.hasErrors()).isFalse();
        assertThat(outcome.truncated()).isFalse();
    }

    @Test
    void passesTheDistinctInternalNamesToTheOneStoreQuery() {
        when(store.referenceData(anyList())).thenReturn(emptyData());

        ValidationService.Outcome outcome = service.validate(utf8(
                "@prefix o: <" + CONTENT_BASE + "/content/Other#> .\n"
                        + "@prefix o2: <" + CONTENT_BASE + "/content/Other#> .\n"
                        + "@prefix c: <" + CONTENT_BASE + "/content/Current#> .\n"
                        + "@prefix l: <" + CONTENT_BASE + "/content/lower#> .\n"
                        + "@prefix e: <http://external.example/ns#> .\n"
                        + "@prefix x: <http://example.org/own#> .\n"
                        + "x:s x:p x:o .\n"), BASE, CURRENT, CONTENT_BASE);

        // Only the distinct, valid, other-vocabulary internal names go to the store.
        verify(store).referenceData(List.of("Other"));
        assertThat(outcome.issues())
                .anySatisfy(issue -> assertThat(issue.detail())
                        .isEqualTo("Referenced internal vocabulary 'Other' does not exist."));
    }

    @Test
    void internalNamesHandleSlashFormsAndDuplicateNames() {
        when(store.referenceData(anyList())).thenReturn(emptyData());

        service.validate(utf8(
                "@prefix a: <" + CONTENT_BASE + "/content/Other#> .\n"
                        + "@prefix b: <" + CONTENT_BASE + "/content/Other/versions/1#> .\n"
                        + "@prefix c: <" + CONTENT_BASE + "/content/Other/versions/2> .\n"
                        + "@prefix x: <http://example.org/own#> .\n"
                        + "x:s x:p x:o .\n"), BASE, CURRENT, CONTENT_BASE);

        // Hash form, slash form and slash form without hash all name the same vocabulary,
        // which is queried once.
        verify(store).referenceData(List.of("Other"));
    }

    @Test
    void referenceErrorsAreAppendedAfterTheSemanticIssues() {
        when(store.referenceData(anyList())).thenReturn(emptyData());

        ValidationService.Outcome outcome = service.validate(utf8(
                "@prefix ex: <http://example.org/> .\n"
                        + "@prefix o: <" + CONTENT_BASE + "/content/Missing#> .\n"
                        + "ex:p a <http://www.w3.org/2002/07/owl#ObjectProperty> .\n"
                        + "ex:s ex:p \"lit\" .\n"), BASE, CURRENT, CONTENT_BASE);

        assertThat(outcome.issues()).hasSize(2);
        assertThat(outcome.issues().get(0).detail()).isEqualTo("Literal value for object property");
        assertThat(outcome.issues().get(1).detail())
                .isEqualTo("Referenced internal vocabulary 'Missing' does not exist.");
    }

    @Test
    void deprecatedReferenceWarningFlowsThroughTheStoreData() {
        ReferenceData data = new ReferenceData(Map.of("Other",
                new VocabRef("ACTIVE", List.of(
                        new VersionRef(1, "ACTIVE"),
                        new VersionRef(2, "DEPRECATED")))),
                Set.of());
        when(store.referenceData(anyList())).thenReturn(data);

        ValidationService.Outcome outcome = service.validate(utf8(
                "@prefix o: <" + CONTENT_BASE + "/content/Other#> .\n"
                        + "@prefix x: <http://example.org/own#> .\n"
                        + "x:s x:p x:o .\n"), BASE, CURRENT, CONTENT_BASE);

        assertThat(outcome.issues()).isEmpty();
        assertThat(outcome.warnings()).hasSize(1);
        assertThat(outcome.warnings().get(0).code()).isEqualTo("deprecatedVocabularyReference");
        assertThat(outcome.warnings().get(0).description()).isEqualTo(
                "Referenced internal vocabulary 'Other' version 2 is deprecated."
                        + " Use version 1, the latest ACTIVE version.");
        verify(store).referenceData(List.of("Other"));
    }

    @Test
    void issuesAreTruncatedAtTheMaximum() {
        assertThat(ValidationService.MAX_ISSUES).isEqualTo(1000);
        when(store.referenceData(anyList())).thenReturn(emptyData());

        ValidationService.Outcome atLimit =
                service.validate(utf8(s1Violations(1000)), BASE, CURRENT, CONTENT_BASE);
        assertThat(atLimit.issues()).hasSize(1000);
        assertThat(atLimit.truncated()).isFalse();

        ValidationService.Outcome overLimit =
                service.validate(utf8(s1Violations(1001)), BASE, CURRENT, CONTENT_BASE);
        assertThat(overLimit.issues()).hasSize(1000);
        assertThat(overLimit.truncated()).isTrue();
        assertThat(overLimit.hasErrors()).isTrue();
    }

    @Test
    void validateOrThrowPropagatesTheTruncatedFlag() {
        when(store.referenceData(anyList())).thenReturn(emptyData());

        assertThatThrownBy(() -> service.validateOrThrow(
                utf8(s1Violations(1001)), BASE, CURRENT, CONTENT_BASE))
                .isInstanceOfSatisfying(ProblemException.class, e -> {
                    assertThat(e.isTruncated()).isTrue();
                    assertThat(e.getIssues()).hasSize(1000);
                });
    }
}
