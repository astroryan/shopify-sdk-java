package io.github.astroryan.commerce;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.auth.AccessTokenProvider;
import io.github.astroryan.commerce.auth.CredentialState;
import io.github.astroryan.commerce.auth.InMemoryTokenStore;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.auth.TokenRefresher;
import io.github.astroryan.commerce.auth.TokenStore;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.extension.OpaqueExtension;
import io.github.astroryan.commerce.model.Fulfillment;
import io.github.astroryan.commerce.model.Image;
import io.github.astroryan.commerce.model.Order;
import io.github.astroryan.commerce.model.Product;
import io.github.astroryan.commerce.model.ProductStatus;
import io.github.astroryan.commerce.model.UpdateTracking;
import io.github.astroryan.commerce.model.WebhookSubscription;
import io.github.astroryan.commerce.model.WebhookTopic;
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

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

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
        // Nor does what a token store holds beside it; the digest of a revoked token is no secret, and is not printed either
        assertThat(new CredentialState(token, Instant.EPOCH, "sign4ture").toString()).doesNotContain(SECRETS)
            .isEqualTo("CredentialState[token=present, lastEventAt=1970-01-01T00:00:00Z, revokedTokenDigest=present]");
        assertThat(CredentialState.EMPTY.toString()).isEqualTo("CredentialState[token=none, lastEventAt=null, revokedTokenDigest=none]");
    }

    // Re-review of 2026-12-10: the records of the unified model printed a whole address
    @Test
    @DisplayName("A webhook subscription and an image print their address without its query and user information")
    void addressesOfTheUnifiedModel() {
        WebhookSubscription subscription = new WebhookSubscription("7", WebhookTopic.ORDER_CREATED, "orders/create",
            URI.create("https://hook:p4ssword@app.example.test/webhooks/shopify?key=cafe24-webhook-key#sign4ture"));
        assertThat(subscription.toString()).doesNotContain(SECRETS)
            .contains("WebhookSubscription[id=7", "ORDER_CREATED", "orders/create", "address=https://app.example.test/webhooks/shopify?***]");

        Image image = new Image("https://cdn.example.test/files/board.png?X-Amz-Signature=sign4ture&token=shpat_access", "A board");
        assertThat(image.toString()).doesNotContain(SECRETS)
            .isEqualTo("Image[url=https://cdn.example.test/files/board.png?***, altText=A board]");

        // Also inside the records that hold them, and in a tracking address
        Product product = new Product(STORE, "1", "Board", "<img src=\"https://cdn.example.test/a.png?token=shpat_access\">", "board",
            ProductStatus.ACTIVE, null, List.of(), List.of(), List.of(), List.of(image), null, null, null);
        assertThat(product.toString()).doesNotContain(SECRETS).contains("title=Board", "https://cdn.example.test/a.png?***\">");
        Fulfillment fulfillment = Fulfillment.builder().id("f1")
            .trackingUrl("https://track.example.test/t/123?auth=refresh-t0ken").build();
        assertThat(fulfillment.toString()).doesNotContain(SECRETS).contains("trackingUrl=https://track.example.test/t/123?***");
    }

    /**
     * Every record of the unified model, found on the class path, with an address that carries
     * credentials in every String and URI it holds, at every depth. A record that is added later and
     * prints itself as records do by default fails here.
     */
    @Test
    @DisplayName("No record of the unified model prints the query, the fragment or the user information of an address")
    void everyRecordOfTheUnifiedModel() throws Exception {
        List<Class<?>> records = recordsOfThePackageOf(Product.class);
        assertThat(records).as("the records found in the model package").hasSizeGreaterThanOrEqualTo(30)
            .contains(Product.class, Image.class, WebhookSubscription.class, Order.class, UpdateTracking.class);

        for (Class<?> type : records) {
            Object record = sample(type);
            assertThat(record.toString()).as(type.getSimpleName())
                .doesNotContain("MARKER")
                .startsWith(type.getSimpleName() + "[");
            if (type.getRecordComponents().length > 0 && record.toString().contains("://")) {
                assertThat(record.toString()).as(type.getSimpleName()).contains("https://example.test/files/1.png?***");
            }
        }
        // The same for the extensions an entity carries, whatever their own text is
        assertThat(sample(OpaqueExtension.class).toString()).doesNotContain("MARKER").contains("https://example.test/files/1.png?***");
    }

    private static final String ADDRESS_WITH_SECRETS =
        "https://MARKER-USER:MARKER-PASSWORD@example.test/files/1.png?X-Signature=MARKER-QUERY&token=MARKER-QUERY#MARKER-FRAGMENT";

    private static List<Class<?>> recordsOfThePackageOf(Class<?> member) throws Exception {
        // The classes of the module under test are a directory or a jar on the class path
        Path location = Path.of(member.getProtectionDomain().getCodeSource().getLocation().toURI());
        List<Class<?>> records = new ArrayList<>();
        try (FileSystem jar = Files.isDirectory(location) ? null : FileSystems.newFileSystem(location);
             Stream<Path> files = Files.list((jar == null ? location : jar.getPath("/")).resolve(member.getPackageName().replace('.', '/')))) {
            for (Path file : files.filter(path -> path.getFileName().toString().endsWith(".class")).sorted().toList()) {
                String name = file.getFileName().toString();
                Class<?> type = Class.forName(member.getPackageName() + "." + name.substring(0, name.length() - ".class".length()));
                if (type.isRecord()) {
                    records.add(type);
                }
            }
        }
        return records;
    }

    /** A value of the type with {@link #ADDRESS_WITH_SECRETS} wherever text or an address fits; fails for a type it does not know. */
    private static Object sample(Type type) throws Exception {
        Class<?> raw = (Class<?>) (type instanceof ParameterizedType parameterized ? parameterized.getRawType() : type);
        Type[] arguments = type instanceof ParameterizedType parameterized ? parameterized.getActualTypeArguments() : new Type[0];
        if (raw == String.class) {
            return ADDRESS_WITH_SECRETS;
        } else if (raw == URI.class) {
            return URI.create(ADDRESS_WITH_SECRETS);
        } else if (raw == JsonNode.class) {
            return new ObjectMapper().createObjectNode().put("link", ADDRESS_WITH_SECRETS)
                .set("nested", new ObjectMapper().createArrayNode().add(ADDRESS_WITH_SECRETS));
        } else if (raw == Extensions.class) {
            return Extensions.none().with((OpaqueExtension) sample(OpaqueExtension.class));
        } else if (raw == List.class) {
            return List.of(sample(arguments[0]), sample(arguments[0]));
        } else if (raw == Map.class) {
            return Map.of(sample(arguments[0]), sample(arguments[1]));
        } else if (raw.isEnum()) {
            return raw.getEnumConstants()[0];
        } else if (raw.isRecord()) {
            RecordComponent[] components = raw.getRecordComponents();
            Class<?>[] types = new Class<?>[components.length];
            Object[] values = new Object[components.length];
            for (int i = 0; i < components.length; i++) {
                types[i] = components[i].getType();
                values[i] = sample(components[i].getGenericType());
            }
            return raw.getDeclaredConstructor(types).newInstance(values);
        } else if (raw == Integer.class || raw == int.class) {
            return 1;
        } else if (raw == Long.class || raw == long.class) {
            return 1L;
        } else if (raw == Boolean.class || raw == boolean.class) {
            return true;
        } else if (raw == BigDecimal.class) {
            return BigDecimal.ONE;
        } else if (raw == Instant.class) {
            return Instant.EPOCH;
        } else if (raw == ZoneId.class) {
            return ZoneId.of("UTC");
        }
        throw new AssertionError("The test has no sample value for " + type + ": add one, with an address if the type can hold text");
    }

    @Test
    @DisplayName("A token store's failure is the cause of TOKEN_NOT_SAVED, and its message is not repeated in the error's own")
    void tokenStoreFailure() {
        StoreToken old = new StoreToken("old-access", Instant.EPOCH, "old-refresh", null, Set.of());
        // What a database driver says of the row it could not write
        IllegalStateException driver = new IllegalStateException(
            "ERROR: duplicate key value. Detail: Failing row contains (merchant-1, shpat_access, refresh-t0ken).");
        TokenStore failing = new InMemoryTokenStore() {
            @Override
            public Mono<StoreToken> refreshExclusively(StoreRef store, StoreToken seen, Function<StoreToken, Mono<StoreToken>> refresher) {
                return refresher.apply(seen).flatMap(fresh -> Mono.error(driver));
            }
        };
        failing.save(STORE, old).block();
        TokenRefresher refresher = new TokenRefresher() {
            @Override
            public Duration refreshAhead() {
                return Duration.ofMinutes(5);
            }

            @Override
            public Mono<StoreToken> refresh(StoreRef store, StoreToken current) {
                return Mono.just(new StoreToken("shpat_access", null, "refresh-t0ken", null, Set.of()));
            }
        };

        CommerceException failure = catchThrowableOfType(CommerceException.class,
            () -> new AccessTokenProvider(failing, refresher, List.of()).token(STORE).block(Duration.ofSeconds(5)));

        assertThat(failure.kind()).isEqualTo(ErrorKind.TOKEN_NOT_SAVED);
        assertThat(failure.getMessage()).doesNotContain(SECRETS).doesNotContain("Failing row")
            .contains("merchant-1", "failed to save", "IllegalStateException");
        assertThat(failure.toString()).doesNotContain(SECRETS);
        // The driver's own text is still there for whoever reads the cause on purpose
        assertThat(failure).hasCause(driver);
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
