package io.github.astroryan.commerce.http;

import io.github.astroryan.commerce.StoreRef;

import java.util.Map;
import java.util.Objects;

/**
 * One GraphQL request.
 *
 * @param operation     the name of the operation for listeners and logs
 * @param variables     null for none
 * @param operationName null unless the document holds several operations
 * @param replaySafety  generated operations set it from the schema; null for a raw document, which
 *                      {@link GraphQlOperationInspector} then reads, together with the variables as
 *                      the {@link GraphQlInvoker} wrote them into the request body
 */
public record GraphQlCall(StoreRef store, String operation, String document, Map<String, Object> variables,
                          String operationName, ReplaySafety replaySafety) {

    public GraphQlCall {
        Objects.requireNonNull(store, "store");
        Objects.requireNonNull(document, "document");
    }

    /** A raw document: whether it may be sent again is read from the document. */
    public static GraphQlCall raw(StoreRef store, String document, Map<String, Object> variables) {
        return new GraphQlCall(store, "graphql", document, variables, null, null);
    }

    /**
     * For logs: the store, the operation and the names of the variables. Never the document or a
     * variable's value: an input can hold a password, and a document literal values.
     */
    @Override
    public String toString() {
        return "GraphQlCall[" + store + " " + operation + ", variables="
            + (variables == null ? "[]" : variables.keySet()) + ", replaySafety=" + replaySafety + "]";
    }
}
