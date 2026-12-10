package io.github.astroryan.commerce.shopify.rest;

import com.fasterxml.jackson.core.type.TypeReference;
import io.github.astroryan.commerce.http.RestCall;
import io.github.astroryan.commerce.http.RestInvoker;
import io.github.astroryan.commerce.http.RestResponse;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.lang.reflect.Type;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The REST Admin API of one store, untyped: a path, a verb and JSON. Shopify calls this API legacy
 * and publishes no schema for it, so there are no resource classes; read into {@code JsonNode} or a
 * class of your own. A path is what follows the API version, for example {@code /orders/450789469.json}.
 *
 * A deprecated call is answered with the header {@code X-Shopify-API-Deprecated-Reason}; it reaches
 * a {@code CommerceListener} with the other response headers of the call.
 */
public final class ShopifyRestClient {

    private static final Pattern NEXT_LINK = Pattern.compile("<([^>]*)>\\s*;\\s*rel=\"?next\"?");
    private static final Pattern PAGE_INFO = Pattern.compile("[?&]page_info=([^&]+)");

    private final RestInvoker invoker;

    /** Made by {@code Shopify.rest(store)}. */
    public ShopifyRestClient(RestInvoker invoker) {
        this.invoker = invoker;
    }

    public <T> Mono<T> get(String path, Class<T> type) {
        return exchange("GET", path, null, null, type).mapNotNull(RestResponse::body);
    }

    public <T> Mono<T> post(String path, Object body, Class<T> type) {
        return exchange("POST", path, null, body, type).mapNotNull(RestResponse::body);
    }

    public <T> Mono<T> put(String path, Object body, Class<T> type) {
        return exchange("PUT", path, null, body, type).mapNotNull(RestResponse::body);
    }

    public Mono<Void> delete(String path) {
        return exchange("DELETE", path, null, null, Void.class).then();
    }

    /**
     * Any call, with the response headers.
     *
     * @param query query parameters; null for none
     * @param body  written as JSON; null for none
     */
    public <T> Mono<RestResponse<T>> exchange(String method, String path, Map<String, ?> query, Object body, Class<T> type) {
        RestCall.Builder call = RestCall.builder(method, path).body(body);
        if (query != null) {
            query.forEach(call::queryParam);
        }
        return invoker.invoke(call.build(), new TypeReference<T>() {
            @Override
            public Type getType() {
                return type;
            }
        });
    }

    /**
     * Every page of a list, following the {@code Link} header as the subscriber asks for more.
     *
     * @param query the query of the first page; the following pages are asked for with
     *              {@code page_info} and the same {@code limit} only, as Shopify requires
     */
    public <T> Flux<RestResponse<T>> pages(String path, Map<String, ?> query, Class<T> type) {
        return exchange("GET", path, query, null, type).expand(page -> {
            String pageInfo = nextPageInfo(page);
            if (pageInfo == null) {
                return Mono.empty();
            }
            Map<String, Object> next = new LinkedHashMap<>();
            if (query != null && query.get("limit") != null) {
                next.put("limit", query.get("limit"));
            }
            next.put("page_info", pageInfo);
            return exchange("GET", path, next, null, type);
        }, 1);
    }

    /** The {@code page_info} of the next page from the {@code Link} header, or null on the last page. */
    public static String nextPageInfo(RestResponse<?> response) {
        String link = response.header("Link");
        Matcher next = link == null ? null : NEXT_LINK.matcher(link);
        if (next == null || !next.find()) {
            return null;
        }
        Matcher pageInfo = PAGE_INFO.matcher(next.group(1));
        // decoded here, because the pipeline encodes every query value
        return pageInfo.find() ? URLDecoder.decode(pageInfo.group(1), StandardCharsets.UTF_8) : null;
    }
}
