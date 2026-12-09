package io.github.astroryan.commerce.starter.webhook;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.json.CommerceJson;
import io.github.astroryan.commerce.shopify.webhook.ShopifyWebhookVerifier;
import io.github.astroryan.commerce.webhook.VerifiedWebhook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * The webhook endpoint through Spring MVC, with Shopify's real verifier (review finding 2). The
 * request body travels as bytes from the servlet request to the HMAC, as a delivery from Shopify
 * does.
 */
class WebhookControllerTest {

    private static final String CLIENT_SECRET = "test-client-secret";
    private static final String ASCII_PAYLOAD = "{\"id\":820982911946154508,\"email\":\"jon@example.com\"}";
    // Non-ASCII text: two-byte and three-byte UTF-8 sequences, and characters that exist in ISO-8859-1
    private static final String NOTE = "Größe 42, café crème à emporter";
    private static final String NON_ASCII_PAYLOAD = "{\"id\":820982911946154508,\"note\":\"" + NOTE + "\"}";

    private final List<VerifiedWebhook> handled = new CopyOnWriteArrayList<>();
    private final List<VerifiedWebhook> handledBySecond = new CopyOnWriteArrayList<>();
    private final MockMvc mockMvc = endpoint(List.of(handled::add, handledBySecond::add));

    private static MockMvc endpoint(List<WebhookHandler> handlers) {
        PlatformWebhookVerifier shopify =
            new PlatformWebhookVerifier(Platform.SHOPIFY, new ShopifyWebhookVerifier(CLIENT_SECRET, CommerceJson.mapper()));
        return MockMvcBuilders.standaloneSetup(new WebhookController(List.of(shopify), handlers)).build();
    }

    // The signature Shopify sends: Base64 of the HMAC-SHA256 of the bytes of the body
    private static String sign(byte[] body, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return Base64.getEncoder().encodeToString(mac.doFinal(body));
    }

    /** Sends a delivery with the header names Shopify documents and returns the HTTP status. */
    private int deliver(MockMvc endpoint, byte[] body, String contentType, String hmac) throws Exception {
        MockHttpServletRequestBuilder delivery = post("/webhooks/shopify")
            .header("Content-Type", contentType)
            .header("X-Shopify-Topic", "orders/create")
            .header("X-Shopify-Shop-Domain", "snowdevil.myshopify.com")
            .header("X-Shopify-API-Version", "2026-10")
            .header("X-Shopify-Webhook-Id", "b54557e4-bdd9-4b37-8a5f-bf7d70bcd043");
        if (body != null) {
            delivery.content(body);
        }
        if (hmac != null) {
            delivery.header("X-Shopify-Hmac-SHA256", hmac);
        }
        return endpoint.perform(delivery).andReturn().getResponse().getStatus();
    }

    private int deliver(byte[] body, String contentType, String hmac) throws Exception {
        return deliver(mockMvc, body, contentType, hmac);
    }

    @Test
    @DisplayName("Should hand a delivery signed with the app secret to every handler and answer 200")
    void acceptsSignedDelivery() throws Exception {
        byte[] body = ASCII_PAYLOAD.getBytes(StandardCharsets.UTF_8);

        assertThat(deliver(body, "application/json", sign(body, CLIENT_SECRET))).isEqualTo(200);

        assertThat(handled).hasSize(1);
        assertThat(handled.get(0).json().path("email").asText()).isEqualTo("jon@example.com");
        assertThat(handled.get(0).topic()).isEqualTo("orders/create");
        assertThat(handled.get(0).store()).isEqualTo(StoreRef.of(Platform.SHOPIFY, "snowdevil.myshopify.com"));
        assertThat(handledBySecond).hasSize(1);
    }

    @Test
    @DisplayName("Should accept a UTF-8 body with non-ASCII characters signed over its bytes")
    void acceptsNonAsciiUtf8Body() throws Exception {
        byte[] body = NON_ASCII_PAYLOAD.getBytes(StandardCharsets.UTF_8);

        // Shopify sends JSON as UTF-8, with or without a charset in the header
        assertThat(deliver(body, "application/json", sign(body, CLIENT_SECRET))).isEqualTo(200);
        assertThat(deliver(body, "application/json; charset=utf-8", sign(body, CLIENT_SECRET))).isEqualTo(200);

        assertThat(handled).hasSize(2);
        assertThat(handled.get(0).json().path("note").asText()).isEqualTo(NOTE);
        assertThat(handled.get(0).body()).isEqualTo(body);
        assertThat(handled.get(1).json().path("note").asText()).isEqualTo(NOTE);
    }

