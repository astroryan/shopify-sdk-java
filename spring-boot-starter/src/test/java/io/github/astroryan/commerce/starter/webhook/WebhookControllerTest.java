package io.github.astroryan.commerce.starter.webhook;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.auth.ShopifyOAuth;
import io.github.astroryan.commerce.shopify.client.HttpClientConfig;
import io.github.astroryan.commerce.shopify.client.HttpClientService;
import io.github.astroryan.commerce.shopify.config.ShopifyAuthContext;
import io.github.astroryan.commerce.shopify.webhook.WebhookEvent;
import io.github.astroryan.commerce.shopify.webhook.WebhookEventType;
import io.github.astroryan.commerce.shopify.webhook.WebhookHandler;
import io.github.astroryan.commerce.shopify.webhook.WebhookProcessor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import reactor.core.publisher.Mono;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;

/**
 * The webhook endpoint through Spring MVC, with the real processor and HMAC check. The request
 * body travels as bytes from the servlet request to the HMAC, as a delivery from Shopify does.
 */
class WebhookControllerTest {

    private static final String API_SECRET = "test-api-secret";
    private static final String ASCII_PAYLOAD = "{\"id\":820982911946154508,\"email\":\"jon@example.com\"}";
    // Non-ASCII text: two-byte and three-byte UTF-8 sequences, and characters that exist in ISO-8859-1
    private static final String NOTE = "Größe 42, café crème à emporter";
    private static final String NON_ASCII_PAYLOAD = "{\"id\":820982911946154508,\"note\":\"" + NOTE + "\"}";

    private final List<WebhookEvent> handled = new CopyOnWriteArrayList<>();
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        ShopifyAuthContext context = ShopifyAuthContext.builder()
            .apiKey("test-api-key")
            .apiSecretKey(API_SECRET)
            .hostName("test-app.example.com")
            .build();
        ObjectMapper objectMapper = new ObjectMapper();
        ShopifyOAuth oauth = new ShopifyOAuth(context, new HttpClientService(new HttpClientConfig()), objectMapper);
        WebhookHandler recordingHandler = new WebhookHandler() {
            @Override
            public boolean canHandle(WebhookEvent event) {
                return true;
            }

            @Override
            public Mono<Void> handle(WebhookEvent event) {
                handled.add(event);
                return Mono.empty();
            }

            @Override
            public WebhookEventType[] getSupportedEventTypes() {
                return null;
            }
        };
        WebhookController controller =
            new WebhookController(new WebhookProcessor(context, oauth, objectMapper, List.of(recordingHandler)));
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    // The signature Shopify sends: Base64 of the HMAC-SHA256 of the bytes of the body
    private static String sign(byte[] body, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return Base64.getEncoder().encodeToString(mac.doFinal(body));
    }

    /** Sends a delivery with the header names Shopify documents and returns the HTTP status. */
    private int deliver(byte[] body, String contentType, String hmac) throws Exception {
        MockHttpServletRequestBuilder delivery = post("/webhooks/shopify")
            .content(body)
            .header("Content-Type", contentType)
            .header("X-Shopify-Topic", "orders/create")
            .header("X-Shopify-Shop-Domain", "snowdevil.myshopify.com")
            .header("X-Shopify-API-Version", "2026-10")
            .header("X-Shopify-Webhook-Id", "b54557e4-bdd9-4b37-8a5f-bf7d70bcd043");
        if (hmac != null) {
            delivery.header("X-Shopify-Hmac-SHA256", hmac);
        }
        MvcResult started = mockMvc.perform(delivery).andExpect(request().asyncStarted()).andReturn();
        return mockMvc.perform(asyncDispatch(started)).andReturn().getResponse().getStatus();
    }

    @Test
    @DisplayName("Should process a delivery signed with the app secret and answer 200")
    void acceptsSignedDelivery() throws Exception {
        byte[] body = ASCII_PAYLOAD.getBytes(StandardCharsets.UTF_8);

        assertThat(deliver(body, "application/json", sign(body, API_SECRET))).isEqualTo(200);

        assertThat(handled).hasSize(1);
        assertThat(handled.get(0).getPayload().path("email").asText()).isEqualTo("jon@example.com");
    }

