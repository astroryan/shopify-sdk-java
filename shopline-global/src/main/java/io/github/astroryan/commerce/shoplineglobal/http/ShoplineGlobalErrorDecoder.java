package io.github.astroryan.commerce.shoplineglobal.http;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.http.ErrorDecoder;
import io.github.astroryan.commerce.http.HttpResult;

import java.io.IOException;
import java.util.Map;

/**
 * Reads SHOPLINE global's three error shapes:
 * <ul>
 *   <li>Admin REST and GraphQL: an HTTP status of 400 or more with {@code {"errors": "<text>"}} and the
 *       response header {@code traceId};</li>
 *   <li>Admin GraphQL: HTTP 200 with {@code errors[].message} and {@code errors[].extensions.code};</li>
 *   <li>the token endpoints: {@code {code, i18nCode, message, data, traceId}} ({@link #tokenFailure}).</li>
 * </ul>
 * All of it is from the documentation ("HTTP status codes", "GraphQL Admin API reference", "App
 * authorization"); no body was seen from a real store yet.
 */
public final class ShoplineGlobalErrorDecoder implements ErrorDecoder {

    /** The response header that carries the platform's ID of the request. */
    public static final String TRACE_ID = "traceId";

    // GraphQL codes in a 200 response. The first two are the throttle signal: the request is sent again.
    private static final Map<String, ErrorKind> GRAPHQL_CODES = Map.of(
        "TOO_MANY_REQUESTS", ErrorKind.RATE_LIMITED,
        "REQUEST_LIMIT_EXCEEDED", ErrorKind.RATE_LIMITED,
        "DATA_NOT_EXIST", ErrorKind.NOT_FOUND,
        "SYSTEM_ERROR", ErrorKind.SERVER,
        "REMOTE_ERROR", ErrorKind.SERVER,
        "INNER_FAIL", ErrorKind.SERVER,
        "FAIL", ErrorKind.SERVER);

    // i18nCode of the token endpoints
    private static final Map<String, ErrorKind> TOKEN_CODES = Map.of(
        "REQUEST_FREQUENTLY", ErrorKind.RATE_LIMITED,
        "OAUTH_CODE_INVALID", ErrorKind.REAUTHORIZATION_REQUIRED,
        "STORE_NOT_INSTALL_APP", ErrorKind.REAUTHORIZATION_REQUIRED,
        "APP_AUDIT_NOT_PASS", ErrorKind.REAUTHORIZATION_REQUIRED,
        "STORE_INFORMATION_ERROR", ErrorKind.STORE_UNAVAILABLE,
        "REQUEST_NOT_IN_APP_IP_WHITELIST", ErrorKind.PERMISSION);

    private final ObjectMapper mapper;
    private final boolean graphQl;

    private ShoplineGlobalErrorDecoder(ObjectMapper mapper, boolean graphQl) {
        this.mapper = mapper;
        this.graphQl = graphQl;
    }

    /** For Admin REST: a failure is an HTTP status of 400 or more. */
    public static ShoplineGlobalErrorDecoder rest(ObjectMapper mapper) {
        return new ShoplineGlobalErrorDecoder(mapper, false);
    }

    /** For Admin GraphQL: also a 200 response that has {@code errors}. */
    public static ShoplineGlobalErrorDecoder graphQl(ObjectMapper mapper) {
        return new ShoplineGlobalErrorDecoder(mapper, true);
    }

    @Override
    public CommerceException decode(StoreRef store, HttpResult result) {
        if (result.status() >= 400) {
            JsonNode errors = tree(result).path("errors");
            String text = errors.isTextual() ? errors.asText() : errors.isMissingNode() ? null : errors.toString();
            return CommerceException
                .builder(kindOf(result.status()), "HTTP " + result.status() + (text != null ? ": " + text : ""))
                .store(store)
                .httpStatus(result.status())
                .requestId(result.header(TRACE_ID))
                .rawBody(result.bodyText())
                .retryAfter(ErrorDecoder.retryAfter(result))
                .build();
        }
        if (!graphQl) {
            return null;
        }
        JsonNode first = tree(result).path("errors").path(0);
        if (first.isMissingNode()) {
            return null;
        }
        String code = first.path("extensions").path("code").asText(null);
        // Without a known code it is a fault of the document: its syntax, its depth, an illegal parameter
        ErrorKind kind = code == null ? ErrorKind.VALIDATION : GRAPHQL_CODES.getOrDefault(code, ErrorKind.VALIDATION);
        return CommerceException.builder(kind, first.path("message").asText("GraphQL error"))
            .store(store)
            .httpStatus(result.status())
            .platformCode(code)
            .requestId(result.header(TRACE_ID))
            .rawBody(result.bodyText())
            .build();
    }

    /**
     * 433 to 436 are security blocks and count, like 402 and 423, as "store unavailable": never sent
     * again. 405 is an endpoint removed in this version and 501 one that is not open to this store; 501
     * must not count as a server error, which a read would be sent again for.
     */
    private static ErrorKind kindOf(int status) {
        return switch (status) {
            case 433, 434, 435, 436 -> ErrorKind.STORE_UNAVAILABLE;
            case 405, 501 -> ErrorKind.UNSUPPORTED;
            default -> ErrorKind.ofHttpStatus(status);
        };
    }

    /**
     * The failure a token endpoint reports. The documentation calls {@code code} "the HTTP status code"
     * and does not say whether the HTTP status itself is 500, so the envelope decides and the status is
     * only recorded.
     *
     * @param envelope the parsed response body; a missing node when it was not JSON
     */
    public static CommerceException tokenFailure(StoreRef store, HttpResult result, JsonNode envelope) {
        String code = envelope.path("i18nCode").asText(null);
        ErrorKind fallback = result.status() >= 400 ? ErrorKind.ofHttpStatus(result.status()) : ErrorKind.SERVER;
        ErrorKind kind = code == null ? fallback : TOKEN_CODES.getOrDefault(code, ErrorKind.SERVER);
        String message = envelope.path("message").asText(null);
        return CommerceException
            .builder(kind, "The token request failed: " + (code != null ? code : "HTTP " + result.status())
                + (message != null ? " (" + message + ")" : ""))
            .store(store)
            .httpStatus(result.status())
            .platformCode(code)
            .requestId(envelope.path("traceId").asText(result.header(TRACE_ID)))
            .rawBody(result.bodyText())
            .build();
    }

    private JsonNode tree(HttpResult result) {
        try {
            JsonNode tree = mapper.readTree(result.body());
            return tree != null ? tree : mapper.missingNode();
        } catch (IOException e) {
            // Not JSON (an HTML page of a gateway, for example): the status alone decides
            return mapper.missingNode();
        }
    }
}
