package io.github.astroryan.commerce.shopify.http;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.FieldError;
import io.github.astroryan.commerce.graphql.Operation;
import io.github.astroryan.commerce.http.GraphQlCall;
import io.github.astroryan.commerce.http.GraphQlInvoker;
import io.github.astroryan.commerce.http.ReplaySafety;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What the Admin and the Storefront client do alike with a generated operation: send it through the
 * pipeline, turn the user errors of a mutation's payload into an exception, and read the result.
 */
public final class ShopifyGraphQl {

    private final GraphQlInvoker invoker;
    private final ObjectMapper mapper;
    private final StoreRef store;

    public ShopifyGraphQl(GraphQlInvoker invoker, ObjectMapper mapper, StoreRef store) {
        this.invoker = invoker;
        this.mapper = mapper;
        this.store = store;
    }

    public StoreRef store() {
        return store;
    }

    /**
     * @param request the operation's request, or the request for one of its pages
     * @return the value of the root field; empty when Shopify answers with null (a resource that does not exist)
     */
    public <T> Mono<T> send(Operation<T> operation, Operation.Request request) {
        ReplaySafety safety = operation.replaySafe() ? ReplaySafety.SAFE : ReplaySafety.UNSAFE;
        return invoker.invoke(new GraphQlCall(store, operation.operationName(), request.document(), request.variables(), null, safety))
            .flatMap(result -> {
                failOnUserErrors(operation, result.data());
                try {
                    return Mono.justOrEmpty(operation.read(result.data(), mapper));
                } catch (JsonProcessingException e) {
                    return Mono.error(CommerceException
                        .builder(ErrorKind.SERVER, "The response of " + operation.operationName() + " cannot be read: " + e.getOriginalMessage())
                        .store(store).cause(e).build());
                }
            });
    }

    /**
     * A document of the caller's own. Whether it may be sent again is read from the document and the
     * variables as they are sent: a query may; a mutation only when each of its root fields carries an
     * idempotency key in the form the stored schema documents for that field ({@code @idempotent(key: ..)}
     * for the mutations whose description names the directive, the argument {@code idempotencyKey} for
     * those that have it). A key inside an input object ({@code subscriptionBillingAttemptCreate}) is not
     * read from a raw document: send that mutation as a generated operation to have it sent again.
     */
    public Mono<JsonNode> raw(String document, Map<String, Object> variables) {
        return invoker.invoke(GraphQlCall.raw(store, document, variables))
            .flatMap(result -> Mono.justOrEmpty(result.data()));
    }

    // A mutation that Shopify refused reports it in its payload, with HTTP 200 and no top-level error
    private void failOnUserErrors(Operation<?> operation, JsonNode data) {
        JsonNode payload = data == null ? null : data.get(operation.operationName());
        if (payload == null || !payload.isObject()) {
            return;
        }
        List<FieldError> errors = new ArrayList<>();
        for (String field : operation.userErrorFields()) {
            for (JsonNode error : payload.path(field)) {
                List<String> path = new ArrayList<>();
                error.path("field").forEach(part -> path.add(part.asText()));
                errors.add(new FieldError(path.isEmpty() ? null : String.join(".", path),
                    error.path("message").asText(null), error.path("code").asText(null)));
            }
        }
        if (!errors.isEmpty()) {
            FieldError first = errors.get(0);
            throw CommerceException.builder(ErrorKind.VALIDATION, operation.operationName() + ": " + first.message())
                .store(store)
                .httpStatus(200)
                .platformCode(first.code())
                .fieldErrors(errors)
                .rawBody(payload.toString())
                .build();
        }
    }
}
