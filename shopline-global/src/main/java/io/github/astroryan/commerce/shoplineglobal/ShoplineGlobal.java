package io.github.astroryan.commerce.shoplineglobal;

import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.AccessTokenProvider;
import io.github.astroryan.commerce.http.ApiCallExecutor;
import io.github.astroryan.commerce.http.GraphQlInvoker;
import io.github.astroryan.commerce.http.RestInvoker;
import io.github.astroryan.commerce.shoplineglobal.adapter.ShoplineGlobalAdapter;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.ShoplineGlobalAdminApi;
import io.github.astroryan.commerce.shoplineglobal.auth.ShoplineGlobalAuth;
import io.github.astroryan.commerce.shoplineglobal.graphql.ShoplineGlobalAdminGraphQl;
import io.github.astroryan.commerce.shoplineglobal.graphql.ShoplineGlobalStorefront;
import io.github.astroryan.commerce.shoplineglobal.http.ShoplineGlobalAuthorizer;
import io.github.astroryan.commerce.shoplineglobal.http.ShoplineGlobalErrorDecoder;
import io.github.astroryan.commerce.shoplineglobal.http.ShoplineGlobalThrottle;
import io.github.astroryan.commerce.shoplineglobal.webhook.ShoplineGlobalWebhookVerifier;
import io.github.astroryan.commerce.spi.CommerceAdapter;
import io.github.astroryan.commerce.webhook.WebhookVerifier;

import java.net.URI;
import java.time.Clock;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * The entry to SHOPLINE global, the platform of the stores at {@code {handle}.myshopline.com}. A store is
 * {@code StoreRef.of(Platform.SHOPLINE_GLOBAL, handle)}. It is not SHOPLINE Asia ({@code *.shoplineapp.com}),
 * which is the module {@code shopline-asia} and shares only the brand name.
 *
 * <p>An application builds one instance per app and keeps it: the instance holds the request throttle of
 * every store.
 */
public final class ShoplineGlobal {

    /** The API version this release is generated from and sends in every path. */
    public static final String API_VERSION = "v20260901";

    private static final Pattern HANDLE = Pattern.compile("[A-Za-z0-9][A-Za-z0-9-]*");

    private final CommerceRuntime runtime;
    private final String baseUrl;
    private final ApiCallExecutor adminRest;
    private final GraphQlInvoker adminGraphQl;
    private final ShoplineGlobalAuth auth;
    private final WebhookVerifier webhookVerifier;
    private final CommerceAdapter adapter;

    private ShoplineGlobal(ShoplineGlobalApp app, CommerceRuntime runtime, String baseUrl, Clock clock) {
        this.runtime = Objects.requireNonNull(runtime, "runtime");
        this.baseUrl = baseUrl;
        this.auth = new ShoplineGlobalAuth(app, runtime, this::baseUrl, clock);
        AccessTokenProvider tokens = new AccessTokenProvider(runtime.tokenStore(), auth, runtime.listeners());
        this.adminRest = ApiCallExecutor.builder()
            .transport(runtime.transport())
            .authorizer(new ShoplineGlobalAuthorizer())
            .throttle(ShoplineGlobalThrottle::new)
            .errorDecoder(ShoplineGlobalErrorDecoder.rest(runtime.mapper()))
            .tokens(tokens)
            .listeners(runtime.listeners())
            .build();
        // No client-side throttle: Admin GraphQL is limited by cost points whose numbers are not published
        ApiCallExecutor graphQl = ApiCallExecutor.builder()
            .transport(runtime.transport())
            .authorizer(new ShoplineGlobalAuthorizer())
            .errorDecoder(ShoplineGlobalErrorDecoder.graphQl(runtime.mapper()))
            .tokens(tokens)
            .listeners(runtime.listeners())
            .build();
        this.adminGraphQl = new GraphQlInvoker(graphQl, runtime.mapper(),
            store -> URI.create(baseUrl(store) + "/admin/graph/" + API_VERSION + "/graphql.json"));
        this.webhookVerifier = new ShoplineGlobalWebhookVerifier(app, runtime.mapper());
        // One per entry: it keeps the currency of each store
        this.adapter = new ShoplineGlobalAdapter(this, runtime);
    }

