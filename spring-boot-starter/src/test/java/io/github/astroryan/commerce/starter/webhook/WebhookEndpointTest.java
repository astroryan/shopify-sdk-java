package io.github.astroryan.commerce.starter.webhook;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.auth.TokenStore;
import io.github.astroryan.commerce.model.WebhookTopic;
import io.github.astroryan.commerce.starter.CommerceAutoConfiguration;
import io.github.astroryan.commerce.starter.cafe24.Cafe24AutoConfiguration;
import io.github.astroryan.commerce.starter.shopify.ShopifyAutoConfiguration;
import io.github.astroryan.commerce.starter.shoplineasia.ShoplineAsiaAutoConfiguration;
import io.github.astroryan.commerce.starter.shoplineglobal.ShoplineGlobalAutoConfiguration;
import io.github.astroryan.commerce.webhook.VerifiedWebhook;
import io.github.astroryan.commerce.webhook.WebhookAssurance;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.http.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.DispatcherServletAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration;
import org.springframework.boot.test.context.assertj.AssertableWebApplicationContext;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * The webhook endpoint as the auto-configuration registers it, in a servlet application with Spring
 * MVC, for each of the four platforms with the platform's real verifier. Every delivery here is
 * signed in the test the way the platform's documentation describes; none comes from a real store.
 */
class WebhookEndpointTest {

    private static final String SHOPIFY_SECRET = "shopify-secret";
    private static final String GLOBAL_SECRET = "global-secret";
    private static final String ASIA_SECRET = "asia-secret";
    private static final String ASIA_APPLICATION_ID = "5e840cae77cb07003243f7c7";
    private static final String ASIA_MERCHANT = "5dad5d2604515400018dcc90";
    private static final String ASIA_TIMESTAMP = "1700000000";
    private static final String CAFE24_KEY = "cafe24-webhook-key";

    private static final String[] SHOPIFY = {"commerce.shopify.client-id=shopify-id", "commerce.shopify.client-secret=" + SHOPIFY_SECRET};
    private static final String[] SHOPLINE_GLOBAL = {
        "commerce.shopline-global.app-key=global-key", "commerce.shopline-global.app-secret=" + GLOBAL_SECRET};
    private static final String[] SHOPLINE_ASIA = {"commerce.shopline-asia.user-agent=my-handle",
        "commerce.shopline-asia.client-id=asia-id", "commerce.shopline-asia.client-secret=" + ASIA_SECRET,
        "commerce.shopline-asia.application-id=" + ASIA_APPLICATION_ID};
    private static final String[] CAFE24 = {"commerce.cafe24.client-id=cafe24-id", "commerce.cafe24.client-secret=cafe24-secret",
        "commerce.cafe24.webhook-key=" + CAFE24_KEY};

