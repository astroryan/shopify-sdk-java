package io.github.astroryan.commerce.shoplineasia.http;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.http.ErrorDecoder;
import io.github.astroryan.commerce.http.HttpResult;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads the error bodies of the SHOPLINE Asia Open API. The kind comes from the HTTP status; the
 * body adds the message and the code. The reference shows these shapes, sometimes two for one
 * status:
 * <pre>
 * {"message": "...", "code": "NOT_FOUND", "extras": {}}
 * {"error": "Not found.", "code": "NotFoundError", "caused_by": null}
 * {"error": ["...", "..."]}
 * {"error": "Rate limit exceeded ...", "code": "RateLimitExceeded"}      (HTTP 429)
 * </pre>
 * The code is kept as the platform sent it, in either of its two naming styles. A throttled
 * response carries no wait, so the retry policy waits 1, 2 and 4 seconds.
 *
 * Not confirmed with a live store: the bodies of 401 and 403, which no reference page shows.
 *
 * Source: the {@code responses} of the reference pages (assembled in {@code spec/openapi.json}) and
 * https://open-api.docs.shoplineapp.com/docs/openapi-request-example (read 2026-12-09).
 */
public final class ShoplineAsiaErrorDecoder implements ErrorDecoder {

    private final ObjectMapper mapper;

    public ShoplineAsiaErrorDecoder(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public CommerceException decode(StoreRef store, HttpResult result) {
        if (result.status() < 400) {
            return null;
        }
        JsonNode body = read(result);
        String message = message(body);
        JsonNode code = body.path("code");
        // What ErrorDecoder.fromStatus sets, with the platform's text in the message: the builder
        // takes its message only at creation
        return CommerceException
            .builder(ErrorKind.ofHttpStatus(result.status()),
                "HTTP " + result.status() + (message != null ? ": " + message : ""))
            .store(store)
            .httpStatus(result.status())
            .rawBody(result.bodyText())
            .retryAfter(ErrorDecoder.retryAfter(result))
            .platformCode(code.isValueNode() && !code.isNull() ? code.asText() : null)
            .build();
    }

    private JsonNode read(HttpResult result) {
        try {
            JsonNode body = mapper.readTree(result.body());
            return body != null ? body : mapper.missingNode();
        } catch (IOException e) {
            // An HTML error page of a gateway: the status alone decides
            return mapper.missingNode();
        }
    }

    /** {@code error} as a string or as an array of strings, otherwise {@code message}. */
    private static String message(JsonNode body) {
        JsonNode error = body.path("error");
        if (error.isArray()) {
            List<String> parts = new ArrayList<>();
            error.forEach(part -> parts.add(part.isTextual() ? part.asText() : part.toString()));
            return parts.isEmpty() ? null : String.join("; ", parts);
        }
        if (error.isTextual() && !error.asText().isBlank()) {
            return error.asText();
        }
        JsonNode message = body.path("message");
        return message.isTextual() && !message.asText().isBlank() ? message.asText() : null;
    }
}
