package io.github.astroryan.commerce.shopify;

import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.AccessTokenProvider;
import io.github.astroryan.commerce.http.ApiCallExecutor;
import io.github.astroryan.commerce.http.GraphQlIdempotency;
import io.github.astroryan.commerce.http.GraphQlInvoker;
import io.github.astroryan.commerce.http.RequestAuthorizer;
import io.github.astroryan.commerce.http.RestInvoker;
import io.github.astroryan.commerce.shopify.admin.ShopifyAdminClient;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminMutations;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminQueries;
import io.github.astroryan.commerce.shopify.storefront.v2026_10.StorefrontMutations;
import io.github.astroryan.commerce.shopify.auth.ShopifyAuth;
import io.github.astroryan.commerce.shopify.http.ShopifyCostThrottle;
import io.github.astroryan.commerce.shopify.http.ShopifyErrorDecoder;
import io.github.astroryan.commerce.shopify.http.ShopifyGraphQl;
import io.github.astroryan.commerce.shopify.http.ShopifyRestThrottle;
import io.github.astroryan.commerce.shopify.http.ShopifyUrls;
import io.github.astroryan.commerce.shopify.rest.ShopifyRestClient;
import io.github.astroryan.commerce.spi.CommerceAdapter;
import io.github.astroryan.commerce.spi.StoreFactCache;
import io.github.astroryan.commerce.shopify.storefront.ShopifyStorefrontAccess;
import io.github.astroryan.commerce.shopify.storefront.ShopifyStorefrontClient;
import io.github.astroryan.commerce.shopify.webhook.ShopifyWebhookVerifier;

import reactor.core.publisher.Mono;

import java.time.Clock;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * The entry to Shopify for one app: the native clients of a store, the authorization flows and the
 * webhook verifier. A store is named by its shop domain:
 * {@code StoreRef.of(Platform.SHOPIFY, "acme.myshopify.com")}.
 *
 * <pre>{@code
 * Shopify shopify = Shopify.create(ShopifyApp.builder().clientId("…").clientSecret("…").build(), runtime);
 * shopify.admin(store).execute(AdminQueries.shop());
 * }</pre>
 */
public final class Shopify {

    /** The header that carries the Admin API token, for GraphQL and REST. */
    static final String ACCESS_TOKEN_HEADER = "X-Shopify-Access-Token";

    private final CommerceRuntime runtime;
    private final ShopifyUrls urls;
    private final ShopifyAuth auth;
    private final ShopifyWebhookVerifier webhookVerifier;
    private final ShopifyErrorDecoder errorDecoder;
    private final ApiCallExecutor adminExecutor;
    private final ApiCallExecutor restExecutor;
    private final GraphQlInvoker adminInvoker;
    // The Admin client reserves query costs in the same bucket that the pipeline corrects from responses
    private final Map<StoreRef, ShopifyCostThrottle> costThrottles = new ConcurrentHashMap<>();
    private final StoreFactCache<String> shopCurrencies;

    private Shopify(ShopifyApp app, CommerceRuntime runtime, String baseUrl, Clock clock) {
        this.runtime = Objects.requireNonNull(runtime, "runtime");
        this.shopCurrencies = new StoreFactCache<>(runtime.clock(), StoreFactCache.STORE_CURRENCY_MAX_AGE);
        Objects.requireNonNull(app, "app");
        this.urls = new ShopifyUrls(baseUrl);
        this.auth = new ShopifyAuth(app, urls, runtime.transport(), runtime.mapper(), runtime.tokenStore(), clock);
        this.webhookVerifier = new ShopifyWebhookVerifier(app.clientSecret(), runtime.mapper());
        this.errorDecoder = new ShopifyErrorDecoder(runtime.mapper());

        AccessTokenProvider tokens = new AccessTokenProvider(runtime.tokenStore(), auth, runtime.listeners());
        RequestAuthorizer authorizer = (call, token) -> call.withHeader(ACCESS_TOKEN_HEADER, token.accessToken());
        this.adminExecutor = ApiCallExecutor.builder()
            .transport(runtime.transport())
            .authorizer(authorizer)
            .throttle(this::costThrottle)
            .errorDecoder(errorDecoder)
            .tokens(tokens)
            .listeners(runtime.listeners())
            .build();
        this.restExecutor = ApiCallExecutor.builder()
            .transport(runtime.transport())
            .authorizer(authorizer)
            .throttle(store -> new ShopifyRestThrottle())
            .errorDecoder(errorDecoder)
            .tokens(tokens)
            .listeners(runtime.listeners())
            .build();
        // A raw mutation may be sent again only for the root fields the stored schema names for a key
        this.adminInvoker = new GraphQlInvoker(adminExecutor, runtime.mapper(), urls::adminGraphQl,
            new GraphQlIdempotency(AdminMutations.IDEMPOTENCY_DIRECTIVE, AdminMutations.IDEMPOTENCY_DIRECTIVE_FIELDS,
                AdminMutations.IDEMPOTENCY_KEY_ARGUMENT, AdminMutations.IDEMPOTENCY_KEY_ARGUMENT_FIELDS));
    }

