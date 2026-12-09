package io.github.astroryan.commerce.shopify.rest;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.FieldError;
import io.github.astroryan.commerce.error.ReauthorizationRequiredException;
import io.github.astroryan.commerce.error.ValidationException;
import io.github.astroryan.commerce.http.RestResponse;
import io.github.astroryan.commerce.shopify.MockShopify;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/** The generic REST client on a mock server. */
class ShopifyRestClientTest {

    private final MockShopify mock = new MockShopify().withToken("access-1");
    private final ShopifyRestClient rest = mock.shopify.rest(MockShopify.STORE);

    @AfterEach
    void close() {
        mock.close();
    }

    @Test
    void aGetGoesToTheVersionedPathWithTheStoresToken() {
        mock.enqueueJson("{\"order\": {\"id\": 450789469}}");

        JsonNode body = rest.get("/orders/450789469.json", JsonNode.class).block();

        assertThat(body.path("order").path("id").asLong()).isEqualTo(450789469L);
        RecordedRequest request = mock.takeRequest();
        assertThat(request.getMethod()).isEqualTo("GET");
        assertThat(request.getPath()).isEqualTo("/admin/api/2026-10/orders/450789469.json");
        assertThat(request.getHeader("X-Shopify-Access-Token")).isEqualTo("access-1");
    }

    @Test
    void writesSendJsonAndADeleteCompletesEmpty() {
        mock.enqueue(201, "{\"script_tag\": {\"id\": 1}}");
        mock.enqueueJson("{\"script_tag\": {\"id\": 1}}");
        mock.enqueueJson("{}");

        rest.post("/script_tags.json", Map.of("script_tag", Map.of("event", "onload")), JsonNode.class).block();
        rest.put("/script_tags/1.json", Map.of("script_tag", Map.of("id", 1)), JsonNode.class).block();
        rest.delete("/script_tags/1.json").block();

        RecordedRequest post = mock.takeRequest();
        assertThat(post.getMethod()).isEqualTo("POST");
        assertThat(post.getBody().readUtf8()).isEqualTo("{\"script_tag\":{\"event\":\"onload\"}}");
        assertThat(mock.takeRequest().getMethod()).isEqualTo("PUT");
        assertThat(mock.takeRequest().getMethod()).isEqualTo("DELETE");
    }

    @Test
    void pagesFollowTheLinkHeaderWithPageInfoAndLimitOnly() {
        String next = mock.server.url("/admin/api/2026-10/products.json?limit=2&page_info=abc%3D") + "";
        mock.server.enqueue(new MockResponse().setBody("{\"products\": [{\"id\": 1}, {\"id\": 2}]}")
            .setHeader("Link", "<" + next.replace("abc%3D", "prev") + ">; rel=\"previous\", <" + next + ">; rel=\"next\""));
        mock.enqueueJson("{\"products\": [{\"id\": 3}]}");
        Map<String, Object> query = new LinkedHashMap<>();
        query.put("limit", 2);
        query.put("status", "active");

        List<RestResponse<JsonNode>> pages = rest.pages("/products.json", query, JsonNode.class).collectList().block();

        assertThat(pages).hasSize(2);
        assertThat(pages.get(1).body().path("products").get(0).path("id").asInt()).isEqualTo(3);
        assertThat(mock.takeRequest().getPath()).isEqualTo("/admin/api/2026-10/products.json?limit=2&status=active");
        assertThat(mock.takeRequest().getPath()).isEqualTo("/admin/api/2026-10/products.json?limit=2&page_info=abc%3D");
    }

    @Test
    void a429IsSentAgainAfterRetryAfterAlsoForAWrite() {
        mock.server.enqueue(new MockResponse().setResponseCode(429).setHeader("Retry-After", "0.2")
            .setHeader("X-Shopify-Shop-Api-Call-Limit", "40/40").setBody("{\"errors\": \"Exceeded 2 calls per second for api client.\"}"));
        mock.enqueue(201, "{\"script_tag\": {\"id\": 1}}");

        rest.post("/script_tags.json", Map.of(), JsonNode.class).block();

        assertThat(mock.server.getRequestCount()).isEqualTo(2);
    }

    @Test
    void aWriteAnsweredWith502IsSentOnce() {
        mock.enqueue(502, "");

        CommerceException failure = catchThrowableOfType(CommerceException.class,
            () -> rest.post("/script_tags.json", Map.of(), JsonNode.class).block());

        assertThat(failure.kind()).isEqualTo(ErrorKind.SERVER);
        assertThat(mock.server.getRequestCount()).isEqualTo(1);
    }

    @Test
    void errorBodiesAreReadInTheirThreeShapes() {
        mock.server.enqueue(new MockResponse().setResponseCode(422).setHeader("X-Request-Id", "request-1")
            .setBody("{\"errors\": {\"title\": [\"can't be blank\"], \"base\": [\"is invalid\"]}}"));
        mock.enqueue(404, "{\"errors\": \"Not Found\"}");
        mock.enqueue(403, "{\"errors\": \"Non-expiring access tokens are no longer accepted for the Admin API.\"}");

        ValidationException invalid = catchThrowableOfType(ValidationException.class, () -> rest.post("/products.json", Map.of(), JsonNode.class).block());
        CommerceException missing = catchThrowableOfType(CommerceException.class, () -> rest.get("/products/1.json", JsonNode.class).block());
        CommerceException rejectedToken = catchThrowableOfType(CommerceException.class, () -> rest.get("/shop.json", JsonNode.class).block());

        assertThat(invalid.fieldErrors()).containsExactly(new FieldError("title", "can't be blank", null), new FieldError("base", "is invalid", null));
        assertThat(invalid.requestId()).isEqualTo("request-1");
        assertThat(invalid.httpStatus()).isEqualTo(422);
        assertThat(missing.kind()).isEqualTo(ErrorKind.NOT_FOUND);
        assertThat(missing).hasMessage("HTTP 404: Not Found");
        assertThat(rejectedToken).isInstanceOf(ReauthorizationRequiredException.class);
    }
}