    // Keys in sorted order and no whitespace: the body is its own canonical form, which SHOPLINE Asia signs
    private static final String ASIA_ORDER = "{\"event\":\"Order\",\"merchant_id\":\"" + ASIA_MERCHANT
        + "\",\"resource\":{\"_id\":\"607fd9c2ff790b001cd23353\"},\"topic\":\"order/create\",\"trace_id\":\"trace-1\"}";
    private static final String CAFE24_ORDER = "{\"event_no\":90023,\"resource\":{\"mall_id\":\"acmemall\",\"event_shop_no\":\"1\","
        + "\"order_id\":\"20261209-0000011\"}}";
    private static final String SHOPIFY_ORDER = "{\"id\":820982911946154508,\"email\":\"jon@example.com\"}";
    private static final String GLOBAL_ORDER = "{\"id\":\"21050223731063984217233408\",\"email\":\"jon@example.com\"}";

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class, HttpMessageConvertersAutoConfiguration.class,
            DispatcherServletAutoConfiguration.class, WebMvcAutoConfiguration.class,
            CommerceAutoConfiguration.class, ShopifyAutoConfiguration.class, ShoplineGlobalAutoConfiguration.class,
            ShoplineAsiaAutoConfiguration.class, Cafe24AutoConfiguration.class))
        .withUserConfiguration(HandlerOfTheApplication.class)
        .withPropertyValues("commerce.webhook.enabled=true");

    private WebApplicationContextRunner allPlatforms() {
        return runner.withPropertyValues(SHOPIFY).withPropertyValues(SHOPLINE_GLOBAL).withPropertyValues(SHOPLINE_ASIA)
            .withPropertyValues(CAFE24);
    }

    static class RecordingHandler implements WebhookHandler {
        final List<VerifiedWebhook> handled = new CopyOnWriteArrayList<>();

        @Override
        public void handle(VerifiedWebhook webhook) {
            handled.add(webhook);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class HandlerOfTheApplication {
        @Bean
        RecordingHandler recordingHandler() {
            return new RecordingHandler();
        }
    }

    private static MockMvc mockMvc(AssertableWebApplicationContext context) {
        assertThat(context).hasNotFailed();
        return MockMvcBuilders.webAppContextSetup(context).build();
    }

    private static List<VerifiedWebhook> handled(AssertableWebApplicationContext context) {
        return context.getBean(RecordingHandler.class).handled;
    }

    private static byte[] hmac(String secret, byte[] data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return mac.doFinal(data);
    }

    private static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    /** Shopify: {@code X-Shopify-Hmac-SHA256} is the base64 HMAC of the body with the client secret. */
    private static MockHttpServletRequestBuilder shopifyDelivery(byte[] body, byte[] signedBody) throws Exception {
        return post("/webhooks/shopify").content(body).contentType("application/json")
            .header("X-Shopify-Hmac-SHA256", Base64.getEncoder().encodeToString(hmac(SHOPIFY_SECRET, signedBody)))
            .header("X-Shopify-Topic", "orders/create")
            .header("X-Shopify-Shop-Domain", "snowdevil.myshopify.com")
            .header("X-Shopify-Webhook-Id", "b54557e4-bdd9-4b37-8a5f-bf7d70bcd043");
    }

    /** SHOPLINE global: {@code X-Shopline-Hmac-Sha256} is the HMAC of the body with the app secret. */
    private static MockHttpServletRequestBuilder shoplineGlobalDelivery(byte[] body, String signature) {
        return post("/webhooks/shopline-global").content(body).contentType("application/json")
            .header("X-Shopline-Hmac-Sha256", signature)
            .header("X-Shopline-Topic", "orders/create")
            .header("X-Shopline-Shop-Domain", "acme.myshopline.com")
            .header("X-Shopline-Webhook-Id", "global-delivery-1");
    }

    /** SHOPLINE Asia: {@code ?sign=} is the hex HMAC of timestamp, a colon and the canonical body, with the client secret. */
    private static String shoplineAsiaSignature(String canonicalBody) throws Exception {
        return HexFormat.of().formatHex(hmac(ASIA_SECRET, utf8(ASIA_TIMESTAMP + ":" + canonicalBody)));
    }

    private static MockHttpServletRequestBuilder shoplineAsiaDelivery(String body, String signature) {
        return post("/webhooks/shopline-asia?sign=" + signature).content(utf8(body)).contentType("application/json")
            .header("x-shopline-developer-event-timestamp", ASIA_TIMESTAMP);
    }

    /** Cafe24: {@code X-API-Key} is the app's webhook key; nothing signs the body. */
    private static MockHttpServletRequestBuilder cafe24Delivery(String body, String key) {
        MockHttpServletRequestBuilder delivery = post("/webhooks/cafe24").content(utf8(body)).contentType("application/json")
            .header("X-Trace-ID", "cafe24-trace-1");
        return key == null ? delivery : delivery.header("X-API-Key", key);
    }

    @Test
    @DisplayName("Shopify: should accept a signed delivery, and refuse an altered body without calling a handler")
    void shopify() throws Exception {
        allPlatforms().run(context -> {
            MockMvc mvc = mockMvc(context);
            byte[] body = utf8(SHOPIFY_ORDER);

            MockHttpServletResponse accepted = mvc.perform(shopifyDelivery(body, body)).andReturn().getResponse();
            assertThat(accepted.getStatus()).isEqualTo(200);
            assertThat(accepted.getContentAsByteArray()).isEmpty();
            assertThat(handled(context)).hasSize(1);
            VerifiedWebhook webhook = handled(context).get(0);
            assertThat(webhook.platform()).isEqualTo(Platform.SHOPIFY);
            assertThat(webhook.store()).isEqualTo(StoreRef.of(Platform.SHOPIFY, "snowdevil.myshopify.com"));
            assertThat(webhook.unifiedTopic()).isEqualTo(WebhookTopic.ORDER_CREATED);
            assertThat(webhook.deliveryId()).isEqualTo("b54557e4-bdd9-4b37-8a5f-bf7d70bcd043");
            assertThat(webhook.body()).isEqualTo(body);

            byte[] altered = utf8(SHOPIFY_ORDER.replace("jon@", "eve@"));
            assertThat(mvc.perform(shopifyDelivery(altered, body)).andReturn().getResponse().getStatus()).isEqualTo(401);
            assertThat(handled(context)).hasSize(1);
        });
    }

    @Test
    @DisplayName("SHOPLINE global: should accept a signed delivery in either encoding, and refuse an altered body")
    void shoplineGlobal() throws Exception {
        allPlatforms().run(context -> {
            MockMvc mvc = mockMvc(context);
            byte[] body = utf8(GLOBAL_ORDER);
            String base64 = Base64.getEncoder().encodeToString(hmac(GLOBAL_SECRET, body));
            String hex = HexFormat.of().formatHex(hmac(GLOBAL_SECRET, body));

            assertThat(mvc.perform(shoplineGlobalDelivery(body, base64)).andReturn().getResponse().getStatus()).isEqualTo(200);
            assertThat(mvc.perform(shoplineGlobalDelivery(body, hex)).andReturn().getResponse().getStatus()).isEqualTo(200);
            assertThat(handled(context)).hasSize(2);
            VerifiedWebhook webhook = handled(context).get(0);
            assertThat(webhook.platform()).isEqualTo(Platform.SHOPLINE_GLOBAL);
            assertThat(webhook.store()).isEqualTo(StoreRef.of(Platform.SHOPLINE_GLOBAL, "acme"));
            assertThat(webhook.topic()).isEqualTo("orders/create");
            assertThat(webhook.deliveryId()).isEqualTo("global-delivery-1");
            assertThat(webhook.body()).isEqualTo(body);

            byte[] altered = utf8(GLOBAL_ORDER.replace("jon@", "eve@"));
            assertThat(mvc.perform(shoplineGlobalDelivery(altered, base64)).andReturn().getResponse().getStatus()).isEqualTo(401);
            // Signed with Shopify's secret: one platform's secret opens no other platform's endpoint
            String foreign = Base64.getEncoder().encodeToString(hmac(SHOPIFY_SECRET, body));
            assertThat(mvc.perform(shoplineGlobalDelivery(body, foreign)).andReturn().getResponse().getStatus()).isEqualTo(401);
            assertThat(handled(context)).hasSize(2);
        });
    }

    @Test
    @DisplayName("SHOPLINE Asia: should accept a delivery signed in the query string, and refuse an altered body or no signature")
    void shoplineAsia() throws Exception {
        allPlatforms().run(context -> {
            MockMvc mvc = mockMvc(context);
            String signature = shoplineAsiaSignature(ASIA_ORDER);

            assertThat(mvc.perform(shoplineAsiaDelivery(ASIA_ORDER, signature)).andReturn().getResponse().getStatus()).isEqualTo(200);
            assertThat(handled(context)).hasSize(1);
            VerifiedWebhook webhook = handled(context).get(0);
            assertThat(webhook.platform()).isEqualTo(Platform.SHOPLINE_ASIA);
            assertThat(webhook.store()).isEqualTo(StoreRef.of(Platform.SHOPLINE_ASIA, ASIA_MERCHANT));
            assertThat(webhook.unifiedTopic()).isEqualTo(WebhookTopic.ORDER_CREATED);
            assertThat(webhook.deliveryId()).isEqualTo("trace-1");

            String altered = ASIA_ORDER.replace("607fd9c2ff790b001cd23353", "607fd9c2ff790b001cd23354");
            assertThat(mvc.perform(shoplineAsiaDelivery(altered, signature)).andReturn().getResponse().getStatus()).isEqualTo(401);
            // The signature is read from the query string only: as a header it does not count
            assertThat(mvc.perform(post("/webhooks/shopline-asia").content(utf8(ASIA_ORDER)).contentType("application/json")
                .header("x-shopline-developer-event-timestamp", ASIA_TIMESTAMP).header("sign", signature))
                .andReturn().getResponse().getStatus()).isEqualTo(401);
            assertThat(handled(context)).hasSize(1);
        });
    }

    @Test
    @DisplayName("SHOPLINE Asia: should answer the subscription handshake with the base64 application ID as text, and call no handler")
    void shoplineAsiaHandshake() throws Exception {
        allPlatforms().run(context -> {
            MockMvc mvc = mockMvc(context);

            // The handshake is not signed
            MockHttpServletResponse response = mvc.perform(post("/webhooks/shopline-asia")
                .content(utf8("{\"topic\": \"webhook/verification\"}")).contentType("application/json")).andReturn().getResponse();

            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(response.getContentType()).startsWith("text/plain");
            assertThat(response.getContentAsByteArray())
                .isEqualTo(Base64.getEncoder().encode(utf8(ASIA_APPLICATION_ID)));
            assertThat(handled(context)).isEmpty();
        });
    }

    @Test
    @DisplayName("SHOPLINE Asia: should save the app installation token of a verified delivery before the application's handler runs")
    void shoplineAsiaInstallationToken() throws Exception {
        allPlatforms().run(context -> {
            MockMvc mvc = mockMvc(context);
            TokenStore tokens = context.getBean(TokenStore.class);
            StoreRef merchant = StoreRef.of(Platform.SHOPLINE_ASIA, ASIA_MERCHANT);
            String body = "{\"event\":\"AccessToken\",\"merchant_id\":\"" + ASIA_MERCHANT
                + "\",\"resource\":{\"scopes\":\"products orders\",\"token\":\"installation-token\"},"
                + "\"topic\":\"access_token/app_installation_token_create\",\"trace_id\":\"trace-2\"}";

            // Not verified, not saved
            assertThat(mvc.perform(shoplineAsiaDelivery(body, shoplineAsiaSignature(ASIA_ORDER))).andReturn().getResponse().getStatus())
                .isEqualTo(401);
            assertThat(tokens.load(merchant).block()).isNull();

            assertThat(mvc.perform(shoplineAsiaDelivery(body, shoplineAsiaSignature(body))).andReturn().getResponse().getStatus())
                .isEqualTo(200);
            StoreToken saved = tokens.load(merchant).block();
            assertThat(saved).isNotNull();
            assertThat(saved.accessToken()).isEqualTo("installation-token");
            assertThat(handled(context)).hasSize(1);
        });
    }

    /** A handler written for deliveries that nothing authenticated. */
    static class UnsignedAwareHandler extends RecordingHandler {
        @Override
        public boolean acceptsUnsigned() {
            return true;
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class UnsignedHandlerOfTheApplication {
        @Bean
        UnsignedAwareHandler unsignedAwareHandler() {
            return new UnsignedAwareHandler();
        }
    }

    @Test
    @DisplayName("SHOPLINE Asia, unsigned mode on: a forged token event for a known merchant changes nothing in the token store")
    void shoplineAsiaUnsignedTokenEventsChangeNoCredential() throws Exception {
        // The integration by staff token: deliveries for this merchant are accepted without a signature
        allPlatforms().withUserConfiguration(UnsignedHandlerOfTheApplication.class)
            .withPropertyValues("commerce.shopline-asia.unsigned-webhook-merchant-id=" + ASIA_MERCHANT).run(context -> {
                MockMvc mvc = mockMvc(context);
                TokenStore tokens = context.getBean(TokenStore.class);
                StoreRef merchant = StoreRef.of(Platform.SHOPLINE_ASIA, ASIA_MERCHANT);
                StoreToken merchants = StoreToken.nonExpiring("the-merchants-staff-token");
                tokens.save(merchant, merchants).block();
                // All an attacker needs: the endpoint's address and the merchant ID. No signature, no timestamp
                String forgedCreate = "{\"event\":\"AccessToken\",\"merchant_id\":\"" + ASIA_MERCHANT
                    + "\",\"resource\":{\"scopes\":\"products orders\",\"token\":\"attackers-token\"},"
                    + "\"topic\":\"access_token/app_installation_token_create\",\"trace_id\":\"forged-1\"}";
                String forgedRevoke = forgedCreate.replace("attackers-token", "the-merchants-staff-token")
                    .replace("app_installation_token_create", "app_installation_token_revoke");

                for (String forged : List.of(forgedCreate, forgedRevoke)) {
                    int status = mvc.perform(post("/webhooks/shopline-asia").content(utf8(forged)).contentType("application/json"))
                        .andReturn().getResponse().getStatus();
                    assertThat(status).as("the unsigned delivery is accepted as such").isEqualTo(200);
                    assertThat(tokens.load(merchant).block()).as("the stored token after %s", forged).isEqualTo(merchants);
                }

                // The application's ordinary handler never saw them; the one written for unsigned deliveries did,
                // and each says that nothing authenticated it
                assertThat(context.getBean("recordingHandler", RecordingHandler.class).handled).isEmpty();
                List<VerifiedWebhook> unsigned = context.getBean(UnsignedAwareHandler.class).handled;
                assertThat(unsigned).hasSize(2).allSatisfy(webhook ->
                    assertThat(webhook.assurance()).isEqualTo(WebhookAssurance.UNSIGNED));

                // A signed delivery still reaches every handler, as SIGNED_BODY
                assertThat(mvc.perform(shoplineAsiaDelivery(ASIA_ORDER, shoplineAsiaSignature(ASIA_ORDER))).andReturn().getResponse()
                    .getStatus()).isEqualTo(200);
                assertThat(context.getBean("recordingHandler", RecordingHandler.class).handled).hasSize(1)
                    .allSatisfy(webhook -> assertThat(webhook.assurance()).isEqualTo(WebhookAssurance.SIGNED_BODY));
                assertThat(unsigned).hasSize(3);
            });
    }

    @Test
    @DisplayName("SHOPLINE Asia: a signed revocation deletes the token it names and leaves another one")
    void shoplineAsiaSignedRevocationDeletesOnlyTheTokenItNames() throws Exception {
        allPlatforms().run(context -> {
            MockMvc mvc = mockMvc(context);
            TokenStore tokens = context.getBean(TokenStore.class);
            StoreRef merchant = StoreRef.of(Platform.SHOPLINE_ASIA, ASIA_MERCHANT);
            tokens.save(merchant, StoreToken.nonExpiring("current-token")).block();
            String revokeOlder = "{\"event\":\"AccessToken\",\"merchant_id\":\"" + ASIA_MERCHANT
                + "\",\"resource\":{\"token\":\"older-token\"},"
                + "\"topic\":\"access_token/app_installation_token_revoke\",\"trace_id\":\"trace-3\"}";

            assertThat(mvc.perform(shoplineAsiaDelivery(revokeOlder, shoplineAsiaSignature(revokeOlder))).andReturn().getResponse()
                .getStatus()).isEqualTo(200);
            assertThat(tokens.load(merchant).block().accessToken()).isEqualTo("current-token");

            String revokeCurrent = revokeOlder.replace("older-token", "current-token");
            assertThat(mvc.perform(shoplineAsiaDelivery(revokeCurrent, shoplineAsiaSignature(revokeCurrent))).andReturn().getResponse()
                .getStatus()).isEqualTo(200);
            assertThat(tokens.load(merchant).block()).isNull();
        });
    }

    @Test
    @DisplayName("Each platform's delivery says how it was authenticated: signed body, or shared key only for Cafe24")
    void deliveriesSayHowTheyWereAuthenticated() throws Exception {
        allPlatforms().run(context -> {
            MockMvc mvc = mockMvc(context);
            byte[] shopify = utf8(SHOPIFY_ORDER);
            byte[] global = utf8(GLOBAL_ORDER);

            mvc.perform(shopifyDelivery(shopify, shopify));
            mvc.perform(shoplineGlobalDelivery(global, Base64.getEncoder().encodeToString(hmac(GLOBAL_SECRET, global))));
            mvc.perform(shoplineAsiaDelivery(ASIA_ORDER, shoplineAsiaSignature(ASIA_ORDER)));
            mvc.perform(cafe24Delivery(CAFE24_ORDER, CAFE24_KEY));

            assertThat(handled(context)).extracting(VerifiedWebhook::platform, VerifiedWebhook::assurance).containsExactly(
                org.assertj.core.groups.Tuple.tuple(Platform.SHOPIFY, WebhookAssurance.SIGNED_BODY),
                org.assertj.core.groups.Tuple.tuple(Platform.SHOPLINE_GLOBAL, WebhookAssurance.SIGNED_BODY),
                org.assertj.core.groups.Tuple.tuple(Platform.SHOPLINE_ASIA, WebhookAssurance.SIGNED_BODY),
                org.assertj.core.groups.Tuple.tuple(Platform.CAFE24, WebhookAssurance.SHARED_KEY));
        });
    }

    @Test
    @DisplayName("Should answer 413 to a body over commerce.webhook.max-body-size before verifying it, and accept one at the limit")
    void refusesABodyOverTheConfiguredLimit() throws Exception {
        byte[] atLimit = utf8("{\"id\":1,\"note\":\"" + "x".repeat(1024 - 18) + "\"}");
        assertThat(atLimit).hasSize(1024);
        byte[] overLimit = utf8("{\"id\":1,\"note\":\"" + "x".repeat(1024 - 17) + "\"}");

        allPlatforms().withPropertyValues("commerce.webhook.max-body-size=1KB").run(context -> {
            MockMvc mvc = mockMvc(context);

            assertThat(mvc.perform(shopifyDelivery(atLimit, atLimit)).andReturn().getResponse().getStatus()).isEqualTo(200);
            // Correctly signed, and still refused: the size is checked first
            assertThat(mvc.perform(shopifyDelivery(overLimit, overLimit)).andReturn().getResponse().getStatus()).isEqualTo(413);
            assertThat(mvc.perform(cafe24Delivery("x".repeat(100_000), CAFE24_KEY)).andReturn().getResponse().getStatus()).isEqualTo(413);
            assertThat(handled(context)).hasSize(1);
        });
    }

    @Test
    @DisplayName("Cafe24: should refuse to start with a blank webhook key instead of accepting a blank X-API-Key")
    void cafe24WithABlankKeyDoesNotStart() {
        runner.withPropertyValues("commerce.cafe24.client-id=cafe24-id", "commerce.cafe24.client-secret=cafe24-secret",
            "commerce.cafe24.webhook-key=").run(context ->
            assertThat(context).hasFailed().getFailure().rootCause().hasMessageContaining("webhook key"));
    }

    @Test
    @DisplayName("Cafe24: should accept a delivery with the app's webhook key, and refuse a wrong key, no key and a body that names no mall")
    void cafe24() throws Exception {
        allPlatforms().run(context -> {
            MockMvc mvc = mockMvc(context);

            assertThat(mvc.perform(cafe24Delivery(CAFE24_ORDER, CAFE24_KEY)).andReturn().getResponse().getStatus()).isEqualTo(200);
            assertThat(handled(context)).hasSize(1);
            VerifiedWebhook webhook = handled(context).get(0);
            assertThat(webhook.platform()).isEqualTo(Platform.CAFE24);
            assertThat(webhook.store()).isEqualTo(StoreRef.of(Platform.CAFE24, "acmemall"));
            assertThat(webhook.topic()).isEqualTo("90023");
            assertThat(webhook.unifiedTopic()).isEqualTo(WebhookTopic.ORDER_CREATED);
            assertThat(webhook.deliveryId()).isEqualTo("cafe24-trace-1");

            assertThat(mvc.perform(cafe24Delivery(CAFE24_ORDER, "another-key")).andReturn().getResponse().getStatus()).isEqualTo(401);
            assertThat(mvc.perform(cafe24Delivery(CAFE24_ORDER, null)).andReturn().getResponse().getStatus()).isEqualTo(401);
            assertThat(mvc.perform(cafe24Delivery(CAFE24_ORDER, CAFE24_KEY + "x")).andReturn().getResponse().getStatus()).isEqualTo(401);
            // A body altered so that it is no delivery any more
            assertThat(mvc.perform(cafe24Delivery(CAFE24_ORDER.replace("mall_id", "mall"), CAFE24_KEY)).andReturn().getResponse().getStatus())
                .isEqualTo(401);
            assertThat(mvc.perform(cafe24Delivery("not json", CAFE24_KEY)).andReturn().getResponse().getStatus()).isEqualTo(401);
            assertThat(handled(context)).hasSize(1);
        });
    }

    @Test
    @DisplayName("Cafe24: the key is all there is to check, so a changed body with the right key is accepted as Cafe24's verifier documents")
    void cafe24DoesNotSignTheBody() throws Exception {
        allPlatforms().run(context -> {
            MockMvc mvc = mockMvc(context);
            String changed = CAFE24_ORDER.replace("20261209-0000011", "20261209-0000099");

            // Cafe24 sends no signature of the body. This pins the limit so that nobody reads the endpoint as
            // integrity-checked for Cafe24: an application reads the order back through the API before it acts.
            assertThat(mvc.perform(cafe24Delivery(changed, CAFE24_KEY)).andReturn().getResponse().getStatus()).isEqualTo(200);
            assertThat(handled(context).get(0).json().path("resource").path("order_id").asText()).isEqualTo("20261209-0000099");
        });
    }

    @Test
    @DisplayName("Cafe24: should refuse every delivery when the app has no webhook key")
    void cafe24WithoutAKey() throws Exception {
        runner.withPropertyValues("commerce.cafe24.client-id=cafe24-id", "commerce.cafe24.client-secret=cafe24-secret").run(context -> {
            MockMvc mvc = mockMvc(context);

            assertThat(mvc.perform(cafe24Delivery(CAFE24_ORDER, CAFE24_KEY)).andReturn().getResponse().getStatus()).isEqualTo(401);
            assertThat(mvc.perform(cafe24Delivery(CAFE24_ORDER, null)).andReturn().getResponse().getStatus()).isEqualTo(401);
            assertThat(mvc.perform(cafe24Delivery(CAFE24_ORDER, "")).andReturn().getResponse().getStatus()).isEqualTo(401);
            assertThat(handled(context)).isEmpty();
        });
    }

    @Test
    @DisplayName("Should refuse a delivery to a platform that is not configured, however well it is signed")
    void refusesAPlatformThatIsNotConfigured() throws Exception {
        // Only Cafe24 is configured; the other three modules are on the classpath
        runner.withPropertyValues(CAFE24).run(context -> {
            MockMvc mvc = mockMvc(context);
            byte[] shopifyBody = utf8(SHOPIFY_ORDER);
            byte[] globalBody = utf8(GLOBAL_ORDER);

            assertThat(mvc.perform(shopifyDelivery(shopifyBody, shopifyBody)).andReturn().getResponse().getStatus()).isEqualTo(404);
            assertThat(mvc.perform(shoplineGlobalDelivery(globalBody, Base64.getEncoder().encodeToString(hmac(GLOBAL_SECRET, globalBody))))
                .andReturn().getResponse().getStatus()).isEqualTo(404);
            assertThat(mvc.perform(shoplineAsiaDelivery(ASIA_ORDER, shoplineAsiaSignature(ASIA_ORDER))).andReturn().getResponse().getStatus())
                .isEqualTo(404);
            // The handshake of a platform that is not configured is not answered either
            assertThat(mvc.perform(post("/webhooks/shopline-asia").content(utf8("{\"topic\":\"webhook/verification\"}")))
                .andReturn().getResponse().getStatus()).isEqualTo(404);
            // No platform of that name, and Cafe24's key opens only Cafe24's path
            assertThat(mvc.perform(post("/webhooks/woocommerce").content(utf8(CAFE24_ORDER)).header("X-API-Key", CAFE24_KEY))
                .andReturn().getResponse().getStatus()).isEqualTo(404);
            assertThat(mvc.perform(post("/webhooks/CAFE24").content(utf8(CAFE24_ORDER)).header("X-API-Key", CAFE24_KEY))
                .andReturn().getResponse().getStatus()).isEqualTo(404);
            assertThat(handled(context)).isEmpty();

            // The control: the same application accepts Cafe24's delivery
            assertThat(mvc.perform(cafe24Delivery(CAFE24_ORDER, CAFE24_KEY)).andReturn().getResponse().getStatus()).isEqualTo(200);
            assertThat(handled(context)).hasSize(1);
        });
    }

    @Test
    @DisplayName("Should offer deliveries by POST only, with or without a trailing slash, and nothing when the endpoint is not switched on")
    void offersOnlyThePostEndpoint() throws Exception {
        allPlatforms().run(context -> {
            MockMvc mvc = mockMvc(context);
            byte[] body = utf8(SHOPIFY_ORDER);

            assertThat(mvc.perform(get("/webhooks/shopify")).andReturn().getResponse().getStatus()).isEqualTo(405);
            assertThat(mvc.perform(post("/webhooks")).andReturn().getResponse().getStatus()).isEqualTo(404);
            assertThat(mvc.perform(post("/webhooks/shopify/test").content(body)).andReturn().getResponse().getStatus()).isEqualTo(404);
            assertThat(handled(context)).isEmpty();

            MockHttpServletRequestBuilder withSlash = post("/webhooks/cafe24/").content(utf8(CAFE24_ORDER)).header("X-API-Key", CAFE24_KEY);
            assertThat(mvc.perform(withSlash).andReturn().getResponse().getStatus()).isEqualTo(200);
        });

        allPlatforms().withPropertyValues("commerce.webhook.enabled=false").run(context -> {
            MockMvc mvc = mockMvc(context);
            byte[] body = utf8(SHOPIFY_ORDER);

            assertThat(mvc.perform(shopifyDelivery(body, body)).andReturn().getResponse().getStatus()).isEqualTo(404);
            assertThat(handled(context)).isEmpty();
        });
    }
}