    public static ShoplineGlobal create(ShoplineGlobalApp app, CommerceRuntime runtime) {
        return new ShoplineGlobal(Objects.requireNonNull(app, "app"), runtime, null, Clock.systemUTC());
    }

    /**
     * For tests against a mock server: every request of every store, API and authorization alike, goes to
     * {@code baseUrl} plus the path SHOPLINE documents after {@code https://{handle}.myshopline.com}.
     *
     * @param baseUrl without a trailing slash
     */
    public static ShoplineGlobal create(ShoplineGlobalApp app, CommerceRuntime runtime, String baseUrl) {
        return create(app, runtime, baseUrl, Clock.systemUTC());
    }

    // For the tests of the authorization: the time token requests are signed with and callbacks are checked against
    static ShoplineGlobal create(ShoplineGlobalApp app, CommerceRuntime runtime, String baseUrl, Clock clock) {
        return new ShoplineGlobal(Objects.requireNonNull(app, "app"), runtime, Objects.requireNonNull(baseUrl, "baseUrl"), clock);
    }

    /** The generated Admin REST client of one store: all 446 operations of {@value #API_VERSION}. */
    public ShoplineGlobalAdminApi admin(StoreRef store) {
        return new ShoplineGlobalAdminApi(RestInvoker.create(adminRest, runtime.mapper(), store, baseUrl(store)));
    }

    /** The raw Admin GraphQL client of one store. */
    public ShoplineGlobalAdminGraphQl adminGraphQl(StoreRef store) {
        // Refuses a store that is not SHOPLINE global's here, not at the first request
        baseUrl(store);
        return new ShoplineGlobalAdminGraphQl(adminGraphQl, runtime.mapper(), store);
    }

    /**
     * The Storefront API of one store, called with the Storefront access token given here. The app gets such a
     * token from Admin REST (the operation {@code createAnAccessToken},
     * {@code POST /storefront_access_tokens.json}) once the store has granted it {@code unauthenticated_*} scopes.
     */
    public ShoplineGlobalStorefront storefront(StoreRef store, String storefrontAccessToken) {
        baseUrl(store);
        Objects.requireNonNull(storefrontAccessToken, "storefrontAccessToken");
        // No throttle and no token store are involved, so a pipeline per client costs nothing
        ApiCallExecutor storefront = ApiCallExecutor.builder()
            .transport(runtime.transport())
            .authorizer((call, token) -> call.withHeader("Authorization", "Bearer " + storefrontAccessToken))
            .errorDecoder(ShoplineGlobalErrorDecoder.graphQl(runtime.mapper()))
            .listeners(runtime.listeners())
            .build();
        return new ShoplineGlobalStorefront(new GraphQlInvoker(storefront, runtime.mapper(),
            target -> URI.create(baseUrl(target) + "/storefront/graph/" + API_VERSION + "/graphql.json")), runtime.mapper(), store);
    }

    /** The adapter of this platform for {@code Commerce.of(..)}: the unified API on the Admin REST client. */
    public CommerceAdapter adapter() {
        return adapter;
    }

    /** App authorization: the install request, the authorization URL, the callback and the token calls. */
    public ShoplineGlobalAuth auth() {
        return auth;
    }

    /** Verifies the webhooks SHOPLINE sends to this app. */
    public WebhookVerifier webhookVerifier() {
        return webhookVerifier;
    }

    /** The URL the documented paths of a store are appended to; it refuses what is not a SHOPLINE global store. */
    private String baseUrl(StoreRef store) {
        String handle = store.storeId();
        if (handle.endsWith("shoplineapp.com")) {
            throw new IllegalArgumentException(handle + " is a SHOPLINE Asia store (*.shoplineapp.com):"
                + " use the module shopline-asia and its entry class ShoplineAsia");
        }
        if (store.platform() != Platform.SHOPLINE_GLOBAL || !HANDLE.matcher(handle).matches()) {
            throw new IllegalArgumentException(store + " is not a SHOPLINE global store: the store ID is the"
                + " handle, the first part of {handle}.myshopline.com");
        }
        return baseUrl != null ? baseUrl : "https://" + handle + ".myshopline.com";
    }
}
