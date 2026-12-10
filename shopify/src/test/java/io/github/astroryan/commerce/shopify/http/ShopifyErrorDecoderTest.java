package io.github.astroryan.commerce.shopify.http;

import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.RateLimitedException;
import io.github.astroryan.commerce.http.HttpResult;
import io.github.astroryan.commerce.json.CommerceJson;
import io.github.astroryan.commerce.shopify.MockShopify;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The decoder on the recorded error bodies of {@code fixtures/admin-graphql/errors}. */
class ShopifyErrorDecoderTest {

    private final ShopifyErrorDecoder decoder = new ShopifyErrorDecoder(CommerceJson.mapper());

    @Test
    void aSuccessfulResponseIsNoFailure() {
        assertThat(decode(200, MockShopify.fixture("admin-graphql/products/product.json"))).isNull();
        assertThat(decode(200, "{\"data\": {}, \"errors\": []}")).isNull();
        assertThat(decode(204, "")).isNull();
    }

    @Test
    void throttledIsRateLimitedWithTheWaitUntilTheBucketHoldsTheCost() {
        CommerceException withCost = decode(200, MockShopify.fixture("admin-graphql/errors/throttled.json"));
        CommerceException withoutCost = decode(200, MockShopify.fixture("admin-graphql/errors/throttled-without-cost.json"));

        // 100 points asked, 60 available, 100 restored per second
        assertThat(((RateLimitedException) withCost).retryAfter()).isEqualTo(Duration.ofMillis(400));
        assertThat(withCost.platformCode()).isEqualTo("THROTTLED");
        assertThat(withCost.httpStatus()).isEqualTo(200);
        assertThat(withoutCost.kind()).isEqualTo(ErrorKind.RATE_LIMITED);
        assertThat(((RateLimitedException) withoutCost).retryAfter()).isNull();
    }

    @Test
    void theOtherGraphQlCodesHaveTheirKinds() {
        CommerceException maxCost = decode(200, MockShopify.fixture("admin-graphql/errors/max-cost-exceeded.json"));

        assertThat(maxCost.kind()).isEqualTo(ErrorKind.VALIDATION);
        assertThat(maxCost.platformCode()).isEqualTo("MAX_COST_EXCEEDED");
        assertThat(decode(200, MockShopify.fixture("admin-graphql/errors/validation-error.json")).kind()).isEqualTo(ErrorKind.VALIDATION);
        assertThat(decode(200, error("ACCESS_DENIED")).kind()).isEqualTo(ErrorKind.PERMISSION);
        assertThat(decode(200, error("SHOP_INACTIVE")).kind()).isEqualTo(ErrorKind.STORE_UNAVAILABLE);
        assertThat(decode(200, error("INTERNAL_SERVER_ERROR")).kind()).isEqualTo(ErrorKind.SERVER);
    }

    @Test
    void anHttpErrorKeepsItsStatusRequestIdAndRetryAfter() {
        HttpResult throttled = new HttpResult(429, Map.of("retry-after", List.of("2.0"), "x-request-id", List.of("request-9")),
            "{\"errors\": \"Exceeded 2 calls per second for api client.\"}".getBytes(StandardCharsets.UTF_8));

        CommerceException failure = decoder.decode(MockShopify.STORE, throttled);

        assertThat(((RateLimitedException) failure).retryAfter()).isEqualTo(Duration.ofSeconds(2));
        assertThat(failure.requestId()).isEqualTo("request-9");
        assertThat(decode(402, "{\"errors\": \"Unavailable Shop\"}").kind()).isEqualTo(ErrorKind.STORE_UNAVAILABLE);
        assertThat(decode(423, "").kind()).isEqualTo(ErrorKind.STORE_UNAVAILABLE);
        assertThat(decode(401, "{\"errors\": \"[API] Invalid API key or access token\"}").httpStatus()).isEqualTo(401);
        // not JSON: the status decides
        assertThat(decode(502, "<html>Bad Gateway</html>").kind()).isEqualTo(ErrorKind.SERVER);
    }

    private CommerceException decode(int status, String body) {
        return decoder.decode(MockShopify.STORE, new HttpResult(status, Map.of(), body.getBytes(StandardCharsets.UTF_8)));
    }

    private static String error(String code) {
        return "{\"errors\": [{\"message\": \"m\", \"extensions\": {\"code\": \"" + code + "\"}}]}";
    }
}
