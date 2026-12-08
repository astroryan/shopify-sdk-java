package io.github.astroryan.commerce.paging;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.function.Function;

/** Turns a one-page list operation into a stream of all items. */
public final class Pages {

    private Pages() {
    }

    /**
     * All items from the page at {@code firstCursor} to the last page. A page is fetched only after
     * every item of the page before it has been delivered, so a subscriber that stops early causes
     * no further request.
     *
     * @param firstCursor the cursor of the first page; null for the start of the list
     * @param fetch reads the page at a cursor
     */
    public static <T> Flux<T> all(String firstCursor, Function<String, Mono<Page<T>>> fetch) {
        return Flux.defer(() -> fetch.apply(firstCursor)).concatMap(page -> {
            Flux<T> items = Flux.fromIterable(page.items());
            return page.hasNext() ? items.concatWith(all(page.nextCursor(), fetch)) : items;
        }, 1);
    }
}
