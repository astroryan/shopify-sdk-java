package io.github.astroryan.commerce.shopify.admin;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.shopify.graphql.Connection;
import io.github.astroryan.commerce.shopify.graphql.Operation;
import io.github.astroryan.commerce.shopify.http.ShopifyCostThrottle;
import io.github.astroryan.commerce.shopify.http.ShopifyGraphQl;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Map;

/**
 * The Admin GraphQL API of one store. The operations are the generated ones of
 * {@code AdminQueries} and {@code AdminMutations} in the package of the API version; any other
 * document goes through {@link #raw}.
 *
 * <pre>{@code
 * admin.execute(AdminQueries.product(id).select(p -> p.title().variants(10, v -> v.sku().price())));
 * admin.execute(AdminMutations.productCreate().product(input).select(r -> r.product(p -> p.id())));
 * admin.paginate(AdminQueries.orders().query("status:open"), 50);
 * }</pre>
 */
public final class ShopifyAdminClient {

    /** What an unknown document reserves in the cost bucket: it waits only for an empty bucket. */
    private static final int RAW_RESERVE = 1;

    private final ShopifyGraphQl graphQl;
    private final ShopifyCostThrottle throttle;

    /** Made by {@code Shopify.admin(store)}. */
    public ShopifyAdminClient(ShopifyGraphQl graphQl, ShopifyCostThrottle throttle) {
        this.graphQl = graphQl;
        this.throttle = throttle;
    }

    public StoreRef store() {
        return graphQl.store();
    }

    /**
     * Sends the operation and reads its result. It completes empty when Shopify answers with null (a
     * resource that does not exist). It fails with a {@code ValidationException} before anything is
     * sent when the estimated cost of the selection is above {@link ShopifyQueryCost#LIMIT}, and
     * after the response when a mutation's payload has user errors, which are always selected.
     */
    public <T> Mono<T> execute(Operation<T> operation) {
        return Mono.defer(() -> send(operation, operation.request(), null));
    }

    /**
     * All nodes of a connection, one page after the other as the subscriber asks for more.
     *
     * @param pageSize how many nodes one request asks for; at most 250
     */
    public <T> Flux<T> paginate(Operation<Connection<T>> operation, int pageSize) {
        return Flux.defer(() -> send(operation, operation.request(pageSize, null), pageSize))
            .expand(page -> page.nextCursor() == null ? Mono.empty()
                : send(operation, operation.request(pageSize, page.nextCursor()), pageSize))
            // one page is asked for ahead of the subscriber at most
            .concatMapIterable(Connection::nodes, 1);
    }

    /**
     * Sends any document and returns the {@code data} object. Its cost is not estimated, and whether it
     * may be sent again after an unknown outcome is read from the document.
     */
    public Mono<JsonNode> raw(String document, Map<String, Object> variables) {
        return throttle.reserve(RAW_RESERVE).then(graphQl.raw(document, variables));
    }

    private <T> Mono<T> send(Operation<T> operation, Operation.Request request, Integer pageSize) {
        int cost;
        try {
            cost = ShopifyQueryCost.estimate(operation, pageSize);
        } catch (IllegalArgumentException e) {
            return Mono.error(refused(e.getMessage()));
        }
        if (cost > ShopifyQueryCost.LIMIT) {
            return Mono.error(refused(operation.operationName() + " was not sent: its estimated cost of " + cost
                + " points is above the limit of " + ShopifyQueryCost.LIMIT + " for one query. Select fewer nested fields or a smaller page."));
        }
        return throttle.reserve(cost).then(graphQl.send(operation, request));
    }

    private CommerceException refused(String message) {
        return CommerceException.builder(ErrorKind.VALIDATION, message).store(store()).build();
    }
}