    @Test
    @DisplayName("Should verify a body sent in another charset over its real bytes")
    void verifiesBodyInAnotherCharsetOverItsBytes() throws Exception {
        byte[] latin1 = NON_ASCII_PAYLOAD.getBytes(StandardCharsets.ISO_8859_1);
        byte[] utf8 = NON_ASCII_PAYLOAD.getBytes(StandardCharsets.UTF_8);
        // The same text, different bytes: hashing a re-encoded String cannot verify this delivery
        assertThat(latin1).isNotEqualTo(utf8);

        assertThat(deliver(latin1, "application/json; charset=ISO-8859-1", sign(latin1, CLIENT_SECRET))).isEqualTo(200);

        // The handler gets the bytes as they arrived
        assertThat(handled).hasSize(1);
        assertThat(handled.get(0).body()).isEqualTo(latin1);

        // The signature of the UTF-8 form of the same text does not belong to these bytes
        assertThat(deliver(latin1, "application/json; charset=ISO-8859-1", sign(utf8, CLIENT_SECRET))).isEqualTo(401);
        assertThat(handled).hasSize(1);
    }

    @Test
    @DisplayName("Should verify a body declared as a form over the bytes that arrived")
    void verifiesAFormBodyOverItsBytes() throws Exception {
        // A servlet request offers such a body as parameters too; the endpoint must not read it that way
        byte[] body = "a=%7B1%7D&b=2".getBytes(StandardCharsets.UTF_8);

        assertThat(deliver(body, "application/x-www-form-urlencoded", sign(body, CLIENT_SECRET))).isEqualTo(200);

        assertThat(handled).hasSize(1);
        assertThat(handled.get(0).body()).isEqualTo(body);
    }

    @Test
    @DisplayName("Should reject a body that was altered by one byte")
    void rejectsBodyAlteredByOneByte() throws Exception {
        byte[] body = NON_ASCII_PAYLOAD.getBytes(StandardCharsets.UTF_8);
        String hmac = sign(body, CLIENT_SECRET);

        for (int position : new int[] {0, body.length / 2, body.length - 1}) {
            byte[] altered = body.clone();
            altered[position] ^= 0x01;
            assertThat(deliver(altered, "application/json", hmac))
                .as("status for a body with byte %d changed", position)
                .isEqualTo(401);
        }
        // One byte more
        assertThat(deliver(Arrays.copyOf(body, body.length + 1), "application/json", hmac)).isEqualTo(401);

        assertThat(handled).isEmpty();
    }

    @Test
    @DisplayName("Should not hand a delivery with a wrong or missing signature to any handler")
    void rejectsUnsignedDelivery() throws Exception {
        byte[] body = ASCII_PAYLOAD.getBytes(StandardCharsets.UTF_8);

        assertThat(deliver(body, "application/json", sign(body, "another-key"))).isEqualTo(401);
        assertThat(deliver(body, "application/json", null)).isEqualTo(401);
        assertThat(deliver(body, "application/json", "")).isEqualTo(401);
        // No body at all
        assertThat(deliver(null, "application/json", sign(new byte[0], "another-key"))).isEqualTo(401);

        assertThat(handled).isEmpty();
        assertThat(handledBySecond).isEmpty();
    }

    @Test
    @DisplayName("Should answer 500 when a handler fails, so that Shopify delivers again")
    void answersServerErrorWhenAHandlerFails() throws Exception {
        MockMvc failing = endpoint(List.of(webhook -> {
            throw new IllegalStateException("database is down");
        }, handled::add));
        byte[] body = ASCII_PAYLOAD.getBytes(StandardCharsets.UTF_8);

        assertThat(deliver(failing, body, "application/json", sign(body, CLIENT_SECRET))).isEqualTo(500);

        assertThat(handled).isEmpty();
    }

    /** A request whose body is sent in chunks: it declares no length, and counts what is read of it. */
    private static final class ChunkedRequest extends org.springframework.mock.web.MockHttpServletRequest {

