package be.simpl.vocabulary;

import static org.junit.jupiter.api.Assertions.*;

import jakarta.servlet.http.Part;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockPart;

class RequestValidationTest {
  @Test
  void validatesNamesAndText() {
    RequestValidation.name("Abc", "path", "name");
    assertThrows(
        Problems.ProblemException.class, () -> RequestValidation.name(null, "body", "name"));
    assertThrows(
        Problems.ProblemException.class, () -> RequestValidation.name("lower", "body", "name"));
    assertThrows(
        Problems.ProblemException.class, () -> RequestValidation.name("Ab", "body", "name"));
    assertEquals("text", RequestValidation.requiredText("  text  ", "description", true));
    assertNull(RequestValidation.requiredText(null, "description", false));
    assertNull(RequestValidation.requiredText("  ", "description", false));
    assertThrows(
        Problems.ProblemException.class,
        () -> RequestValidation.requiredText(null, "description", true));
    assertThrows(
        Problems.ProblemException.class,
        () -> RequestValidation.requiredText(" ", "description", true));
    assertThrows(
        Problems.ProblemException.class,
        () -> RequestValidation.requiredText("x".repeat(1001), "description", true));
  }

  @Test
  void validatesVersionsAndIntegers() {
    assertEquals(1, RequestValidation.version("1"));
    assertEquals(Integer.MAX_VALUE, RequestValidation.version("2147483647"));
    for (String value :
        new String[] {null, "", "2.0", "+2", " 2", "0", "2147483648", "999999999999999999999"}) {
      assertThrows(Problems.ProblemException.class, () -> RequestValidation.version(value));
    }
    assertEquals(2, RequestValidation.jsonVersion(2, "items[0].version"));
    for (Object value : new Object[] {null, 0, 1L, 1.5, "1"}) {
      assertThrows(
          Problems.ProblemException.class, () -> RequestValidation.jsonVersion(value, "version"));
    }
    assertEquals(20, RequestValidation.integer(null, "pageSize", 1, 100, 20));
    assertEquals(100, RequestValidation.integer("100", "pageSize", 1, 100, 20));
    for (String value : new String[] {"2.0", "0", "101", "999999999999999999999"}) {
      assertThrows(
          Problems.ProblemException.class,
          () -> RequestValidation.integer(value, "pageSize", 1, 100, 20));
    }
  }

  @Test
  void validatesQueriesAndSort() {
    RequestValidation.query(Map.of("page", List.of("1")), Set.of("page"));
    Problems.ProblemException repeated =
        assertThrows(
            Problems.ProblemException.class,
            () -> RequestValidation.query(Map.of("page", List.of("1", "2")), Set.of("page")));
    assertEquals(1, repeated.problem().issues().size());
    Problems.ProblemException unknown =
        assertThrows(
            Problems.ProblemException.class,
            () -> RequestValidation.query(Map.of("other", List.of("1")), Set.of("page")));
    assertEquals("other", unknown.problem().issues().getFirst().name());
    assertNull(RequestValidation.single(Map.of(), "page"));
    assertEquals("2", RequestValidation.single(Map.of("page", List.of("2")), "page"));
    assertEquals(
        Model.VocabularyStatus.ACTIVE, RequestValidation.status("ACTIVE", "body", "status"));
    assertThrows(
        Problems.ProblemException.class, () -> RequestValidation.status(null, "body", "status"));
    assertThrows(
        Problems.ProblemException.class,
        () -> RequestValidation.status("active", "body", "status"));
    RequestValidation.sort("lastUpdated", false);
    RequestValidation.sort("-status", true);
    RequestValidation.sort(null, false);
    assertThrows(
        Problems.ProblemException.class, () -> RequestValidation.sort("lastUpdated", true));
    assertThrows(Problems.ProblemException.class, () -> RequestValidation.sort("version", false));
    RequestValidation.nameFilter(null);
    RequestValidation.nameFilter("aZ09");
    assertThrows(Problems.ProblemException.class, () -> RequestValidation.nameFilter("A+B"));
    assertThrows(Problems.ProblemException.class, () -> RequestValidation.nameFilter(""));
  }

