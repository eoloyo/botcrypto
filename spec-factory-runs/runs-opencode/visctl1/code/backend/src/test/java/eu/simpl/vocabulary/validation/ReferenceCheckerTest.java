package eu.simpl.vocabulary.validation;

import static org.assertj.core.api.Assertions.assertThat;

import eu.simpl.vocabulary.problem.Issue;
import eu.simpl.vocabulary.problem.Problems;
import eu.simpl.vocabulary.store.Rows.ReferenceData;
import eu.simpl.vocabulary.store.Rows.VocabRef;
import eu.simpl.vocabulary.store.Rows.VersionRef;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.jena.graph.NodeFactory;
import org.apache.jena.graph.Triple;
import org.junit.jupiter.api.Test;

class ReferenceCheckerTest {

    private static final String CONTENT_BASE = "https://authority.example/vocabulary-manager";
    private static final String CONTENT_PREFIX = CONTENT_BASE + "/content/";
    private static final String CURRENT = "Current";
    private static final String BASE = CONTENT_PREFIX + CURRENT + "/versions/1";

    private final ReferenceChecker checker = new ReferenceChecker();

    private final ReferenceData data = new ReferenceData(Map.of(
            "Other", new VocabRef("ACTIVE", List.of(
                    new VersionRef(1, "ACTIVE"),
                    new VersionRef(2, "DEPRECATED"))),
            "Gone", new VocabRef("DEPRECATED", List.of(new VersionRef(1, "DEPRECATED"))),
            "Old", new VocabRef("ACTIVE", List.of(new VersionRef(1, "DEPRECATED"))),
            "NoVers", new VocabRef("ACTIVE", List.of()),
            "Pad", new VocabRef("ACTIVE", List.of(new VersionRef(7, "ACTIVE"))),
            "Retired", new VocabRef("DEPRECATED", List.of(
                    new VersionRef(1, "ACTIVE"),
                    new VersionRef(2, "ACTIVE")))),
            Set.of("http://external.example/ns", "http://registered.example/ns/"));

    private static TurtleSyntax.PrefixDecl prefix(String name, String namespace) {
        return new TurtleSyntax.PrefixDecl(name, namespace);
    }

    private ReferenceChecker.Result check(List<TurtleSyntax.PrefixDecl> prefixes) {
        return checker.check(new TurtleSyntax.Parsed(List.of(), prefixes), BASE, CURRENT, CONTENT_BASE, data);
    }

    private ReferenceChecker.Result check(List<TurtleSyntax.PrefixDecl> prefixes, List<Triple> triples) {
        return checker.check(new TurtleSyntax.Parsed(triples, prefixes), BASE, CURRENT, CONTENT_BASE, data);
    }

    private static void assertReferenceError(Issue issue, String detail, String location) {
        assertThat(issue.type()).isEqualTo(Problems.INVALID_INPUT);
        assertThat(issue.in()).isEqualTo("body");
        assertThat(issue.name()).isEqualTo("vocabularyFile");
        assertThat(issue.detail()).isEqualTo(detail);
        assertThat(issue.location()).isEqualTo(location);
    }

