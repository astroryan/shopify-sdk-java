package io.github.astroryan.commerce.shoplineasia.http;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.RateLimitedException;
import io.github.astroryan.commerce.error.ValidationException;
import io.github.astroryan.commerce.http.HttpResult;
import io.github.astroryan.commerce.json.CommerceJson;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The error shapes of the reference pages. Every body below is an example or a schema of the
 * documentation (docs, 2026-12-09), not a recorded response.
 */
class ShoplineAsiaErrorDecoderTest {

    private static final StoreRef STORE = StoreRef.of(Platform.SHOPLINE_ASIA, "5e840cae77cb07003243f7c7");

    private final ShoplineAsiaErrorDecoder decoder = new ShoplineAsiaErrorDecoder(CommerceJson.mapper());

    private CommerceException decode(int status, String body) {
        return decoder.decode(STORE, new HttpResult(status, Map.of("Content-Type", List.of("application/json")),
            body.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    @DisplayName("Should return null for a success")
    void successIsNoFailure() {
        assertThat(decode(200, "{\"items\":[]}")).isNull();
        assertThat(decode(201, "")).isNull();
    }

    @Test
    @DisplayName("Should read the shape {message, code, extras} of the NotFoundError schema")
    void readsMessageShape() {
        CommerceException failure = decode(404, "{\"message\":\"Unable to find the resource\",\"code\":\"NOT_FOUND\",\"extras\":{}}");

        assertThat(failure.kind()).isEqualTo(ErrorKind.NOT_FOUND);
        assertThat(failure.httpStatus()).isEqualTo(404);
        assertThat(failure.platformCode()).isEqualTo("NOT_FOUND");
        assertThat(failure.getMessage()).isEqualTo("HTTP 404: Unable to find the resource");
        assertThat(failure.store()).isEqualTo(STORE);
        assertThat(failure.platform()).isEqualTo(Platform.SHOPLINE_ASIA);
        assertThat(failure.rawBody()).contains("\"extras\"");
    }

    @Test
    @DisplayName("Should read the shape {error, code, caused_by} of the same 404's example, with the code in its other style")
    void readsErrorStringShape() {
        CommerceException failure = decode(404, "{\"error\":\"Not found.\",\"code\":\"NotFoundError\",\"caused_by\":null}");

        assertThat(failure.kind()).isEqualTo(ErrorKind.NOT_FOUND);
        assertThat(failure.platformCode()).isEqualTo("NotFoundError");
        assertThat(failure.getMessage()).isEqualTo("HTTP 404: Not found.");
    }

    @Test
    @DisplayName("Should keep the joined messages of a 422 as one validation message")
    void readsUnprocessableEntity() {
        CommerceException failure = decode(422,
            "{\"error\":\"Product(5d3594c276e7ec003b7021c0) not found., Order subtotal error., Order total error.\","
                + "\"code\":\"UnprocessableEntityError\"}");

        assertThat(failure).isInstanceOf(ValidationException.class);
        assertThat(failure.platformCode()).isEqualTo("UnprocessableEntityError");
        assertThat(failure.getMessage()).contains("Order subtotal error.", "Order total error.");
    }

    @Test
    @DisplayName("Should join an error array and leave the code empty when the body has none")
    void readsErrorArrayShape() {
        CommerceException failure = decode(400, "{\"error\":[\"price is required\",\"title_translations is required\"]}");

        assertThat(failure).isInstanceOf(ValidationException.class);
        assertThat(failure.platformCode()).isNull();
        assertThat(failure.getMessage()).isEqualTo("HTTP 400: price is required; title_translations is required");
    }

    @Test
    @DisplayName("Should make a throttled response RATE_LIMITED without a wait, so the retry policy backs off by itself")
    void readsRateLimit() {
        CommerceException failure = decode(429,
            "{\"error\":\"Rate limit exceeded for attempts to access Open API. please try again later\",\"code\":\"RateLimitExceeded\"}");

        assertThat(failure).isInstanceOf(RateLimitedException.class);
        assertThat(((RateLimitedException) failure).retryAfter()).isNull();
        assertThat(failure.httpStatus()).isEqualTo(429);
        assertThat(failure.platformCode()).isEqualTo("RateLimitExceeded");
    }

    @Test
    @DisplayName("Should decide by the status alone when the body is not JSON or is empty")
    void fallsBackToTheStatus() {
        CommerceException gateway = decode(502, "<html><body>Bad Gateway</body></html>");
        assertThat(gateway.kind()).isEqualTo(ErrorKind.SERVER);
        assertThat(gateway.getMessage()).isEqualTo("HTTP 502");
        assertThat(gateway.platformCode()).isNull();
        assertThat(gateway.rawBody()).contains("Bad Gateway");

        assertThat(decode(401, "").kind()).isEqualTo(ErrorKind.AUTHENTICATION);
        assertThat(decode(403, "{}").kind()).isEqualTo(ErrorKind.PERMISSION);
    }
}
