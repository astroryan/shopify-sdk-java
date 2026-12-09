package io.github.astroryan.commerce.shoplineglobal.graphql;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.graphql.Connection;
import io.github.astroryan.commerce.graphql.Operation;
import io.github.astroryan.commerce.http.GraphQlCall;
import io.github.astroryan.commerce.http.GraphQlInvoker;
import io.github.astroryan.commerce.http.GraphQlOperationInspector;
import io.github.astroryan.commerce.http.ReplaySafety;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Map;
import java.util.Objects;

/**
 * The Storefront API of one store, called with a Storefront access token. The operations are the generated
 * ones of {@code StorefrontQueries} and {@code StorefrontMutations} in the package
 * {@code storefront.v20260901}; any other document goes through {@link #raw}.
 *
 * <p>A response with {@code errors} is a failed {@code Mono}. A mutation that SHOPLINE refuses reports it in
 * its payload ({@code userErrors} or {@code customerUserErrors}, with HTTP 200): the schema has no common type
 * for these errors, so they are not turned into an exception. Select them and read them from the payload.
 * SHOPLINE has no idempotency key: a mutation is never sent again after an HTTP 5xx. Nothing is throttled on
 * the client, because the limit of this API is counted in computing time per buyer IP address.
 */
public final class ShoplineGlobalStorefront {

    private final GraphQlInvoker invoker;
    private final ObjectMapper mapper;
    private final StoreRef store;

    /** Made by {@code ShoplineGlobal.storefront(store, storefrontAccessToken)}. */
    public ShoplineGlobalStorefront(GraphQlInvoker invoker, ObjectMapper mapper, StoreRef store) {
        this.invoker = Objects.requireNonNull(invoker, "invoker");
        this.mapper = Objects.requireNonNull(mapper, "mapper");
        this.store = Objects.requireNonNull(store, "store");
    }

    public StoreRef store() {
        return store;
    }

    /** Sends the operation and reads its result. It completes empty when SHOPLINE answers with null. */
    public <T> Mono<T> execute(Operation<T> operation) {
        return Mono.defer(() -> send(operation, operation.request()));
    }

    /** All nodes of a connection, one page after the other as the subscriber asks for more. */
    public <T> Flux<T> paginate(Operation<Connection<T>> operation, int pageSize) {
        return Flux.defer(() -> send(operation, operation.request(pageSize, null)))
            .expand(page -> page.nextCursor() == null ? Mono.empty()
                : send(operation, operation.request(pageSize, page.nextCursor())))
            .concatMapIterable(Connection::nodes, 1);
    }

    /**
     * Sends any document.
     *
     * @param variables null for none
     * @return the {@code data} of the response; empty when it has none
     */
    public Mono<JsonNode> raw(String document, Map<String, Object> variables) {
        ReplaySafety safety = GraphQlOperationInspector.isMutation(document) ? ReplaySafety.UNSAFE : ReplaySafety.SAFE;
        return invoker.invoke(new GraphQlCall(store, "graphql", document, variables, null, safety))
            .mapNotNull(result -> result.data());
    }

    private <T> Mono<T> send(Operation<T> operation, Operation.Request request) {
        ReplaySafety safety = operation.replaySafe() ? ReplaySafety.SAFE : ReplaySafety.UNSAFE;
        return invoker.invoke(new GraphQlCall(store, operation.operationName(), request.document(), request.variables(), null, safety))
            .flatMap(result -> {
                try {
                    return Mono.justOrEmpty(operation.read(result.data(), mapper));
                } catch (JsonProcessingException e) {
                    return Mono.error(CommerceException
                        .builder(ErrorKind.SERVER, "The response of " + operation.operationName() + " cannot be read: " + e.getOriginalMessage())
                        .store(store).cause(e).build());
                }
            });
    }
}
