package io.github.astroryan.commerce.shopify.http;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.FieldError;
import io.github.astroryan.commerce.http.ErrorDecoder;
import io.github.astroryan.commerce.http.HttpResult;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Reads Shopify's failures, for the GraphQL APIs and the REST Admin API alike:
 * <ul>
 *   <li>an HTTP error status, with {@code errors} or {@code error} of the body as a string, a list or
 *       an object of messages per field;</li>
 *   <li>a GraphQL response with status 200 and top-level {@code errors}: the kind comes from
 *       {@code extensions.code} of the first one. {@code THROTTLED} becomes {@code RATE_LIMITED} with
 *       the wait computed from the cost data, so the pipeline sends the request again.</li>
 * </ul>
 * User errors of a mutation's payload are not read here; the client that knows the operation does that.
 */
public final class ShopifyErrorDecoder implements ErrorDecoder {

    /** The header with Shopify's ID of a request. */
    static final String REQUEST_ID = "X-Request-Id";
    /** What the 403 body says when a public app sends a non-expiring offline token after 2027-04-01. */
    static final String NON_EXPIRING_REJECTED = "Non-expiring access tokens are no longer accepted";

    private static final Map<String, ErrorKind> GRAPHQL_CODES = Map.of(
        "THROTTLED", ErrorKind.RATE_LIMITED,
        "ACCESS_DENIED", ErrorKind.PERMISSION,
        "SHOP_INACTIVE", ErrorKind.STORE_UNAVAILABLE,
        "INTERNAL_SERVER_ERROR", ErrorKind.SERVER);

    private final ObjectMapper mapper;

    public ShopifyErrorDecoder(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public CommerceException decode(StoreRef store, HttpResult result) {
        JsonNode body = parse(result);
        if (result.status() >= 400) {
            return httpFailure(store, result, body);
        }
        JsonNode errors = body == null ? null : body.get("errors");
        if (errors == null || errors.isNull() || (errors.isArray() && errors.isEmpty())) {
            return null;
        }
        JsonNode first = errors.isArray() ? errors.get(0) : errors;
        String code = first.path("extensions").path("code").asText(null);
        ErrorKind kind = GRAPHQL_CODES.getOrDefault(code == null ? "" : code, ErrorKind.VALIDATION);
        String message = first.isTextual() ? first.asText() : first.path("message").asText("GraphQL error");
        return CommerceException.builder(kind, message)
            .store(store)
            .httpStatus(result.status())
            .platformCode(code)
            .requestId(result.header(REQUEST_ID))
            .rawBody(result.bodyText())
            .retryAfter(kind == ErrorKind.RATE_LIMITED ? throttleWait(body) : null)
            .build();
    }

    private CommerceException httpFailure(StoreRef store, HttpResult result, JsonNode body) {
        JsonNode errors = body == null ? null : body.has("errors") ? body.get("errors") : body.get("error");
        List<String> messages = new ArrayList<>();
        List<FieldError> fieldErrors = new ArrayList<>();
        if (errors != null && errors.isObject()) {
            errors.properties().forEach(field -> {
                for (JsonNode message : field.getValue().isArray() ? field.getValue() : List.of(field.getValue())) {
                    fieldErrors.add(new FieldError(field.getKey(), message.asText(), null));
                    messages.add(field.getKey() + " " + message.asText());
                }
            });
        } else if (errors != null && errors.isArray()) {
            errors.forEach(message -> messages.add(message.isTextual() ? message.asText() : message.path("message").asText(message.toString())));
        } else if (errors != null && !errors.isNull()) {
            messages.add(errors.asText());
        }
        String message = messages.isEmpty() ? "HTTP " + result.status() : "HTTP " + result.status() + ": " + String.join("; ", messages);
        boolean tokenRejected = result.status() == 403 && message.contains(NON_EXPIRING_REJECTED);
        ErrorKind kind = tokenRejected ? ErrorKind.REAUTHORIZATION_REQUIRED : ErrorKind.ofHttpStatus(result.status());
        return CommerceException.builder(kind, message)
            .store(store)
            .httpStatus(result.status())
            .requestId(result.header(REQUEST_ID))
            .fieldErrors(fieldErrors)
            .rawBody(result.bodyText())
            .retryAfter(ErrorDecoder.retryAfter(result))
            .build();
    }

    /** How long until the bucket holds the cost of the throttled query; null without cost data. */
    private static Duration throttleWait(JsonNode body) {
        JsonNode cost = body.path("extensions").path("cost");
        JsonNode status = cost.path("throttleStatus");
        double restoreRate = status.path("restoreRate").asDouble(0);
        if (!cost.has("requestedQueryCost") || !status.has("currentlyAvailable") || restoreRate <= 0) {
            return null;
        }
        double missing = cost.path("requestedQueryCost").asDouble() - status.path("currentlyAvailable").asDouble();
        return Duration.ofMillis(Math.max(0, (long) Math.ceil(missing / restoreRate * 1000)));
    }

    private JsonNode parse(HttpResult result) {
        if (result.body().length == 0) {
            return null;
        }
        try {
            return mapper.readTree(result.body());
        } catch (IOException e) {
            // not JSON: an HTML error page of a proxy, for example. The status decides.
            return null;
        }
    }
}