        private final byte[] body;
        final java.util.concurrent.atomic.AtomicLong read = new java.util.concurrent.atomic.AtomicLong();

        ChunkedRequest(byte[] body) {
            super("POST", "/webhooks/shopify");
            this.body = body;
            addHeader("Transfer-Encoding", "chunked");
        }

        @Override
        public int getContentLength() {
            return -1;
        }

        @Override
        public long getContentLengthLong() {
            return -1;
        }

        @Override
        public jakarta.servlet.ServletInputStream getInputStream() {
            java.io.ByteArrayInputStream source = new java.io.ByteArrayInputStream(body);
            return new org.springframework.mock.web.DelegatingServletInputStream(source) {
                @Override
                public int read() throws java.io.IOException {
                    int next = super.read();
                    if (next >= 0) {
                        read.incrementAndGet();
                    }
                    return next;
                }

                @Override
                public int read(byte[] buffer, int offset, int length) throws java.io.IOException {
                    int count = source.read(buffer, offset, length);
                    if (count > 0) {
                        read.addAndGet(count);
                    }
                    return count;
                }
            };
        }
    }

    @Test
    @DisplayName("Should answer 413 to a body over the limit without reading it, whether it declares its length or comes in chunks")
    void refusesABodyOverTheLimitBeforeBufferingIt() throws Exception {
        PlatformWebhookVerifier shopify =
            new PlatformWebhookVerifier(Platform.SHOPIFY, new ShopifyWebhookVerifier(CLIENT_SECRET, CommerceJson.mapper()));
        WebhookController controller = new WebhookController(List.of(shopify), List.of(handled::add), 1000);
        MockMvc limited = MockMvcBuilders.standaloneSetup(controller).build();
        byte[] large = new byte[5_000_000];
        Arrays.fill(large, (byte) 'x');

        // Declared: refused on the Content-Length alone. Signed correctly, so only the size can be the reason
        assertThat(deliver(limited, Arrays.copyOf(large, 1001), "application/json", sign(Arrays.copyOf(large, 1001), CLIENT_SECRET)))
            .isEqualTo(413);

        // Chunked: no length is declared, and of 5 MB no more than the limit and one byte is taken from the stream
        ChunkedRequest chunked = new ChunkedRequest(large);
        chunked.addHeader("X-Shopify-Hmac-SHA256", sign(large, CLIENT_SECRET));
        chunked.addHeader("X-Shopify-Topic", "orders/create");
        chunked.addHeader("X-Shopify-Shop-Domain", "snowdevil.myshopify.com");
        assertThat(controller.receive("shopify", chunked).getStatusCode().value()).isEqualTo(413);
        assertThat(chunked.read.get()).isEqualTo(1001);

        // A chunked body within the limit is read and verified as any other
        byte[] small = ASCII_PAYLOAD.getBytes(StandardCharsets.UTF_8);
        ChunkedRequest accepted = new ChunkedRequest(small);
        accepted.addHeader("X-Shopify-Hmac-SHA256", sign(small, CLIENT_SECRET));
        accepted.addHeader("X-Shopify-Topic", "orders/create");
        accepted.addHeader("X-Shopify-Shop-Domain", "snowdevil.myshopify.com");
        assertThat(controller.receive("shopify", accepted).getStatusCode().value()).isEqualTo(200);

        assertThat(handled).hasSize(1);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new WebhookController(List.of(shopify), List.of(), 0))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Should have one POST endpoint for deliveries and none that skips verification")
    void hasNoUnverifiedEndpoint() {
        List<String> postPaths = new ArrayList<>();
        List<String> otherMappings = new ArrayList<>();
        for (Method method : WebhookController.class.getDeclaredMethods()) {
            RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
            if (mapping != null && Arrays.asList(mapping.method()).contains(RequestMethod.POST)) {
                postPaths.addAll(Arrays.asList(mapping.path()));
            } else if (mapping != null) {
                otherMappings.add(method.getName());
            }
        }

        // The delivery endpoint only, with and without a trailing slash; /test, which processed without
        // verification, and /stats/reset are gone
        assertThat(postPaths).containsExactlyInAnyOrder("/webhooks/{platform}", "/webhooks/{platform}/");
        assertThat(otherMappings).isEmpty();
    }
}
