package io.github.astroryan.commerce.http;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * The parts of a GraphQL response, each null when the response does not have it.
 *
 * @param errors present only when the platform's {@link ErrorDecoder} let a response with errors
 *               pass (partial data)
 */
public record GraphQlResult(JsonNode data, JsonNode errors, JsonNode extensions) {
}
