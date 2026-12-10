package io.github.astroryan.commerce.shoplineasia.http;

import io.github.astroryan.commerce.paging.Page;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** previous_id paging: the cursor is the ID of the last row, and a short page ends the list. */
class ShoplineAsiaPagingTest {

    /** A list of rows "1" to "n", served after a given ID. */
    private static final class Rows {
        private final List<String> all;
        private final List<String> requests = new ArrayList<>();

        Rows(int count) {
            all = IntStream.rangeClosed(1, count).mapToObj(String::valueOf).toList();
        }

        Mono<List<String>> after(String previousId, int perPage) {
            requests.add(previousId + "/" + perPage);
            int from = previousId == null ? 0 : all.indexOf(previousId) + 1;
            return Mono.just(all.subList(from, Math.min(all.size(), from + perPage)));
        }
    }

    @Test
    @DisplayName("Should follow previous_id from page to page and stop after the first short page")
    void endsOnAShortPage() {
        Rows rows = new Rows(7);

        StepVerifier.create(ShoplineAsiaPaging.all(3, rows::after, row -> row))
            .expectNext("1", "2", "3", "4", "5", "6", "7")
            .verifyComplete();

        // No previous_id on the first page, then the last ID of each page; nothing after the page of one row
        assertThat(rows.requests).containsExactly("null/3", "3/3", "6/3");
    }

    @Test
    @DisplayName("Should ask once more when the last page is full, and end on the empty page")
    void aFullLastPageNeedsOneMoreRequest() {
        Rows rows = new Rows(6);

        StepVerifier.create(ShoplineAsiaPaging.all(3, rows::after, row -> row)).expectNextCount(6).verifyComplete();

        assertThat(rows.requests).containsExactly("null/3", "3/3", "6/3");
    }

    @Test
    @DisplayName("Should fetch a page only when the rows before it were taken")
    void fetchesLazily() {
        Rows rows = new Rows(9);

        StepVerifier.create(ShoplineAsiaPaging.all(3, rows::after, row -> row).take(2)).expectNext("1", "2").verifyComplete();

        assertThat(rows.requests).containsExactly("null/3");
    }

    @Test
    @DisplayName("Should give one page with the next cursor, and none when the page is short or the answer empty")
    void onePage() {
        Rows rows = new Rows(4);

        Page<String> first = ShoplineAsiaPaging.page(null, 3, rows::after, row -> row).block();
        Page<String> second = ShoplineAsiaPaging.page(first.nextCursor(), 3, rows::after, row -> row).block();
        Page<String> empty = ShoplineAsiaPaging.<String>page(null, 3, (id, size) -> Mono.empty(), row -> row).block();

        assertThat(first.items()).containsExactly("1", "2", "3");
        assertThat(first.nextCursor()).isEqualTo("3");
        assertThat(second.items()).containsExactly("4");
        assertThat(second.hasNext()).isFalse();
        assertThat(empty.items()).isEmpty();
        assertThat(empty.hasNext()).isFalse();
    }

    @Test
    @DisplayName("Should never ask for more than the SDK's maximum page size, and judge a short page by the size it asked for")
    void reducesThePageSize() {
        Rows rows = new Rows(60);

        StepVerifier.create(ShoplineAsiaPaging.all(999, rows::after, row -> row)).expectNextCount(60).verifyComplete();

        assertThat(rows.requests).containsExactly("null/50", "50/50");
        assertThat(ShoplineAsiaPagingLimits.perPage(0)).isEqualTo(1);
        assertThat(ShoplineAsiaPagingLimits.perPage(24)).isEqualTo(24);
    }
}
