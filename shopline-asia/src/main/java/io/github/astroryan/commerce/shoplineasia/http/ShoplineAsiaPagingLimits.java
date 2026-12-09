package io.github.astroryan.commerce.shoplineasia.http;

/**
 * The page sizes of the SHOPLINE Asia lists.
 *
 * Not confirmed with a live store: the platform states no maximum {@code per_page} for most
 * lists. Some reference pages say "Max: 999" (the searches of orders, customers, customer groups
 * and addon products), two say 100 (promotions, blog posts), and Search Orders and Search Products
 * advise "at most 50" for long lists. The SDK never asks for more than that 50. It matters for more
 * than speed: {@code previous_id} paging ends on a page shorter than the size asked for, so a size
 * the platform silently reduced would end a list early.
 *
 * Source: the {@code per_page} parameters in {@code spec/openapi.json} (pages
 * {@code get_orders-search-1}, {@code get_products-search-1}) and
 * https://open-api.docs.shoplineapp.com/docs/pagination (read 2026-12-09).
 */
public final class ShoplineAsiaPagingLimits {

    /** What the platform uses when {@code per_page} is not sent. */
    public static final int DEFAULT_PER_PAGE = 24;
    public static final int MAX_PER_PAGE = 50;

    private ShoplineAsiaPagingLimits() {
    }

    /** The size to send for a wanted page size: at least 1, at most {@link #MAX_PER_PAGE}. */
    public static int perPage(int wanted) {
        return Math.max(1, Math.min(wanted, MAX_PER_PAGE));
    }
}
