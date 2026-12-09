package io.github.astroryan.commerce.shoplineglobal.admin;

import io.github.astroryan.commerce.http.RestResponse;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the paging cursor of an Admin REST list from its {@code link} response header (the page "Paging
 * mechanism"):
 * {@code <https://…/products/products.json?limit=50&page_info=…>; rel="next", <…>; rel="previous"}.
 *
 * <p>A list is read with the {@code …WithResponse} method of its operation. The first request sends the
 * filters (and {@code since_id}); each later one sends {@code page_info} and at most {@code limit} and
 * {@code fields}, because with {@code page_info} the platform ignores every other filter. No {@code link}
 * header, or none with {@code rel="next"}, means the last page.
 *
 * <pre>{@code
 * api.product().getProductsWithResponse(GetProductsRequest.builder().limit("50").pageInfo(cursor).build())
 *     .map(response -> new Page<>(response.body().getProducts(), ShoplineGlobalLinkHeader.nextPageInfo(response)));
 * }</pre>
 */
public final class ShoplineGlobalLinkHeader {

    private static final Pattern LINK = Pattern.compile("<([^>]+)>\\s*;\\s*rel=\"?(\\w+)\"?");
    private static final Pattern PAGE_INFO = Pattern.compile("[?&]page_info=([^&#]*)");

    private ShoplineGlobalLinkHeader() {
    }

    /** The {@code page_info} of the next page; null on the last page. */
    public static String nextPageInfo(RestResponse<?> response) {
        return pageInfo(response.header("link"), "next");
    }

    /** The {@code page_info} of the previous page; null on the first page. */
    public static String previousPageInfo(RestResponse<?> response) {
        return pageInfo(response.header("link"), "previous");
    }

    static String pageInfo(String linkHeader, String rel) {
        if (linkHeader == null) {
            return null;
        }
        Matcher link = LINK.matcher(linkHeader);
        while (link.find()) {
            // SHOPLINE's own samples accept "prev" as well as "previous"
            boolean wanted = link.group(2).equals(rel) || (rel.equals("previous") && link.group(2).equals("prev"));
            Matcher pageInfo = PAGE_INFO.matcher(link.group(1));
            if (wanted && pageInfo.find()) {
                return URLDecoder.decode(pageInfo.group(1), StandardCharsets.UTF_8);
            }
        }
        return null;
    }
}