    public static Shopify create(ShopifyApp app, CommerceRuntime runtime) {
        return new Shopify(app, runtime, null, Clock.systemUTC());
    }

    /**
     * @param baseUrl every request of every store, API and authorization alike, goes to this URL plus
     *                the path Shopify documents after the host. For tests against a mock server.
     */
    public static Shopify create(ShopifyApp app, CommerceRuntime runtime, String baseUrl) {
        return new Shopify(app, runtime, Objects.requireNonNull(baseUrl, "baseUrl"), Clock.systemUTC());
    }

    // For the tests of the token grants: the moment a token response is counted from
    static Shopify create(ShopifyApp app, CommerceRuntime runtime, String baseUrl, Clock clock) {
        return new Shopify(app, runtime, Objects.requireNonNull(baseUrl, "baseUrl"), clock);
    }

    /** The Admin GraphQL API of the store, called with the store's token from the runtime's token store. */
    public ShopifyAdminClient admin(StoreRef store) {
        urls.origin(store);
        return new ShopifyAdminClient(new ShopifyGraphQl(adminInvoker, runtime.mapper(), store), costThrottle(store));
    }

    /** The Storefront API of the store, called with the Storefront token given here. */
    public ShopifyStorefrontClient storefront(StoreRef store, ShopifyStorefrontAccess access) {
        urls.origin(store);
        Objects.requireNonNull(access, "access");
        // No throttle and no token store are involved, so a pipeline per client costs nothing
        return new ShopifyStorefrontClient(buyerIp -> new ShopifyGraphQl(new GraphQlInvoker(
            ApiCallExecutor.builder()
                .transport(runtime.transport())
                .authorizer((call, token) -> access.authorize(call, buyerIp))
                .errorDecoder(errorDecoder)
                .listeners(runtime.listeners())
                .build(),
            runtime.mapper(), urls::storefrontGraphQl,
            new GraphQlIdempotency(StorefrontMutations.IDEMPOTENCY_DIRECTIVE, StorefrontMutations.IDEMPOTENCY_DIRECTIVE_FIELDS,
                StorefrontMutations.IDEMPOTENCY_KEY_ARGUMENT, StorefrontMutations.IDEMPOTENCY_KEY_ARGUMENT_FIELDS)),
            runtime.mapper(), store), null);
    }

    /** The REST Admin API of the store, untyped. */
    public ShopifyRestClient rest(StoreRef store) {
        return new ShopifyRestClient(RestInvoker.create(restExecutor, runtime.mapper(), store, urls.adminRest(store)));
    }

    /** The authorization code flow, token exchange and the client credentials grant. */
    public ShopifyAuth auth() {
        return auth;
    }

    public ShopifyWebhookVerifier webhookVerifier() {
        return webhookVerifier;
    }

    /** The adapter of this platform for {@code Commerce.of(..)}. */
    public CommerceAdapter adapter() {
        return new ShopifyAdapter(this, runtime);
    }

    // For the tests of the adapter: idempotency keys that can be predicted
    CommerceAdapter adapter(Supplier<String> idempotencyKeys) {
        return new ShopifyAdapter(this, runtime, idempotencyKeys);
    }

    /**
     * The shop's currency, for the adapter: read with the first write of a price in a store, trusted for
     * five minutes ({@link StoreFactCache#STORE_CURRENCY_MAX_AGE}) and read again with the first write
     * of a price after that; a failed read is not kept. Empty for a currency this SDK version does not
     * know. {@link StoreFactCache} says what race remains: Shopify takes a price as a bare amount, so a
     * currency the merchant changes inside the five minutes, or between this read and the write, is not seen.
     */
    Mono<String> shopCurrency(StoreRef store) {
        return shopCurrencies.get(store, () -> admin(store)
            .execute(AdminQueries.shop().select(selection -> selection.currencyCode()))
            .flatMap(read -> Mono.justOrEmpty(read.currencyCode()))
            .map(Enum::name)
            // a currency that cannot be compared: nothing is refused then
            .filter(code -> !code.equals("UNKNOWN_TO_SDK")));
    }

    private ShopifyCostThrottle costThrottle(StoreRef store) {
        return costThrottles.computeIfAbsent(store, key -> new ShopifyCostThrottle());
    }
}