  @Test
  void parsesDatesAndUris() {
    RequestValidation.date(null, "creationDate");
    assertEquals(
        Instant.parse("2026-01-01T00:00:00Z"),
        RequestValidation.instant("2026-01-01", "creationDate"));
    assertEquals(
        Instant.parse("2025-12-31T23:00:00Z"),
        RequestValidation.instant("2026-01-01T00:00:00+01:00", "creationDate"));
    assertEquals(
        Instant.parse("2026-01-01T00:00:00Z"),
        RequestValidation.instant("2026-01-01T00:00:00", "creationDate"));
    assertThrows(
        Problems.ProblemException.class,
        () -> RequestValidation.instant("2026-01-01T00:00:00+19:00", "creationDate"));
    assertThrows(
        Problems.ProblemException.class,
        () -> RequestValidation.instant("2026-01-01T00:00:00-19:00", "creationDate"));
    assertThrows(
        Problems.ProblemException.class,
        () -> RequestValidation.instant("2026-99-99", "creationDate"));
    assertEquals(
        "https://example.com/ns", RequestValidation.uri("https://example.com/ns", "namespaceUri"));
    assertThrows(
        Problems.ProblemException.class, () -> RequestValidation.uri(null, "namespaceUri"));
    assertThrows(
        Problems.ProblemException.class, () -> RequestValidation.uri("relative", "namespaceUri"));
    assertThrows(
        Problems.ProblemException.class,
        () -> RequestValidation.uri("https://exa mple.com", "namespaceUri"));
  }

  @Test
  void readsMultipartFields() throws Exception {
    List<Part> parts =
        List.of(new MockPart("description", "  text  ".getBytes(StandardCharsets.UTF_8)));
    assertEquals("text", RequestValidation.partText(parts, "description", true));
    assertNull(RequestValidation.partText(parts, "optional", false));
    assertThrows(
        Problems.ProblemException.class, () -> RequestValidation.partText(parts, "missing", true));
    assertThrows(
        Problems.ProblemException.class,
        () ->
            RequestValidation.partText(
                List.of(parts.getFirst(), parts.getFirst()), "description", true));
    Part broken = org.mockito.Mockito.mock(Part.class);
    org.mockito.Mockito.when(broken.getName()).thenReturn("description");
    org.mockito.Mockito.when(broken.getInputStream()).thenThrow(new IOException("broken"));
    assertThrows(
        Problems.ProblemException.class,
        () -> RequestValidation.partText(List.of(broken), "description", true));
  }

  @Test
  void groupsAndChecksParts() {
    Part empty = org.mockito.Mockito.mock(Part.class);
    org.mockito.Mockito.when(empty.getName()).thenReturn("");
    Part first = new MockPart("name", "One".getBytes(StandardCharsets.UTF_8));
    Part second = new MockPart("name", "Two".getBytes(StandardCharsets.UTF_8));
    Map<String, List<Part>> grouped = RequestValidation.partsByName(List.of(empty, first, second));
    assertEquals(2, grouped.get("name").size());
    assertFalse(grouped.containsKey(""));
    RequestValidation.unknownParts(List.of(empty, first), Set.of("name"));
    Problems.ProblemException exception =
        assertThrows(
            Problems.ProblemException.class,
            () ->
                RequestValidation.unknownParts(
                    List.of(first, new MockPart("extra", new byte[0])), Set.of("name")));
    assertEquals("extra", exception.problem().issues().getFirst().name());
  }

  @Test
  void readsFilesAndChecksMediaTypes() throws Exception {
    byte[] content = "content".getBytes(StandardCharsets.UTF_8);
    assertArrayEquals(
        content, RequestValidation.file(List.of(new MockPart("vocabularyFile", "v.ttl", content))));
    assertThrows(Problems.ProblemException.class, () -> RequestValidation.file(List.of()));
    assertThrows(
        Problems.ProblemException.class,
        () ->
            RequestValidation.file(
                List.of(
                    new MockPart("vocabularyFile", content),
                    new MockPart("vocabularyFile", content))));
    Part large = org.mockito.Mockito.mock(Part.class);
    org.mockito.Mockito.when(large.getName()).thenReturn("vocabularyFile");
    org.mockito.Mockito.when(large.getSize())
        .thenReturn((long) RequestValidation.MAX_FILE_SIZE + 1);
    assertThrows(Problems.ProblemException.class, () -> RequestValidation.file(List.of(large)));
    Part broken = org.mockito.Mockito.mock(Part.class);
    org.mockito.Mockito.when(broken.getName()).thenReturn("vocabularyFile");
    org.mockito.Mockito.when(broken.getSize()).thenReturn(1L);
    org.mockito.Mockito.when(broken.getInputStream()).thenThrow(new IOException("broken"));
    assertThrows(Problems.ProblemException.class, () -> RequestValidation.file(List.of(broken)));
    assertTrue(RequestValidation.jsonMediaType("application/json; charset=UTF-8"));
    assertTrue(RequestValidation.multipartMediaType("multipart/form-data; boundary=x"));
    for (String value : new String[] {null, "text/plain", "application/problem+json", "bad type"}) {
      assertFalse(RequestValidation.jsonMediaType(value));
      assertFalse(RequestValidation.multipartMediaType(value));
    }
  }
}
