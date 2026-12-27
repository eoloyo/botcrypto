package eu.europa.ec.simpl.vocabularymanager;

import static org.junit.jupiter.api.Assertions.*;

import eu.europa.ec.simpl.vocabularymanager.config.VocabularyManagerProperties;
import eu.europa.ec.simpl.vocabularymanager.problem.ProblemException;
import eu.europa.ec.simpl.vocabularymanager.web.FormSupport;
import eu.europa.ec.simpl.vocabularymanager.web.MultipartSupport.PartData;
import eu.europa.ec.simpl.vocabularymanager.web.RequestSupport;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class FormSupportTest {
    private final FormSupport forms = new FormSupport(new RequestSupport(TestSupport.props()), TestSupport.props());

    private PartData part(String name, String value) {
        return new PartData(name, null, value.getBytes(StandardCharsets.UTF_8));
    }

    private PartData file(String content) {
        return new PartData("vocabularyFile", "v.ttl", content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void validatesInternalCreateAndVersionForms() {
        List<PartData> ok = List.of(
                part("name", "Abc"),
                part("description", " desc "),
                part("changelog", " Initial version. "),
                file("ttl"));
        var form = forms.validateInternalCreate(ok);
        assertEquals("Abc", form.name());
        assertEquals("desc", form.description());
        assertEquals("Initial version.", form.changelog());
        var version =
                forms.validateInternalVersion(List.of(part("description", "d"), part("changelog", "c"), file("ttl")));
        assertNull(version.name());
        assertEquals("d", version.description());

        List<PartData> bad = new ArrayList<>();
        bad.add(part("name", "a"));
        bad.add(part("name", "B"));
        bad.add(part("description", " "));
        bad.add(part("changelog", "x".repeat(1001)));
        bad.add(part("unknown", "x"));
        ProblemException ex = assertThrows(ProblemException.class, () -> forms.validateInternalCreate(bad));
        assertEquals(400, ex.status());
        assertTrue(ex.issues().size() >= 5);
        ProblemException missing = assertThrows(ProblemException.class, () -> forms.validateInternalVersion(List.of()));
        assertTrue(missing.issues().size() >= 3);
        ProblemException tooMany = assertThrows(ProblemException.class, () -> {
            List<PartData> parts = new ArrayList<>();
            for (int i = 0; i < 65; i++) parts.add(part("x" + i, "y"));
            forms.validateInternalCreate(parts);
        });
        assertEquals("body", tooMany.issues().get(0).get("name"));
    }

    @Test
    void validatesExternalFormAndLimits() {
        List<PartData> ok = List.of(
                part("name", "Ext"),
                part("namespaceUri", "http://example.org/a"),
                part("aliasUris", "http://example.org/b"),
                part("aliasUris", "http://example.org/c"),
                part("description", " desc "),
                part("sourceUri", "http://example.org/source"),
                file("ttl"));
        var form = forms.validateExternal(List.of(
                part("name", "Ext"),
                part("namespaceUri", "http://example.org/a"),
                part("aliasUris", "http://example.org/b"),
                part("description", " desc "),
                part("sourceUri", "http://example.org/source"),
                file("ttl")));
        assertEquals(List.of("http://example.org/b"), form.aliasUris());
        assertEquals("desc", form.description());
        assertEquals("http://example.org/source", form.sourceUri());
        forms.validateExternal(List.of(part("name", "Ext"), part("namespaceUri", "http://example.org/a"), file("ttl")));

        List<PartData> bad = new ArrayList<>();
        bad.add(part("name", "bad"));
        bad.add(part("namespaceUri", "relative"));
        bad.add(part("sourceUri", "relative"));
        bad.add(part("description", "x".repeat(1001)));
        bad.add(part("aliasUris", "relative"));
        bad.add(part("aliasUris", "http://example.org/a"));
        ProblemException ex = assertThrows(ProblemException.class, () -> forms.validateExternal(bad));
        assertTrue(ex.issues().size() >= 5);
        ProblemException dup = assertThrows(
                ProblemException.class,
                () -> forms.validateExternal(List.of(
                        part("name", "Ext"), part("name", "Ext2"), part("namespaceUri", "http://e/a"), file("ttl"))));
        assertTrue(dup.issues().stream().anyMatch(i -> "name".equals(i.get("name"))));
        ProblemException duplicates = assertThrows(
                ProblemException.class,
                () -> forms.validateExternal(List.of(
                        part("name", "Ext"),
                        part("namespaceUri", "http://e/a"),
                        part("namespaceUri", "http://e/b"),
                        file("ttl"))));
        assertTrue(duplicates.issues().stream().anyMatch(i -> "namespaceUri".equals(i.get("name"))));
        List<PartData> tooManyAliases = new ArrayList<>();
        tooManyAliases.add(part("name", "Ext"));
        tooManyAliases.add(part("namespaceUri", "http://e/a"));
        for (int i = 0; i < 21; i++) tooManyAliases.add(part("aliasUris", "http://e/a" + i));
        tooManyAliases.add(file("ttl"));
        ProblemException aliasEx = assertThrows(ProblemException.class, () -> forms.validateExternal(tooManyAliases));
        assertTrue(aliasEx.issues().stream().anyMatch(i -> "aliasUris".equals(i.get("name"))));
        ProblemException dupAlias = assertThrows(
                ProblemException.class,
                () -> forms.validateExternal(List.of(
                        part("name", "Ext"),
                        part("namespaceUri", "http://e/a"),
                        part("aliasUris", "http://e/b"),
                        part("aliasUris", "http://e/b/"),
                        file("ttl"))));
        assertTrue(dupAlias.issues().stream().anyMatch(i -> "aliasUris".equals(i.get("name"))));
        ProblemException missingFile = assertThrows(
                ProblemException.class,
                () -> forms.validateInternalCreate(
                        List.of(part("name", "Abc"), part("description", "d"), part("changelog", "c"))));
        assertTrue(missingFile.issues().stream().anyMatch(i -> "vocabularyFile".equals(i.get("name"))));
        ProblemException twoFiles = assertThrows(
                ProblemException.class,
                () -> forms.validateInternalCreate(List.of(
                        part("name", "Abc"), part("description", "d"), part("changelog", "c"), file("a"), file("b"))));
        assertTrue(twoFiles.issues().stream().anyMatch(i -> "vocabularyFile".equals(i.get("name"))));
        assertEquals(
                0,
                forms.validateInternalCreate(List.of(
                                part("name", "Abc"),
                                part("description", "d"),
                                part("changelog", "c"),
                                new PartData("vocabularyFile", null, new byte[0])))
                        .content()
                        .length);
    }

    @Test
    void sizeLimitsComeBeforeShape() {
        var props = TestSupport.props();
        FormSupport small = new FormSupport(
                new RequestSupport(props),
                new VocabularyManagerProperties(
                        props.contentBaseUrl(),
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        0,
                        0,
                        0,
                        0,
                        0,
                        0,
                        10,
                        25,
                        10,
                        1));
        ProblemException fileTooBig =
                assertThrows(ProblemException.class, () -> small.validateInternalCreate(List.of(file("x".repeat(11)))));
        assertEquals(413, fileTooBig.status());
        assertEquals(
                "vocabularyFile",
                ((java.util.List<?>) fileTooBig.issues()).get(0).toString().contains("vocabularyFile")
                        ? "vocabularyFile"
                        : "other");
        List<PartData> many = new ArrayList<>();
        many.add(file("x".repeat(20)));
        for (int i = 0; i < 70; i++) many.add(part("p" + i, "x"));
        ProblemException total = assertThrows(ProblemException.class, () -> small.validateInternalCreate(many));
        assertEquals(413, total.status());
        assertNull(total.issues());
        ProblemException tooMany =
                assertThrows(ProblemException.class, () -> forms.validateInternalCreate(tooManyParts()));
        assertEquals("body", tooMany.issues().get(0).get("name"));
    }

    private List<PartData> tooManyParts() {
        List<PartData> parts = new ArrayList<>();
        parts.add(part("name", "Abc"));
        parts.add(part("description", "d"));
        parts.add(part("changelog", "c"));
        parts.add(file("ttl"));
        for (int i = 0; i < 62; i++) parts.add(part("x" + i, "y"));
        return parts;
    }
}
