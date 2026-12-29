package eu.simpl.vocabulary.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import org.junit.jupiter.api.Test;

class PagingTest {

    private static LinkedHashMap<String, String> params(String... kv) {
        LinkedHashMap<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            map.put(kv[i], kv[i + 1]);
        }
        return map;
    }

    @Test
    void emptyTotalHasOnlySelfAndFirst() {
        Paging.Links links = Paging.links("/vocabularies", params(), 1, 20, 0);
        assertThat(links.self()).isEqualTo("/vocabularies?page=1&pageSize=20");
        assertThat(links.first()).isEqualTo("/vocabularies?page=1&pageSize=20");
        assertThat(links.prev()).isNull();
        assertThat(links.next()).isNull();
        assertThat(links.last()).isNull();
    }

    @Test
    void firstPageHasNextAndLastButNoPrev() {
        Paging.Links links = Paging.links("/vocabularies", params(), 1, 10, 25);
        assertThat(links.self()).isEqualTo("/vocabularies?page=1&pageSize=10");
        assertThat(links.first()).isEqualTo("/vocabularies?page=1&pageSize=10");
        assertThat(links.prev()).isNull();
        assertThat(links.next()).isEqualTo("/vocabularies?page=2&pageSize=10");
        // 25 items at 10 per page is 3 pages (rounding up).
        assertThat(links.last()).isEqualTo("/vocabularies?page=3&pageSize=10");
    }

    @Test
    void middlePageHasPrevAndNext() {
        Paging.Links links = Paging.links("/vocabularies", params(), 2, 10, 25);
        assertThat(links.prev()).isEqualTo("/vocabularies?page=1&pageSize=10");
        assertThat(links.next()).isEqualTo("/vocabularies?page=3&pageSize=10");
        assertThat(links.last()).isEqualTo("/vocabularies?page=3&pageSize=10");
    }

    @Test
    void lastPageHasNoNext() {
        Paging.Links links = Paging.links("/vocabularies", params(), 3, 10, 25);
        assertThat(links.prev()).isEqualTo("/vocabularies?page=2&pageSize=10");
        assertThat(links.next()).isNull();
        assertThat(links.last()).isEqualTo("/vocabularies?page=3&pageSize=10");
    }

    @Test
    void pageBeyondLastPointsPrevAtLastPage() {
        // D59: on a page beyond the last page the prev link points to the last page.
        Paging.Links links = Paging.links("/vocabularies", params(), 5, 10, 25);
        assertThat(links.prev()).isEqualTo("/vocabularies?page=3&pageSize=10");
        assertThat(links.next()).isNull();
        assertThat(links.last()).isEqualTo("/vocabularies?page=3&pageSize=10");
    }

    @Test
    void exactPageBoundaryHasNoExtraPage() {
        Paging.Links links = Paging.links("/vocabularies", params(), 2, 10, 20);
        assertThat(links.last()).isEqualTo("/vocabularies?page=2&pageSize=10");
        assertThat(links.next()).isNull();
        assertThat(links.prev()).isEqualTo("/vocabularies?page=1&pageSize=10");
    }

    @Test
    void singleFullPageHasNoPrevNext() {
        Paging.Links links = Paging.links("/vocabularies", params(), 1, 10, 10);
        assertThat(links.prev()).isNull();
        assertThat(links.next()).isNull();
        assertThat(links.last()).isEqualTo("/vocabularies?page=1&pageSize=10");
    }

    @Test
    void parametersFollowPageAndPageSizeInRequestOrder() {
        Paging.Links links = Paging.links("/vocabularies", params("name", "Ab", "status", "ACTIVE"), 2, 5, 100);
        assertThat(links.self())
                .isEqualTo("/vocabularies?page=2&pageSize=5&name=Ab&status=ACTIVE");
        assertThat(links.prev()).isEqualTo("/vocabularies?page=1&pageSize=5&name=Ab&status=ACTIVE");
    }

    @Test
    void encodeTurnsSpaceIntoPercent20() {
        assertThat(Paging.encode("a b")).isEqualTo("a%20b");
    }

    @Test
    void encodeKeepsPlusAsPercent2BSoItRoundTripsAsPlus() {
        // D168: a plus sign in a value must not come back as a space.
        assertThat(Paging.encode("a+b")).isEqualTo("a%2Bb");
    }

    @Test
    void encodeLeavesUnreservedCharactersAlone() {
        assertThat(Paging.encode("Ab-1_x.y")).isEqualTo("Ab-1_x.y");
    }

    @Test
    void encodeHandlesKeysAndUtf8() {
        Paging.Links links = Paging.links("/v", params("na me", "ü"), 1, 20, 0);
        assertThat(links.self()).isEqualTo("/v?page=1&pageSize=20&na%20me=%C3%BC");
    }
}