    @Test
    @DisplayName("Should accept a UTF-8 body with non-ASCII characters signed over its bytes")
    void acceptsNonAsciiUtf8Body() throws Exception {
        byte[] body = NON_ASCII_PAYLOAD.getBytes(StandardCharsets.UTF_8);

        // Shopify sends JSON as UTF-8, with or without a charset in the header
        assertThat(deliver(body, "application/json", sign(body, API_SECRET))).isEqualTo(200);
        assertThat(deliver(body, "application/json; charset=utf-8", sign(body, API_SECRET))).isEqualTo(200);

        assertThat(handled).hasSize(2);
        assertThat(handled.get(0).getPayload().path("note").asText()).isEqualTo(NOTE);
        assertThat(handled.get(0).getRawBody()).isEqualTo(NON_ASCII_PAYLOAD);
        assertThat(handled.get(1).getPayload().path("note").asText()).isEqualTo(NOTE);
    }

    @Test
    @DisplayName("Should accept a body sent in another charset and signed over its real bytes")
    void acceptsBodyInAnotherCharset() throws Exception {
        byte[] latin1 = NON_ASCII_PAYLOAD.getBytes(StandardCharsets.ISO_8859_1);
        byte[] utf8 = NON_ASCII_PAYLOAD.getBytes(StandardCharsets.UTF_8);
        // The same text, different bytes: hashing a re-encoded String cannot verify this delivery
        assertThat(latin1).isNotEqualTo(utf8);

        assertThat(deliver(latin1, "application/json; charset=ISO-8859-1", sign(latin1, API_SECRET))).isEqualTo(200);

        // After the check the body is decoded with the declared charset
        assertThat(handled).hasSize(1);
        assertThat(handled.get(0).getPayload().path("note").asText()).isEqualTo(NOTE);

        // The signature of the UTF-8 form of the same text does not belong to these bytes
        assertThat(deliver(latin1, "application/json; charset=ISO-8859-1", sign(utf8, API_SECRET))).isNotEqualTo(200);
        assertThat(handled).hasSize(1);
    }

    @Test
    @DisplayName("Should reject a body that was altered by one byte")
    void rejectsBodyAlteredByOneByte() throws Exception {
        byte[] body = NON_ASCII_PAYLOAD.getBytes(StandardCharsets.UTF_8);
        String hmac = sign(body, API_SECRET);

        for (int position : new int[] {0, body.length / 2, body.length - 1}) {
            byte[] altered = body.clone();
            altered[position] ^= 0x01;
            assertThat(deliver(altered, "application/json", hmac))
                .as("status for a body with byte %d changed", position)
                .isNotEqualTo(200);
        }
        // One byte more
        assertThat(deliver(Arrays.copyOf(body, body.length + 1), "application/json", hmac)).isNotEqualTo(200);

        assertThat(handled).isEmpty();
    }

    @Test
    @DisplayName("Should not process a delivery with a wrong or missing signature")
    void rejectsUnsignedDelivery() throws Exception {
        byte[] body = ASCII_PAYLOAD.getBytes(StandardCharsets.UTF_8);

        assertThat(deliver(body, "application/json", sign(body, "another-key"))).isNotEqualTo(200);
        assertThat(deliver(body, "application/json", null)).isNotEqualTo(200);
        assertThat(deliver(body, "application/json", "")).isNotEqualTo(200);

        assertThat(handled).isEmpty();
    }

    @Test
    @DisplayName("Should have one POST endpoint for deliveries and none that skips verification")
    void hasNoUnverifiedEndpoint() {
        List<String> postPaths = new ArrayList<>();
        for (Method method : WebhookController.class.getDeclaredMethods()) {
            RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
            if (mapping != null && Arrays.asList(mapping.method()).contains(RequestMethod.POST)) {
                postPaths.addAll(Arrays.asList(mapping.path()));
            }
        }

        // The delivery endpoint and the statistics reset; /test, which processed without verification, is gone
        assertThat(postPaths).containsExactlyInAnyOrder("", "/", "/stats/reset");
    }
}
