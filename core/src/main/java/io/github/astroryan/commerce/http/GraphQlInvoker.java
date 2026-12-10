package io.github.astroryan.commerce.http;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * What GraphQL clients call: posts a {@link GraphQlCall} to the store's endpoint through the
 * {@link ApiCallExecutor} and returns the parts of the response.
 *
 * GraphQL errors in a 200 response are the business of the platform's {@link ErrorDecoder}: it
 * turns a throttle code into {@code RATE_LIMITED}, so that the request is sent again, and the
 * other errors into the exception the caller gets.
 */
public final class GraphQlInvoker {

    private final ApiCallExecutor executor;
    private final ObjectMapper mapper;
    private final Function<StoreRef, URI> endpoint;
    private final GraphQlIdempotency idempotency;

    /**
     * An invoker for a platform without idempotency keys: no raw mutation is sent again.
     *
     * @param endpoint the GraphQL URL of a store
     */
    public GraphQlInvoker(ApiCallExecutor executor, ObjectMapper mapper, Function<StoreRef, URI> endpoint) {
        this(executor, mapper, endpoint, GraphQlIdempotency.NONE);
    }

    /**
     * @param endpoint    the GraphQL URL of a store
     * @param idempotency the mutations of the endpoint's schema that take an idempotency key, by which a raw
     *                    document ({@link GraphQlCall#raw}) is judged
     */
    public GraphQlInvoker(ApiCallExecutor executor, ObjectMapper mapper, Function<StoreRef, URI> endpoint,
                          GraphQlIdempotency idempotency) {
        this.executor = Objects.requireNonNull(executor, "executor");
        this.mapper = Objects.requireNonNull(mapper, "mapper");
        this.endpoint = Objects.requireNonNull(endpoint, "endpoint");
        this.idempotency = Objects.requireNonNull(idempotency, "idempotency");
    }

    public Mono<GraphQlResult> invoke(GraphQlCall call) {
        return Mono.defer(() -> {
            // An insertion-ordered map, so that a resend is byte for byte the same request
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("query", call.document());
            if (call.variables() != null) {
                payload.put("variables", call.variables());
            }
            if (call.operationName() != null) {
                payload.put("operationName", call.operationName());
            }
            // The variables are read once, here. Everything after this line works on these bytes, so a
            // caller that changes its map meanwhile changes neither the request nor what is decided about it
            byte[] body;
            try {
                body = mapper.writeValueAsBytes(payload);
            } catch (JsonProcessingException e) {
                return Mono.error(CommerceException
                    .builder(ErrorKind.VALIDATION, "The variables of " + call.operation() + " cannot be written as JSON")
                    .store(call.store()).cause(e).build());
            }
            Map<String, List<String>> headers = new LinkedHashMap<>();
            headers.put("Content-Type", List.of("application/json"));
            headers.put("Accept", List.of("application/json"));
            HttpCall request = new HttpCall("POST", endpoint.apply(call.store()), headers, body);

            ReplaySafety safety = call.replaySafety() != null ? call.replaySafety() : safetyOfSent(body);

            return executor.execute(call.store(), call.operation(), request, safety)
                .map(result -> read(call, result));
        });
    }

    // Judges a raw document by the body that is sent, not by the objects it was written from
    private ReplaySafety safetyOfSent(byte[] body) {
        try {
            JsonNode sent = mapper.readTree(body);
            JsonNode document = sent.get("query");
            if (document == null || !document.isTextual()) {
                return ReplaySafety.UNSAFE;
            }
            return GraphQlOperationInspector.replaySafetyOfSent(document.textValue(), sent.get("variables"), idempotency);
        } catch (IOException | RuntimeException e) {
            return ReplaySafety.UNSAFE;
        }
    }

    private GraphQlResult read(GraphQlCall call, HttpResult result) {
        try {
            JsonNode tree = mapper.readTree(result.body());
            if (tree == null || !tree.isObject()) {
                throw new IOException("not a JSON object");
            }
            return new GraphQlResult(present(tree.get("data")), present(tree.get("errors")), present(tree.get("extensions")));
        } catch (IOException e) {
            throw CommerceException
                .builder(ErrorKind.SERVER, "The response of " + call.operation() + " cannot be read: " + e.getMessage())
                .store(call.store()).httpStatus(result.status()).rawBody(result.bodyText()).cause(e).build();
        }
    }

    private static JsonNode present(JsonNode node) {
        return node == null || node.isNull() ? null : node;
    }
}
