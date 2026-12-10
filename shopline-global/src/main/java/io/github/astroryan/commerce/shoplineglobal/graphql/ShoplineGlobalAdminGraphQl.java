package io.github.astroryan.commerce.shoplineglobal.graphql;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.http.GraphQlCall;
import io.github.astroryan.commerce.http.GraphQlInvoker;
import io.github.astroryan.commerce.http.GraphQlOperationInspector;
import io.github.astroryan.commerce.http.ReplaySafety;
import reactor.core.publisher.Mono;

import java.util.Map;
import java.util.Objects;

/**
 * The Admin GraphQL API of one store, untyped: SHOPLINE publishes no schema for it, so there is nothing to
 * generate from. It covers what Admin REST lacks (B2B companies, member points and store credit, customer
 * segments, automatic discounts, translations) and has no order operations.
 *
 * <p>A response with {@code errors} is a failed {@code Mono} ({@code CommerceException} with the
 * platform's {@code extensions.code} as {@code platformCode()}), also when it carries partial data.
 * SHOPLINE has no idempotency key: a mutation is never sent again after an HTTP 5xx.
 */
public final class ShoplineGlobalAdminGraphQl {

    private final GraphQlInvoker invoker;
    private final ObjectMapper mapper;
    private final StoreRef store;

    public ShoplineGlobalAdminGraphQl(GraphQlInvoker invoker, ObjectMapper mapper, StoreRef store) {
        this.invoker = Objects.requireNonNull(invoker, "invoker");
        this.mapper = Objects.requireNonNull(mapper, "mapper");
        this.store = Objects.requireNonNull(store, "store");
    }

    /**
     * Sends a document.
     *
     * @param variables null for none
     * @return the {@code data} of the response; empty when it has none
     */
    public Mono<JsonNode> raw(String document, Map<String, Object> variables) {
        ReplaySafety safety = GraphQlOperationInspector.isMutation(document) ? ReplaySafety.UNSAFE : ReplaySafety.SAFE;
        return invoker.invoke(new GraphQlCall(store, "graphql", document, variables, null, safety))
            .mapNotNull(result -> result.data());
    }

    /** Sends a document and reads the {@code data} of the response into a class of the caller. */
    public <T> Mono<T> raw(String document, Map<String, Object> variables, Class<T> dataType) {
        return raw(document, variables).map(data -> mapper.convertValue(data, dataType));
    }
}
