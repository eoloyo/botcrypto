package eu.europa.ec.simpl.vocabularymanager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import eu.europa.ec.simpl.vocabularymanager.config.VocabularyManagerProperties;
import eu.europa.ec.simpl.vocabularymanager.store.ReferenceRepository;
import eu.europa.ec.simpl.vocabularymanager.validation.TurtleParser;
import eu.europa.ec.simpl.vocabularymanager.validation.ValidationModels;
import eu.europa.ec.simpl.vocabularymanager.validation.ValidationService;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ValidationServiceTest {
    private final VocabularyManagerProperties props = TestSupport.props();
    private ReferenceRepository refs;
    private ValidationService service;

    @BeforeEach
    void setUp() {
        refs = mock(ReferenceRepository.class);
        service = new ValidationService(new TurtleParser(), refs, props);
    }

    @Test
    void syntaxErrorsAndExternalValidation() {
        ValidationModels.SyntaxResult bad = service.parse("not turtle @".getBytes(), "http://base/");
        assertFalse(bad.valid());
        assertTrue(bad.syntaxError().location().startsWith("line "));
        assertTrue(bad.syntaxError().detail().startsWith("Encountered invalid Turtle syntax"));
        ValidationModels.SyntaxResult empty = service.parse("".getBytes(), "http://base/");
        assertTrue(empty.valid());
        assertTrue(empty.turtle().isEmpty());
        var emptyOutcome = service.validateExternal("".getBytes(), "http://example.org/");
        assertEquals(
                "Vocabulary contains no statements",
                emptyOutcome.errors().get(0).detail());
        assertEquals("document", emptyOutcome.errors().get(0).location());
        var invalidExternal = service.validateExternal("bad".getBytes(), "http://example.org/");
        assertTrue(invalidExternal.hasErrors());
        var goodExternal = service.validateExternal(
                "@prefix ex: <http://example.org/> .\nex:A a ex:B .\n".getBytes(), "http://example.org/");
        assertFalse(goodExternal.hasErrors());
        assertTrue(goodExternal.warnings().isEmpty());
    }

    @Test
    void blankNodesAndAllSemanticRules() {
        String ttl = """
                @prefix owl: <http://www.w3.org/2002/07/owl#> .
                @prefix skos: <http://www.w3.org/2004/02/skos/core#> .
                @prefix ex: <http://example.org/> .
                ex:op a owl:ObjectProperty .
                ex:dp a owl:DatatypeProperty, owl:ObjectProperty .
                ex:A owl:disjointWith ex:B .
                _:b1 ex:op "literal" .
                [] ex:dp ex:resource .
                ex:x a ex:A, ex:B .
                ex:x skos:prefLabel "one", "two"@en, "three"@en .
                """;
        ValidationModels.ValidationOutcome outcome = service.validateInternal(ttl.getBytes(), "http://base/x", "Own");
        assertTrue(outcome.hasErrors());
        List<ValidationModels.ValidationError> errors = outcome.errors();
        assertTrue(errors.stream()
                .anyMatch(e -> e.detail().equals("Literal value for object property")
                        && e.location().contains("_:b1")));
        assertTrue(errors.stream().anyMatch(e -> e.location().startsWith("statement '[] ")));
        assertTrue(errors.stream()
                .anyMatch(e -> e.detail().equals("Property declared as both object and datatype property")));
        assertTrue(errors.stream()
                .anyMatch(e -> e.detail().equals("Duplicate preferred label for the same language")
                        && e.location().contains("language 'en'")));
        assertTrue(errors.stream().anyMatch(e -> e.detail().equals("Resource is an instance of disjoint classes")));
        var issues = service.errorIssues(errors);
        assertEquals(errors.size(), issues.size());
        assertEquals("vocabularyFile", issues.get(0).get("name"));
        assertFalse(service.isTruncated(errors.size()));
        assertTrue(service.isTruncated(1001));
        String untagged =
                "@prefix skos: <http://www.w3.org/2004/02/skos/core#> .\n@prefix ex: <http://example.org/> .\nex:A skos:prefLabel \"one\", \"two\" .\n";
        var untaggedOutcome = service.validateInternal(untagged.getBytes(), "http://base/x", "Own");
        assertTrue(untaggedOutcome.errors().stream().anyMatch(e -> e.location().contains("language 'none'")));
        var emptyInternal = service.validateInternal("# comment\n".getBytes(), "http://base/x", "Own");
        assertTrue(
                emptyInternal.errors().stream().anyMatch(e -> e.detail().equals("Vocabulary contains no statements")));
        var badInternal = service.validateInternal("bad".getBytes(), "http://base/x", "Own");
        assertTrue(badInternal.hasErrors());
    }

    @Test
    void referenceValidationWarningsAndErrors() {
        String base = props.contentBaseUrl();
        ReferenceRepository.InternalKey key = new ReferenceRepository.InternalKey("Dep", 1);
        ReferenceRepository.InternalKey latestKey = new ReferenceRepository.InternalKey("Dep", null);
        ReferenceRepository.InternalKey activeKey = new ReferenceRepository.InternalKey("Act", null);
        ReferenceRepository.InternalKey badVersionKey = new ReferenceRepository.InternalKey("Dep", null);
        ReferenceRepository.InternalRefInfo depInfo =
                new ReferenceRepository.InternalRefInfo(true, "ACTIVE", 1, "DEPRECATED", "DEPRECATED", null);
        ReferenceRepository.InternalRefInfo activeInfo =
                new ReferenceRepository.InternalRefInfo(true, "ACTIVE", 2, "ACTIVE", null, 2);
        ReferenceRepository.InternalRefInfo missingInfo =
                new ReferenceRepository.InternalRefInfo(false, null, null, null, null, null);
        ReferenceRepository.LookupResult lookup = new ReferenceRepository.LookupResult(
                Map.of(key, depInfo, latestKey, missingInfo, activeKey, activeInfo), Set.of("http://example.org/ext"));
        when(refs.lookup(any())).thenReturn(lookup);
        String ttl = """
                @prefix dep: <%s/content/Dep/versions/1#> .
                @prefix act: <%s/content/Act#> .
                @prefix ext: <http://example.org/ext#> .
                @prefix skip: <http://example.org/unknown#> .
                @prefix w3c: <http://www.w3.org/2000/01/rdf-schema#> .
                @prefix self: <http://example.org/own/> .
                @prefix own: <%s/content/Own/versions/1#> .
                self:A self:b self:c .
                """.formatted(base, base, base, base);
        var outcome = service.validateInternal(ttl.getBytes(), base + "/content/Own/versions/1", "Own");
        assertFalse(outcome.hasErrors());
        assertTrue(outcome.warnings().stream()
                .anyMatch(w -> w.code().equals("deprecatedVocabularyReference")
                        && w.location().contains("/content/Dep/versions/1#")));
        assertTrue(outcome.warnings().stream()
                .anyMatch(w -> w.code().equals("externalReferenceSkipped")
                        && w.description().contains("unknown")));
        assertFalse(outcome.warnings().stream().anyMatch(w -> w.location().contains("w3c")));
        assertFalse(outcome.warnings().stream().anyMatch(w -> w.location().contains("prefix 'own'")));

        String missingTtl = "@prefix m: <" + base + "/content/Missing#> .\n@prefix v: <" + base
                + "/content/Dep/versions/x#> .\n@prefix e: <http://example.org/> .\ne:A e:b e:c .\n";
        var missing = service.validateInternal(missingTtl.getBytes(), base + "/content/Own/versions/1", "Own");
        assertTrue(missing.errors().stream().anyMatch(e -> e.detail().contains("version x does not exist")));
        assertTrue(missing.errors().stream()
                .anyMatch(e -> e.detail().contains("Referenced internal vocabulary 'Missing' does not exist")));

        ReferenceRepository.LookupResult depVocab = new ReferenceRepository.LookupResult(
                Map.of(latestKey, new ReferenceRepository.InternalRefInfo(true, "DEPRECATED", 1, "ACTIVE", null, null)),
                Set.of());
        when(refs.lookup(any())).thenReturn(depVocab);
        String depTtl = "@prefix d: <" + base + "/content/Dep#> .\n@prefix e: <http://example.org/> .\ne:A e:b e:c .\n";
        var depOutcome = service.validateInternal(depTtl.getBytes(), base + "/content/Own/versions/1", "Own");
        assertTrue(depOutcome.warnings().stream()
                .anyMatch(w -> w.description().contains("The vocabulary 'Dep' is deprecated.")));

        when(refs.lookup(any()))
                .thenReturn(new ReferenceRepository.LookupResult(
                        Map.of(
                                activeKey,
                                new ReferenceRepository.InternalRefInfo(true, "ACTIVE", 2, "ACTIVE", null, 2)),
                        Set.of()));
        String actTtl = "@prefix a: <" + base
                + "/content/Act/versions/1#> .\n@prefix e: <http://example.org/> .\ne:A e:b e:c .\n";
        var actOutcome = service.validateInternal(actTtl.getBytes(), base + "/content/Own/versions/1", "Own");
        // requested version 1 does not exist in the mock, so this is an error; with version 2 it warns with
        // recommendation
        String act2Ttl = "@prefix a: <" + base
                + "/content/Act/versions/2#> .\n@prefix e: <http://example.org/> .\ne:A e:b e:c .\n";
        when(refs.lookup(any()))
                .thenReturn(new ReferenceRepository.LookupResult(
                        Map.of(
                                new ReferenceRepository.InternalKey("Act", 2),
                                new ReferenceRepository.InternalRefInfo(true, "ACTIVE", 2, "ACTIVE", "DEPRECATED", 2)),
                        Set.of()));
        var act2 = service.validateInternal(act2Ttl.getBytes(), base + "/content/Own/versions/1", "Own");
        assertTrue(act2.warnings().stream()
                .anyMatch(w ->
                        w.description().contains("Referenced internal vocabulary 'Act' version 2 is deprecated.")));
        assertEquals(
                1,
                service.validateInternal(actTtl.getBytes(), base + "/content/Own/versions/1", "Own")
                        .errors()
                        .size());
    }

    @Test
    void invalidVersionAndOwnReferenceIgnored() {
        String base = props.contentBaseUrl();
        String ttl = "@prefix x: <" + base
                + "/content/Dep/versions/> .\n@prefix e: <http://example.org/> .\ne:A e:b e:c .\n";
        var outcome = service.validateInternal(ttl.getBytes(), base + "/content/Own/versions/1", "Own");
        assertTrue(outcome.errors().stream().anyMatch(e -> e.detail().contains("version  does not exist")));
        String own = "@prefix e: <" + base + "/content/Own#> .\ne:A e:b e:c .\n";
        var ownOutcome = service.validateInternal(own.getBytes(), base + "/content/Own/versions/1", "Own");
        assertFalse(ownOutcome.hasErrors());
        assertTrue(ownOutcome.warnings().isEmpty());
        when(refs.lookup(any())).thenReturn(new ReferenceRepository.LookupResult(Map.of(), Set.of()));
        String unresolved = "@prefix x: <http://example.org/x#> .\n@prefix e: <http://example.org/> .\ne:A e:b e:c .\n";
        var unresolvedOutcome =
                service.validateInternal(unresolved.getBytes(), base + "/content/Own/versions/1", "Own");
        assertTrue(unresolvedOutcome.warnings().stream().anyMatch(w -> w.code().equals("externalReferenceSkipped")));
    }
}
