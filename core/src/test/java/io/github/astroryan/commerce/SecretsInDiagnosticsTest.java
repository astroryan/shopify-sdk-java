package io.github.astroryan.commerce;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.http.ApiCallExecutor;
import io.github.astroryan.commerce.http.GraphQlCall;
import io.github.astroryan.commerce.http.GraphQlResult;
import io.github.astroryan.commerce.http.HttpCall;
import io.github.astroryan.commerce.http.HttpResult;
import io.github.astroryan.commerce.http.ReplaySafety;
import io.github.astroryan.commerce.http.RestCall;
import io.github.astroryan.commerce.http.RestResponse;
import io.github.astroryan.commerce.observe.CallEvent;
import io.github.astroryan.commerce.observe.CommerceListener;
import io.github.astroryan.commerce.webhook.WebhookRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What the core hands to a log line or a listener holds no credential: the text form of every type
 * that carries a header, an address with a query, a token or a body, and the event of a call.
 */
class SecretsInDiagnosticsTest {

    private static final StoreRef STORE = StoreRef.of(Platform.SHOPLINE_ASIA, "merchant-1");
    private static final String[] SECRETS = {
        "shpat_access", "client-s3cret", "refresh-t0ken", "cafe24-webhook-key", "sign4ture", "p4ssword", "c00kie"};

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("An authorized call prints its method, address without query, header names and body length")
    void httpCall() {
        // The refresh of SHOPLINE Asia takes the client secret and the refresh token in the query
        HttpCall call = new HttpCall("POST",
            URI.create("https://user:c00kie@developers.shoplineapp.com/oauth/token?client_secret=client-s3cret&refresh_token=refresh-t0ken"),
            Map.of("X-Shopify-Access-Token", List.of("shpat_access"), "Authorization", List.of("Bearer shpat_access")),
            bytes("{\"password\":\"p4ssword\"}"));

        assertThat(call.toString()).doesNotContain(SECRETS)
            .contains("POST", "https://developers.shoplineapp.com/oauth/token", "X-Shopify-Access-Token", "Authorization")
            .contains("23 bytes");
    }

    @Test
    @DisplayName("A response prints its status, header names and body length")
    void httpResult() {
        HttpResult result = new HttpResult(200, Map.of("Set-Cookie", List.of("session=c00kie")),
            bytes("{\"access_token\":\"shpat_access\",\"refresh_token\":\"refresh-t0ken\"}"));

        assertThat(result.toString()).doesNotContain(SECRETS).contains("200", "Set-Cookie");
        assertThat(new RestResponse<>(200, result.headers(), Map.of("access_token", "shpat_access")).toString())
            .doesNotContain(SECRETS).contains("200", "Set-Cookie");
    }

    @Test
    @DisplayName("A webhook request prints the names of its headers and query parameters and the length of its body")
    void webhookRequest() {
        // Cafe24 sends the shared key in a header, SHOPLINE Asia the signature in the query
        WebhookRequest request = new WebhookRequest(bytes("{\"resource\":{\"token\":\"shpat_access\"}}"),
            Map.of("x-api-key", List.of("cafe24-webhook-key")), Map.of("sign", "sign4ture"));

        assertThat(request.toString()).doesNotContain(SECRETS).contains("x-api-key", "sign", "bytes");
    }

    @Test
    @DisplayName("A REST or GraphQL call prints names, never a parameter, a header value, a variable or the body")
    void restAndGraphQlCalls() throws Exception {
        RestCall rest = RestCall.builder("POST", "/customers.json").operation("create-a-customer")
            .queryParam("client_secret", "client-s3cret").header("X-Storefront-Token", "shpat_access")
            .body(Map.of("password", "p4ssword")).build();
        assertThat(rest.toString()).doesNotContain(SECRETS).contains("create-a-customer", "POST", "/customers.json", "client_secret");

        GraphQlCall graphQl = new GraphQlCall(STORE, "customerCreate",
            "mutation { customerCreate(input: {password: \"p4ssword\"}) { customer { id } } }",
            Map.of("input", Map.of("password", "p4ssword")), null, ReplaySafety.UNSAFE);
        assertThat(graphQl.toString()).doesNotContain(SECRETS).contains("customerCreate", "input");

        JsonNode data = new ObjectMapper().readTree("{\"storefrontAccessTokenCreate\":{\"accessToken\":\"shpat_access\"}}");
        assertThat(new GraphQlResult(data, null, null).toString()).doesNotContain(SECRETS);
    }

    @Test
    @DisplayName("A token prints neither the access token nor the refresh token")
    void storeToken() {
        StoreToken token = new StoreToken("shpat_access", Instant.EPOCH, "refresh-t0ken", null, Set.of("read"));

        assertThat(token.toString()).doesNotContain(SECRETS);
    }

    @Test
    @DisplayName("A listener gets the allowlisted response headers and the ones the executor names, never all of them")
    void callEventHeaders() {
        List<CallEvent> events = new ArrayList<>();
        Map<String, List<String>> responseHeaders = Map.of(
            "Set-Cookie", List.of("session=c00kie"),
            "X-Refreshed-Token", List.of("shpat_access"),
            "x-request-id", List.of("req-1"),
            "X-Shopify-Shop-Api-Call-Limit", List.of("1/40"),
            "X-Platform-Notice", List.of("deprecated"));
        ApiCallExecutor executor = ApiCallExecutor.builder()
            .transport(call -> Mono.just(new HttpResult(200, responseHeaders, new byte[0])))
            .authorizer((call, token) -> call.withHeader("Authorization", "Bearer shpat_access"))
            .diagnosticHeaders("X-Platform-Notice")
            .listeners(List.of(new CommerceListener() {
                @Override
                public void onCall(CallEvent event) {
                    events.add(event);
                }
            }))
            .build();

        executor.execute(STORE, "shop", new HttpCall("GET", URI.create("https://example.test/shop"), Map.of(), null),
            ReplaySafety.SAFE).block(Duration.ofSeconds(5));

        assertThat(events).hasSize(1);
        Map<String, List<String>> seen = events.get(0).responseHeaders();
        assertThat(seen.keySet()).containsExactlyInAnyOrder("x-request-id", "X-Shopify-Shop-Api-Call-Limit", "X-Platform-Notice");
        // Read whatever the case of the name
        assertThat(seen.get("X-Request-ID")).containsExactly("req-1");
        assertThat(events.get(0).toString()).doesNotContain(SECRETS);
    }
}
