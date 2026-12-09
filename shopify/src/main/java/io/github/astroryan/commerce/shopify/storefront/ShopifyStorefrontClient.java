package io.github.astroryan.commerce.shopify.storefront;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.shopify.graphql.Connection;
import io.github.astroryan.commerce.shopify.graphql.Operation;
import io.github.astroryan.commerce.shopify.http.ShopifyGraphQl;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Map;
import java.util.function.Function;

/**
 * The Storefront API of one store. The operations are the generated ones of
 * {@code StorefrontQueries} and {@code StorefrontMutations} in the package of the API version; any
 * other document goes through {@link #raw}. Shopify publishes no cost rule for this API, so no
 * selection is refused before it is sent, and nothing is throttled on the client.
 */
public final class ShopifyStorefrontClient {

    private final Function<String, ShopifyGraphQl> forBuyerIp;
    private final ShopifyGraphQl graphQl;

    /**
     * Made by {@code Shopify.storefront(store, access)}.
     *
     * @param forBuyerIp the pipeline that sends the given buyer IP address with every request; null for none
     */
    public ShopifyStorefrontClient(Function<String, ShopifyGraphQl> forBuyerIp, String buyerIp) {
        this.forBuyerIp = forBuyerIp;
        this.graphQl = forBuyerIp.apply(buyerIp);
    }

    public StoreRef store() {
        return graphQl.store();
    }

    /**
     * A client whose requests carry {@code Shopify-Storefront-Buyer-IP}. Shopify asks for it on
     * every request that a server makes with a private token on behalf of a buyer.
     */
    public ShopifyStorefrontClient withBuyerIp(String buyerIp) {
        return new ShopifyStorefrontClient(forBuyerIp, buyerIp);
    }

    /**
     * Sends the operation and reads its result. It completes empty when Shopify answers with null,
     * and fails with a {@code ValidationException} when a mutation's payload has user errors.
     */
    public <T> Mono<T> execute(Operation<T> operation) {
        return Mono.defer(() -> graphQl.send(operation, operation.request()));
    }

    /** All nodes of a connection, one page after the other as the subscriber asks for more. */
    public <T> Flux<T> paginate(Operation<Connection<T>> operation, int pageSize) {
        return Flux.defer(() -> graphQl.send(operation, operation.request(pageSize, null)))
            .expand(page -> page.nextCursor() == null ? Mono.empty()
                : graphQl.send(operation, operation.request(pageSize, page.nextCursor())))
            .concatMapIterable(Connection::nodes, 1);
    }

    /** Sends any document and returns the {@code data} object. */
    public Mono<JsonNode> raw(String document, Map<String, Object> variables) {
        return graphQl.raw(document, variables);
    }
}
