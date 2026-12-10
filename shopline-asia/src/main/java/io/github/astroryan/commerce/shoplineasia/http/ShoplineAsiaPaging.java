package io.github.astroryan.commerce.shoplineasia.http;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.paging.Page;
import io.github.astroryan.commerce.paging.Pages;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * {@code previous_id} paging of the SHOPLINE Asia lists: a page is asked for with the ID of the
 * last row of the page before it (none for the first page), and the list has ended when a page
 * comes back with fewer rows than were asked for.
 *
 * The {@code page} parameter is never used: the platform removes it on 2027-04-01 for Get Orders,
 * Search Orders, Get Customers, Get Return Orders, Get Product Subscriptions and Get Affiliate
 * Campaigns, together with {@code total_count} and {@code total_pages}.
 *
 * <pre>{@code
 * Flux<Order> orders = ShoplineAsiaPaging.all(50,
 *     (previousId, perPage) -> api.orders()
 *         .getOrders(GetOrdersRequest.builder().previousId(previousId).perPage(perPage).build())
 *         .map(GetOrdersResponse::getItems),
 *     Order::getId);
 * }</pre>
 *
 * Source: https://open-api.docs.shoplineapp.com/docs/pagination and the entry of 2026-07-03 in
 * https://open-api.docs.shoplineapp.com/docs/coming-soon (read 2026-12-09).
 */
public final class ShoplineAsiaPaging {

    private ShoplineAsiaPaging() {
    }

    /**
     * One page.
     *
     * @param previousId the cursor of the page: the ID of the last row already read, or null for the first page
     * @param perPage    the wanted page size; more than the SDK's maximum is reduced to it
     * @param fetch      asks the platform for the rows after {@code previous_id} with this {@code per_page}
     * @param idOf       the ID of a row
     * @return the rows, and as the next cursor the ID of the last row, or none after a short page. It
     *         fails with kind {@code UNSUPPORTED} when the page ends at the row of the cursor itself,
     *         which is what a list that ignores {@code previous_id} answers
     */
    public static <T> Mono<Page<T>> page(String previousId, int perPage,
                                         BiFunction<String, Integer, Mono<List<T>>> fetch, Function<T, String> idOf) {
        int size = ShoplineAsiaPagingLimits.perPage(perPage);
        return fetch.apply(previousId, size)
            .defaultIfEmpty(List.of())
            .map(rows -> {
                String last = rows.isEmpty() ? null : idOf.apply(rows.get(rows.size() - 1));
                if (previousId != null && previousId.equals(last)) {
                    // On Get Products and Get Warehouses previous_id is a beta the platform opens per store.
                    // A store without it answers with the first page again, and following it would never end.
                    throw CommerceException.builder(ErrorKind.UNSUPPORTED, "The list answered previous_id=" + previousId
                        + " with a page that ends at the same row: the platform ignored previous_id, so the next page "
                        + "cannot be read").platform(Platform.SHOPLINE_ASIA).build();
                }
                return new Page<>(rows, rows.size() < size ? null : last);
            });
    }

    /** All rows from the start of the list; a page is fetched only when the rows before it were taken. */
    public static <T> Flux<T> all(int perPage, BiFunction<String, Integer, Mono<List<T>>> fetch, Function<T, String> idOf) {
        return Pages.all(null, previousId -> page(previousId, perPage, fetch, idOf));
    }
}
