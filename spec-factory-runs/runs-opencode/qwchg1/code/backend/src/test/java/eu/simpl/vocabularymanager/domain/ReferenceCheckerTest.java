package eu.simpl.vocabularymanager.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import eu.simpl.vocabularymanager.TestSupport;
import eu.simpl.vocabularymanager.store.StoreModels.ReferenceRow;
import eu.simpl.vocabularymanager.store.VocabularyRepository;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ReferenceCheckerTest {

    private static final String CONTENT = TestSupport.CONTENT_BASE + "/content/";
    private static final String BASE = CONTENT + "Own/versions/1";

    private final VocabularyRepository repository = mock(VocabularyRepository.class);

    private static TurtleDocument doc(String turtle) {
        return TurtleDocument.parse(turtle.getBytes(StandardCharsets.UTF_8), BASE);
    }

    private static ValidationResult check(TurtleDocument doc, VocabularyRepository repository, String ownName) {
        ValidationResult result = new ValidationResult();
        ReferenceChecker.checkReferences(doc, TestSupport.CONTENT_BASE, ownName, repository, result);
        return result;
    }

    @Test
    void noPrefixesMeansNoStoreCall() {
        TurtleDocument doc = doc("<http://example.com/A> <http://example.com/B> <http://example.com/C> .\n");
        ValidationResult result = check(doc, repository, "Own");
        assertFalse(result.hasErrors());
        assertTrue(result.warnings().isEmpty());
        verifyNoInteractions(repository);
    }

    @Test
    void internalLatestReferenceToActiveVocabularyIsFine() {
        TurtleDocument doc = doc("@prefix o: <" + CONTENT + "OtherVocab/> .\no:A a o:B .\n");
        when(repository.referenceCheck(anyList(), anyList()))
                .thenReturn(List.of(
                        new ReferenceRow("OtherVocab", "ACTIVE", 2, 1, "DEPRECATED", null),
                        new ReferenceRow("OtherVocab", "ACTIVE", 2, 2, "ACTIVE", null)));
        ValidationResult result = check(doc, repository, "Own");
        assertFalse(result.hasErrors());
        assertTrue(result.warnings().isEmpty());
        ArgumentCaptor<List<String>> names = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<List<String>> keys = ArgumentCaptor.forClass(List.class);
        verify(repository).referenceCheck(names.capture(), keys.capture());
        assertEquals(List.of("OtherVocab"), names.getValue());
        assertEquals(List.of(), keys.getValue());
    }

    @Test
    void deprecatedLatestVersionBlocksWithLatestActiveHint() {
        TurtleDocument doc = doc("@prefix o: <" + CONTENT + "OtherVocab/> .\no:A a o:B .\n");
        when(repository.referenceCheck(anyList(), anyList()))
                .thenReturn(List.of(
                        new ReferenceRow("OtherVocab", "ACTIVE", 2, 1, "ACTIVE", null),
                        new ReferenceRow("OtherVocab", "ACTIVE", 2, 2, "DEPRECATED", null)));
        ValidationResult result = check(doc, repository, "Own");
        assertTrue(result.hasErrors());
        assertTrue(result.warnings().isEmpty());
        assertEquals(1, result.issues().size());
        ValidationResult.Issue issue = result.issues().get(0);
        assertTrue(issue.detail().contains("version 2 is deprecated"));
        assertTrue(issue.detail().contains("Use version 1, the latest ACTIVE version."));
    }

    @Test
    void deprecatedVocabularyBlocks() {
        TurtleDocument doc = doc("@prefix o: <" + CONTENT + "OtherVocab/> .\no:A a o:B .\n");
        when(repository.referenceCheck(anyList(), anyList()))
                .thenReturn(List.of(new ReferenceRow("OtherVocab", "DEPRECATED", 1, 1, "ACTIVE", null)));
        ValidationResult result = check(doc, repository, "Own");
        assertTrue(result.hasErrors());
        assertEquals(1, result.issues().size());
        assertTrue(result.issues().get(0).detail().contains("The vocabulary 'OtherVocab' is deprecated."));
    }

    @Test
    void deprecatedVersionWithoutActiveAlternativeBlocksPlainly() {
        TurtleDocument doc = doc("@prefix o: <" + CONTENT + "OtherVocab/versions/1> .\no:A a o:B .\n");
        when(repository.referenceCheck(anyList(), anyList()))
                .thenReturn(List.of(new ReferenceRow("OtherVocab", "ACTIVE", 1, 1, "DEPRECATED", null)));
        ValidationResult result = check(doc, repository, "Own");
        assertTrue(result.hasErrors());
        assertEquals(1, result.issues().size());
        assertFalse(result.issues().get(0).detail().contains("Use version"));
    }

    @Test
    void missingVocabularyIsAnError() {
        TurtleDocument doc = doc("@prefix o: <" + CONTENT + "Gone/> .\no:A a o:B .\n");
        when(repository.referenceCheck(anyList(), anyList())).thenReturn(List.of());
        ValidationResult result = check(doc, repository, "Own");
        assertEquals(1, result.issues().size());
        assertEquals(
                "Referenced internal vocabulary 'Gone' does not exist.",
                result.issues().get(0).detail());
    }

    @Test
    void missingVersionIsAnError() {
        TurtleDocument doc = doc("@prefix o: <" + CONTENT + "Gone/versions/3> .\no:A a o:B .\n");
        when(repository.referenceCheck(anyList(), anyList())).thenReturn(List.of());
        ValidationResult result = check(doc, repository, "Own");
        assertEquals(1, result.issues().size());
        assertEquals(
                "Referenced internal vocabulary 'Gone' version 3 does not exist.",
                result.issues().get(0).detail());
    }

    @Test
    void existingVocabularyWithMissingVersionIsAnError() {
        TurtleDocument doc = doc("@prefix o: <" + CONTENT + "OtherVocab/versions/5> .\no:A a o:B .\n");
        when(repository.referenceCheck(anyList(), anyList()))
                .thenReturn(List.of(
                        new ReferenceRow("OtherVocab", "ACTIVE", 2, 1, "ACTIVE", null),
                        new ReferenceRow("OtherVocab", "ACTIVE", 2, 2, "ACTIVE", null)));
        ValidationResult result = check(doc, repository, "Own");
        assertEquals(1, result.issues().size());
        assertEquals(
                "Referenced internal vocabulary 'OtherVocab' version 5 does not exist.",
                result.issues().get(0).detail());
    }

    @Test
    void versionThatIsNotAPositiveIntegerIsAnErrorWithTheTextAsGiven() {
        TurtleDocument doc = doc("@prefix o: <" + CONTENT + "OtherVocab/versions/abc> .\no:A a o:B .\n");
        ValidationResult result = check(doc, repository, "Own");
        assertEquals(1, result.issues().size());
        assertEquals(
                "Referenced internal vocabulary 'OtherVocab' version abc does not exist.",
                result.issues().get(0).detail());
        verifyNoInteractions(repository);
    }

    @Test
    void zeroVersionIsAnError() {
        TurtleDocument doc = doc("@prefix o: <" + CONTENT + "OtherVocab/versions/0> .\no:A a o:B .\n");
        ValidationResult result = check(doc, repository, "Own");
        assertEquals(1, result.issues().size());
        verifyNoInteractions(repository);
    }

    @Test
    void referencesToTheOwnVocabularyAreIgnored() {
        TurtleDocument doc = doc("@prefix o: <" + CONTENT + "Own/> .\no:A a o:B .\n");
        ValidationResult result = check(doc, repository, "Own");
        assertFalse(result.hasErrors());
        assertTrue(result.warnings().isEmpty());
        verifyNoInteractions(repository);
    }

    @Test
    void unregisteredExternalNamespaceWarns() {
        TurtleDocument doc = doc(
                "@prefix ex: <http://example.com/ns#> .\n" + "<http://other.example/A> a <http://other.example/B> .\n");
        when(repository.referenceCheck(anyList(), anyList())).thenReturn(List.of());
        ValidationResult result = check(doc, repository, "Own");
        assertFalse(result.hasErrors());
        assertEquals(1, result.warnings().size());
        ValidationResult.Warning warning = result.warnings().get(0);
        assertEquals("externalReferenceSkipped", warning.code());
        assertTrue(warning.description().contains("http://example.com/ns#"));
        ArgumentCaptor<List<String>> keys = ArgumentCaptor.forClass(List.class);
        verify(repository).referenceCheck(anyList(), keys.capture());
        assertEquals(List.of("http://example.com/ns"), keys.getValue());
    }

    @Test
    void registeredExternalNamespaceDoesNotWarn() {
        TurtleDocument doc = doc(
                "@prefix ex: <http://example.com/ns#> .\n" + "<http://other.example/A> a <http://other.example/B> .\n");
        when(repository.referenceCheck(anyList(), anyList()))
                .thenReturn(List.of(new ReferenceRow(null, null, null, null, null, "http://example.com/ns")));
        ValidationResult result = check(doc, repository, "Own");
        assertTrue(result.warnings().isEmpty());
    }

    @Test
    void w3cNamespacesAreNeverChecked() {
        TurtleDocument doc = doc("@prefix rdf: <http://www.w3.org/1999/02/22-rdf-syntax-ns#> .\n"
                + "<http://other.example/A> a <http://other.example/B> .\n");
        ValidationResult result = check(doc, repository, "Own");
        assertTrue(result.warnings().isEmpty());
        verifyNoInteractions(repository);
    }

    @Test
    void ownNamespaceIsNotAnExternalReference() {
        TurtleDocument doc = doc("@prefix ex: <http://example.com/ns#> .\nex:A a ex:B .\n");
        ValidationResult result = check(doc, repository, "Own");
        assertTrue(result.warnings().isEmpty());
        verifyNoInteractions(repository);
    }

    @Test
    void ownNamespaceMatchAlsoWorksOnTheNormalizedForm() {
        TurtleDocument doc = doc("@prefix ex: <http://example.com/ns> .\n"
                + "<http://example.com/nsA> <http://example.com/p> <http://example.com/o> .\n");
        ValidationResult result = check(doc, repository, "Own");
        assertTrue(result.warnings().isEmpty());
        verifyNoInteractions(repository);
    }

    @Test
    void contentPathWithInvalidNameIsTreatedAsExternal() {
        TurtleDocument doc = doc(
                "@prefix b: <" + CONTENT + "lower/> .\n" + "<http://other.example/A> a <http://other.example/B> .\n");
        when(repository.referenceCheck(anyList(), anyList())).thenReturn(List.of());
        ValidationResult result = check(doc, repository, "Own");
        assertEquals(1, result.warnings().size());
        assertEquals("externalReferenceSkipped", result.warnings().get(0).code());
    }

    @Test
    void contentPathWithoutNameIsTreatedAsExternal() {
        TurtleDocument doc =
                doc("@prefix b: <" + CONTENT + "> .\n" + "<http://other.example/A> a <http://other.example/B> .\n");
        when(repository.referenceCheck(anyList(), anyList())).thenReturn(List.of());
        ValidationResult result = check(doc, repository, "Own");
        assertEquals(1, result.warnings().size());
    }

    @Test
    void furtherPathUnderTheNameMeansLatestVersion() {
        TurtleDocument doc = doc("@prefix o: <" + CONTENT + "OtherVocab/extra/path> .\no:A a o:B .\n");
        when(repository.referenceCheck(anyList(), anyList()))
                .thenReturn(List.of(new ReferenceRow("OtherVocab", "ACTIVE", 4, 4, "ACTIVE", null)));
        ValidationResult result = check(doc, repository, "Own");
        assertFalse(result.hasErrors());
        ArgumentCaptor<List<String>> names = ArgumentCaptor.forClass(List.class);
        verify(repository).referenceCheck(names.capture(), anyList());
        assertEquals(List.of("OtherVocab"), names.getValue());
    }

    @Test
    void versionSegmentStopsAtTheFirstDelimiter() {
        TurtleDocument doc = doc("@prefix o: <" + CONTENT + "OtherVocab/versions/2#frag> .\no:A a o:B .\n");
        when(repository.referenceCheck(anyList(), anyList()))
                .thenReturn(List.of(
                        new ReferenceRow("OtherVocab", "ACTIVE", 2, 1, "ACTIVE", null),
                        new ReferenceRow("OtherVocab", "ACTIVE", 2, 2, "ACTIVE", null)));
        ValidationResult result = check(doc, repository, "Own");
        assertFalse(result.hasErrors());
    }

    @Test
    void oneStoreCallForInternalAndExternalReferences() {
        TurtleDocument doc = doc("@prefix o: <" + CONTENT + "OtherVocab/> .\n"
                + "@prefix ex: <http://example.com/ns#> .\n"
                + "<http://other.example/A> o:p ex:B .\n");
        when(repository.referenceCheck(anyList(), anyList()))
                .thenReturn(List.of(
                        new ReferenceRow("OtherVocab", "ACTIVE", 1, 1, "ACTIVE", null),
                        new ReferenceRow(null, null, null, null, null, "http://example.com/ns")));
        ValidationResult result = check(doc, repository, "Own");
        assertFalse(result.hasErrors());
        assertTrue(result.warnings().isEmpty());
        ArgumentCaptor<List<String>> names = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<List<String>> keys = ArgumentCaptor.forClass(List.class);
        verify(repository).referenceCheck(names.capture(), keys.capture());
        assertEquals(List.of("OtherVocab"), names.getValue());
        assertEquals(List.of("http://example.com/ns"), keys.getValue());
    }

    @Test
    void deprecatedVersionIssueHasPrefixLocation() {
        TurtleDocument doc = doc("@prefix o: <" + CONTENT + "OtherVocab/versions/1> .\no:A a o:B .\n");
        when(repository.referenceCheck(anyList(), anyList()))
                .thenReturn(List.of(
                        new ReferenceRow("OtherVocab", "ACTIVE", 2, 1, "DEPRECATED", null),
                        new ReferenceRow("OtherVocab", "ACTIVE", 2, 2, "ACTIVE", null)));
        ValidationResult result = check(doc, repository, "Own");
        assertTrue(result.hasErrors());
        assertEquals(1, result.issues().size());
        assertTrue(result.issues().get(0).location().startsWith("prefix 'o' -> '"));
    }

    @Test
    void deprecatedAndMissingReferencesAreReportedTogether() {
        TurtleDocument doc = doc("@prefix o: <" + CONTENT + "Gone/versions/7> .\n"
                + "@prefix p: <" + CONTENT + "OldVocab/> .\n"
                + "o:A a o:B .\np:C a p:D .\n");
        when(repository.referenceCheck(anyList(), anyList()))
                .thenReturn(List.of(
                        new ReferenceRow("OldVocab", "ACTIVE", 2, 1, "ACTIVE", null),
                        new ReferenceRow("OldVocab", "ACTIVE", 2, 2, "DEPRECATED", null)));
        ValidationResult result = check(doc, repository, "Own");
        assertTrue(result.hasErrors());
        assertEquals(2, result.issues().size());
        assertTrue(result.issues().stream().anyMatch(issue -> issue.detail()
                .equals("Referenced internal vocabulary 'Gone' version 7 does not exist.")));
        assertTrue(result.issues().stream().anyMatch(issue -> issue.detail()
                .startsWith("Referenced internal vocabulary 'OldVocab' version 2 is deprecated.")));
        assertTrue(result.warnings().isEmpty());
    }

    @Test
    void referenceToTheOwnDeprecatedVocabularyStaysIgnored() {
        TurtleDocument doc = doc("@prefix o: <" + CONTENT + "Own/versions/1> .\no:A a o:B .\n");
        ValidationResult result = check(doc, repository, "Own");
        assertFalse(result.hasErrors());
        assertTrue(result.warnings().isEmpty());
        verifyNoInteractions(repository);
    }
}
