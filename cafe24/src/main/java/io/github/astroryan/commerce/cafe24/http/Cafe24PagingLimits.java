package io.github.astroryan.commerce.cafe24.http;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.function.BiFunction;

/**
 * The hard caps of one Cafe24 list. Cafe24 pages by {@code limit} and {@code offset} only, and both
 * have a maximum per list: no row beyond {@code maxOffset + maxLimit} can be read by paging. To read
 * further the query itself must change: a narrower date range, or the list's keyset parameter
 * ({@code since_product_no}, {@code since_member_id}, {@code since_log_id}).
 *
 * <p>The constants are the {@code maximum} values of the {@code limit} and {@code offset}
 * parameters in the committed specification ({@code Cafe24PagingLimitsTest} compares them); the
 * other lists have their own, read from the same place. None was tried against a mall.
 *
 * @param maxLimit  the largest {@code limit} the list accepts
 * @param maxOffset the largest {@code offset} the list accepts
 */
public record Cafe24PagingLimits(int maxLimit, int maxOffset) {

    /** Admin {@code GET /orders}. A search also spans at most three months. */
    public static final Cafe24PagingLimits ADMIN_ORDERS = new Cafe24PagingLimits(1000, 15000);
    /** Admin {@code GET /products}; keyset parameter {@code since_product_no}. */
    public static final Cafe24PagingLimits ADMIN_PRODUCTS = new Cafe24PagingLimits(100, 5000);
    /** Admin {@code GET /customersprivacy}; keyset parameter {@code since_member_id}. */
    public static final Cafe24PagingLimits ADMIN_CUSTOMERS_PRIVACY = new Cafe24PagingLimits(1000, 8000);
    /** Front {@code GET /products}; keyset parameter {@code since_product_no}. */
    public static final Cafe24PagingLimits FRONT_PRODUCTS = new Cafe24PagingLimits(100, 5000);

    /** The page size to send: the wanted one, reduced to the list's maximum. */
    public int limit(int wanted) {
        return Math.max(1, Math.min(wanted, maxLimit));
    }

    /** Whether a page that starts at this offset can be asked for. */
    public boolean allows(long offset) {
        return offset <= maxOffset;
    }

    /**
     * Reads a list page by page until a page comes back short.
     *
     * @param pageSize the wanted page size; reduced to the list's maximum
     * @param page     reads one page: {@code (limit, offset) -> rows}
     * @return the rows. After the last row that paging can reach it fails with a
     *         {@code CommerceException} of kind {@code VALIDATION} when more rows may exist: the
     *         caller must narrow the query, the rows read so far are not the whole list.
     */
    public <T> Flux<T> readAll(int pageSize, BiFunction<Integer, Integer, Mono<List<T>>> page) {
        return Flux.defer(() -> readFrom(0, limit(pageSize), page));
    }

    private <T> Flux<T> readFrom(int offset, int limit, BiFunction<Integer, Integer, Mono<List<T>>> page) {
        return page.apply(limit, offset).defaultIfEmpty(List.of()).flatMapMany(rows -> {
            Flux<T> these = Flux.fromIterable(rows);
            if (rows.size() < limit) {
                return these;
            }
            int next = offset + limit;
            if (!allows(next)) {
                return these.concatWith(Flux.error(() -> CommerceException
                    .builder(ErrorKind.VALIDATION, "Cafe24 does not page past offset " + maxOffset + " on this list, and row "
                        + next + " may exist: narrow the query by a date range or use the list's since_ parameter")
                    .platform(Platform.CAFE24).build()));
            }
            return these.concatWith(Flux.defer(() -> readFrom(next, limit, page)));
        });
    }
}