    @Test
    void noPrefixesMeansNoErrorsAndNoWarnings() {
        ReferenceChecker.Result result = check(List.of());

        assertThat(result.errors()).isEmpty();
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void internalReferenceToALatestDeprecatedVersionWarns() {
        ReferenceChecker.Result result = check(List.of(prefix("o", CONTENT_PREFIX + "Other#")));

        assertThat(result.errors()).isEmpty();
        assertThat(result.warnings()).hasSize(1);
        ReferenceChecker.Warning warning = result.warnings().get(0);
        assertThat(warning.code()).isEqualTo("deprecatedVocabularyReference");
        assertThat(warning.description()).isEqualTo("Referenced internal vocabulary 'Other' version 2"
                + " is deprecated. Use version 1, the latest ACTIVE version.");
        assertThat(warning.location()).isEqualTo("prefix 'o' -> '" + CONTENT_PREFIX + "Other#'");
    }

    @Test
    void internalReferenceToAnExplicitActiveVersionIsFine() {
        ReferenceChecker.Result result =
                check(List.of(prefix("o", CONTENT_PREFIX + "Other/versions/1#")));

        assertThat(result.errors()).isEmpty();
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void internalReferenceToAnExplicitDeprecatedVersionWarns() {
        ReferenceChecker.Result result =
                check(List.of(prefix("o", CONTENT_PREFIX + "Other/versions/2#")));

        assertThat(result.errors()).isEmpty();
        assertThat(result.warnings()).hasSize(1);
        assertThat(result.warnings().get(0).description()).isEqualTo(
                "Referenced internal vocabulary 'Other' version 2 is deprecated."
                        + " Use version 1, the latest ACTIVE version.");
    }

    @Test
    void internalReferenceToAMissingVersionIsAnError() {
        ReferenceChecker.Result result =
                check(List.of(prefix("o", CONTENT_PREFIX + "Other/versions/9#")));

        assertThat(result.warnings()).isEmpty();
        assertThat(result.errors()).hasSize(1);
        assertReferenceError(result.errors().get(0),
                "Referenced internal vocabulary 'Other' version 9 does not exist.",
                "prefix 'o' -> '" + CONTENT_PREFIX + "Other/versions/9#'");
    }

    @Test
    void internalReferenceWithANonNumericVersionIsAnError() {
        ReferenceChecker.Result result =
                check(List.of(prefix("o", CONTENT_PREFIX + "Other/versions/abc#")));

        assertThat(result.errors()).hasSize(1);
        assertReferenceError(result.errors().get(0),
                "Referenced internal vocabulary 'Other' version abc does not exist.",
                "prefix 'o' -> '" + CONTENT_PREFIX + "Other/versions/abc#'");
    }

    @Test
    void internalReferenceWithVersionZeroIsAnError() {
        // A version must be a positive integer, so 0 is reported as given.
        ReferenceChecker.Result result =
                check(List.of(prefix("o", CONTENT_PREFIX + "Other/versions/0#")));

        assertThat(result.errors()).hasSize(1);
        assertThat(result.errors().get(0).detail())
                .isEqualTo("Referenced internal vocabulary 'Other' version 0 does not exist.");
    }

    @Test
    void internalReferenceWithAnOverflowingVersionIsAnError() {
        ReferenceChecker.Result result =
                check(List.of(prefix("o", CONTENT_PREFIX + "Other/versions/99999999999#")));

        assertThat(result.errors()).hasSize(1);
        assertThat(result.errors().get(0).detail())
                .isEqualTo("Referenced internal vocabulary 'Other' version 99999999999 does not exist.");
    }

    @Test
    void internalReferenceWithAnEmptyVersionSegmentIsAnError() {
        ReferenceChecker.Result result =
                check(List.of(prefix("o", CONTENT_PREFIX + "Other/versions/#")));

        assertThat(result.errors()).hasSize(1);
        assertThat(result.errors().get(0).detail())
                .isEqualTo("Referenced internal vocabulary 'Other' version  does not exist.");
    }

    @Test
    void internalReferenceWithALeadingZeroVersionResolvesToThatVersion() {
        ReferenceChecker.Result result =
                check(List.of(prefix("p", CONTENT_PREFIX + "Pad/versions/007#")));

        assertThat(result.errors()).isEmpty();
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void versionSegmentWithATrailingPathKeepsTheLeadingDigits() {
        // /versions/2/extra# refers to version 2.
        ReferenceChecker.Result result =
                check(List.of(prefix("o", CONTENT_PREFIX + "Other/versions/2/extra#")));

        assertThat(result.errors()).isEmpty();
        assertThat(result.warnings()).hasSize(1);
        assertThat(result.warnings().get(0).description()).isEqualTo(
                "Referenced internal vocabulary 'Other' version 2 is deprecated."
                        + " Use version 1, the latest ACTIVE version.");
    }

    @Test
    void versionSegmentWithoutHashOrSlashIsParsedWhole() {
        ReferenceChecker.Result result =
                check(List.of(prefix("o", CONTENT_PREFIX + "Other/versions/1")));

        assertThat(result.errors()).isEmpty();
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void versionWithMoreDigitsThanALongIsAnError() {
        // Digits only, but too large even for a long: fitsInt fails with a NumberFormatException.
        String huge = "12345678901234567890123";
        ReferenceChecker.Result result =
                check(List.of(prefix("o", CONTENT_PREFIX + "Other/versions/" + huge + "#")));

        assertThat(result.errors()).hasSize(1);
        assertThat(result.errors().get(0).detail())
                .isEqualTo("Referenced internal vocabulary 'Other' version " + huge + " does not exist.");
    }

    @Test
    void internalReferenceToAnUnknownVocabularyIsAnError() {
        ReferenceChecker.Result result = check(List.of(prefix("m", CONTENT_PREFIX + "Missing#")));

        assertThat(result.errors()).hasSize(1);
        assertReferenceError(result.errors().get(0),
                "Referenced internal vocabulary 'Missing' does not exist.",
                "prefix 'm' -> '" + CONTENT_PREFIX + "Missing#'");
    }

    @Test
    void internalReferenceToAnUnknownVocabularyWithVersionIsAnError() {
        ReferenceChecker.Result result =
                check(List.of(prefix("m", CONTENT_PREFIX + "Missing/versions/3#")));

        assertThat(result.errors()).hasSize(1);
        assertReferenceError(result.errors().get(0),
                "Referenced internal vocabulary 'Missing' version 3 does not exist.",
                "prefix 'm' -> '" + CONTENT_PREFIX + "Missing/versions/3#'");
    }

    @Test
    void referenceToTheVocabularyBeingCreatedIsIgnored() {
        ReferenceChecker.Result result = check(List.of(prefix("c", CONTENT_PREFIX + "Current#")));

        assertThat(result.errors()).isEmpty();
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void internalNameBreakingThePatternIsTreatedAsExternal() {
        ReferenceChecker.Result result = check(List.of(
                prefix("l", CONTENT_PREFIX + "lower#"),
                prefix("d", CONTENT_PREFIX + "My-Vocab#")));

        assertThat(result.errors()).isEmpty();
        assertThat(result.warnings()).hasSize(2);
        assertThat(result.warnings().get(0).code()).isEqualTo("externalReferenceSkipped");
        assertThat(result.warnings().get(0).description()).isEqualTo("Cannot resolve external namespace '"
                + CONTENT_PREFIX + "lower#' because no cached external vocabulary is registered.");
        assertThat(result.warnings().get(0).location())
                .isEqualTo("prefix 'l' -> '" + CONTENT_PREFIX + "lower#'");
        assertThat(result.warnings().get(1).location())
                .isEqualTo("prefix 'd' -> '" + CONTENT_PREFIX + "My-Vocab#'");
    }

    @Test
    void emptyInternalNameIsTreatedAsExternal() {
        ReferenceChecker.Result result = check(List.of(prefix("e", CONTENT_PREFIX)));

        assertThat(result.errors()).isEmpty();
        assertThat(result.warnings()).hasSize(1);
        assertThat(result.warnings().get(0).description()).isEqualTo("Cannot resolve external namespace '"
                + CONTENT_PREFIX + "' because no cached external vocabulary is registered.");
    }

    @Test
    void unknownExternalNamespaceWarns() {
        ReferenceChecker.Result result = check(List.of(prefix("x", "http://unknown.example/ns#")));

        assertThat(result.errors()).isEmpty();
        assertThat(result.warnings()).hasSize(1);
        ReferenceChecker.Warning warning = result.warnings().get(0);
        assertThat(warning.code()).isEqualTo("externalReferenceSkipped");
        assertThat(warning.description()).isEqualTo("Cannot resolve external namespace "
                + "'http://unknown.example/ns#' because no cached external vocabulary is registered.");
        assertThat(warning.location()).isEqualTo("prefix 'x' -> 'http://unknown.example/ns#'");
    }

    @Test
    void registeredExternalNamespaceIsSkipped() {
        ReferenceChecker.Result result = check(List.of(prefix("x", "http://external.example/ns#")));

        assertThat(result.errors()).isEmpty();
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void registeredExternalNamespaceMatchesAfterNormalization() {
        // The registered URI ends with a slash, the declared one does not.
        ReferenceChecker.Result result = check(List.of(prefix("x", "http://registered.example/ns")));

        assertThat(result.errors()).isEmpty();
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void w3cNamespacesAreSkipped() {
        ReferenceChecker.Result result = check(List.of(
                prefix("skos", "http://www.w3.org/2004/02/skos/core#"),
                prefix("rdf", "http://www.w3.org/1999/02/22-rdf-syntax-ns#"),
                prefix("owl", "http://www.w3.org/2002/07/owl#")));

        assertThat(result.errors()).isEmpty();
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void theVocabularysOwnNamespaceIsSkipped() {
        Triple triple = Triple.create(
                NodeFactory.createURI("http://example.org/own#s"),
                NodeFactory.createURI("http://example.org/own#p"),
                NodeFactory.createURI("http://example.org/own$o"));
        Triple blankSubject = Triple.create(
                NodeFactory.createBlankNode("b"),
                NodeFactory.createURI("http://example.org/own#p"),
                NodeFactory.createURI("http://example.org/own$o"));

        ReferenceChecker.Result result = check(List.of(
                prefix("own", "http://example.org/own#"),
                prefix("other", "http://example.org/other#")), List.of(triple, blankSubject));

        assertThat(result.errors()).isEmpty();
        assertThat(result.warnings()).hasSize(1);
        assertThat(result.warnings().get(0).location())
                .isEqualTo("prefix 'other' -> 'http://example.org/other#'");
    }

    @Test
    void eachDistinctNamespaceIsCheckedOnceWithTheFirstDeclaration() {
        ReferenceChecker.Result result = check(List.of(
                prefix("a", "http://unknown.example/ns#"),
                prefix("b", "http://unknown.example/ns#")));

        assertThat(result.errors()).isEmpty();
        assertThat(result.warnings()).hasSize(1);
        assertThat(result.warnings().get(0).location())
                .isEqualTo("prefix 'a' -> 'http://unknown.example/ns#'");
    }

    @Test
    void deprecatedVocabularyStatusAddsItsOwnSentence() {
        ReferenceChecker.Result result = check(List.of(prefix("g", CONTENT_PREFIX + "Gone#")));

        assertThat(result.errors()).isEmpty();
        assertThat(result.warnings()).hasSize(1);
        assertThat(result.warnings().get(0).description()).isEqualTo(
                "Referenced internal vocabulary 'Gone' version 1 is deprecated."
                        + " The vocabulary 'Gone' is deprecated.");
    }

    @Test
    void deprecatedVocabularyWithAnActiveTargetVersionStillWarns() {
        // The referenced version itself is ACTIVE, but the vocabulary is DEPRECATED.
        ReferenceChecker.Result result = check(List.of(prefix("r", CONTENT_PREFIX + "Retired#")));

        assertThat(result.errors()).isEmpty();
        assertThat(result.warnings()).hasSize(1);
        assertThat(result.warnings().get(0).description()).isEqualTo(
                "Referenced internal vocabulary 'Retired' version 2 is deprecated."
                        + " The vocabulary 'Retired' is deprecated.");
    }

    @Test
    void deprecatedVersionWithoutAnActiveAlternativeHasNoUseVersionHint() {
        ReferenceChecker.Result result = check(List.of(prefix("o", CONTENT_PREFIX + "Old#")));

        assertThat(result.errors()).isEmpty();
        assertThat(result.warnings()).hasSize(1);
        assertThat(result.warnings().get(0).description())
                .isEqualTo("Referenced internal vocabulary 'Old' version 1 is deprecated.");
    }

    @Test
    void vocabularyWithoutVersionsIsAcceptedSilently() {
        ReferenceChecker.Result result = check(List.of(prefix("n", CONTENT_PREFIX + "NoVers#")));

        assertThat(result.errors()).isEmpty();
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void remainderThatIsNotAVersionSegmentUsesTheLatestVersion() {
        ReferenceChecker.Result result =
                check(List.of(prefix("o", CONTENT_PREFIX + "Other/stuff#")));

        assertThat(result.errors()).isEmpty();
        assertThat(result.warnings()).hasSize(1);
        assertThat(result.warnings().get(0).description()).isEqualTo(
                "Referenced internal vocabulary 'Other' version 2 is deprecated."
                        + " Use version 1, the latest ACTIVE version.");
        assertThat(result.warnings().get(0).location())
                .isEqualTo("prefix 'o' -> '" + CONTENT_PREFIX + "Other/stuff#'");
    }

    @Test
    void normalizeRemovesOneTrailingHashOrSlash() {
        assertThat(ReferenceChecker.normalize("http://x/#")).isEqualTo("http://x/");
        assertThat(ReferenceChecker.normalize("http://x/")).isEqualTo("http://x");
        assertThat(ReferenceChecker.normalize("http://x")).isEqualTo("http://x");
        assertThat(ReferenceChecker.normalize(null)).isNull();
    }

    @Test
    void resolveResolvesRelativeNamespacesAgainstTheBaseIri() {
        assertThat(ReferenceChecker.resolve("http://ex.org/a/b", "c#d"))
                .isEqualTo("http://ex.org/a/c#d");
        assertThat(ReferenceChecker.resolve("http://ex.org/a/b", "http://other.org/x"))
                .isEqualTo("http://other.org/x");
    }

    @Test
    void resolveFallsBackToTheDeclaredNamespaceWhenItIsNotAValidUri() {
        assertThat(ReferenceChecker.resolve("http://ex.org/a/b", "http://exa mple/x"))
                .isEqualTo("http://exa mple/x");
    }
}
