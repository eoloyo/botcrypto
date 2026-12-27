package be.simpl.vocabulary;

import static org.junit.jupiter.api.Assertions.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PaginationTest {
  private final Pagination pagination = new Pagination();

  @Test
  void keepsFiltersInRequestOrderAndPagingFirst() {
    Map<String, List<String>> parameters = new LinkedHashMap<>();
    parameters.put("name", List.of("Health Care"));
    parameters.put("page", List.of("9"));
    parameters.put("sort", List.of("-name"));
    parameters.put("pageSize", List.of("10"));
    Pagination.Links links =
        pagination.links(
            "/vocabularies", parameters, List.of("name", "page", "sort", "pageSize"), 2, 10, 35);
    assertEquals("/vocabularies?page=2&pageSize=10&name=Health%20Care&sort=-name", links.self());
    assertEquals("/vocabularies?page=1&pageSize=10&name=Health%20Care&sort=-name", links.first());
    assertEquals("/vocabularies?page=1&pageSize=10&name=Health%20Care&sort=-name", links.prev());
    assertEquals("/vocabularies?page=3&pageSize=10&name=Health%20Care&sort=-name", links.next());
    assertEquals("/vocabularies?page=4&pageSize=10&name=Health%20Care&sort=-name", links.last());
  }

  @Test
  void handlesEmptyAndBeyondLastPages() {
    Pagination.Links empty = pagination.links("/vocabularies", Map.of(), List.of(), 1, 20, 0);
    assertNull(empty.prev());
    assertNull(empty.next());
    assertNull(empty.last());
    Pagination.Links beyond = pagination.links("/vocabularies", Map.of(), List.of(), 9, 20, 45);
    assertEquals("/vocabularies?page=3&pageSize=20", beyond.prev());
    assertNull(beyond.next());
    assertEquals("/vocabularies?page=3&pageSize=20", beyond.last());
    Pagination.Links middle =
        pagination.links(
            "/vocabularies", Map.of("unused", List.of("x")), List.of("missing"), 1, 20, 45);
    assertNull(middle.prev());
    assertEquals("/vocabularies?page=2&pageSize=20", middle.next());
  }

  @Test
  void createsPageModel() {
    Model.Page<String> page =
        Pagination.page("/vocabularies", Map.of(), List.of(), 1, 20, 1, List.of("one"), pagination);
    assertEquals(1, page.totalPages());
    assertEquals(1, page.total());
    assertEquals(List.of("one"), page.items());
    assertNotNull(page.self());
    Model.Page<String> empty =
        Pagination.page("/vocabularies", Map.of(), List.of(), 1, 20, 0, List.of(), pagination);
    assertEquals(0, empty.totalPages());
  }
}
