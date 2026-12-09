package io.github.astroryan.commerce.shoplineasia;

import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.AccessTokenProvider;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.http.ApiCallExecutor;
import io.github.astroryan.commerce.http.RestInvoker;
import io.github.astroryan.commerce.shoplineasia.auth.ShoplineAsiaAuth;
import io.github.astroryan.commerce.shoplineasia.http.ShoplineAsiaAuthorizer;
import io.github.astroryan.commerce.shoplineasia.http.ShoplineAsiaErrorDecoder;
import io.github.astroryan.commerce.shoplineasia.http.ShoplineAsiaThrottle;
import io.github.astroryan.commerce.shoplineasia.openapi.ShoplineAsiaOpenApi;
import io.github.astroryan.commerce.shoplineasia.storefront.ShoplineAsiaStorefrontApi;
import io.github.astroryan.commerce.shoplineasia.storefront.ShoplineAsiaStorefrontInvoker;
import io.github.astroryan.commerce.shoplineasia.storefront.admin.ShoplineAsiaStorefrontAdminApi;
import io.github.astroryan.commerce.shoplineasia.webhook.ShoplineAsiaWebhookVerifier;
import io.github.astroryan.commerce.spi.CommerceAdapter;
import reactor.core.publisher.Mono;

import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * The entry to SHOPLINE Asia: stores on {@code *.shoplineapp.com}, API {@code open.shopline.io},
 * apps from developers.shoplineapp.com. It is not SHOPLINE global ({@code *.myshopline.com}),
 * which is the module {@code shopline-global}; the two share only the brand name.
 *
 * A store is identified by its merchant ID (24 hexadecimal characters). The API has one host for
 * all merchants and no versions; the token alone says which merchant a call is for.
 *
 * <pre>{@code
 * ShoplineAsia shoplineAsia = ShoplineAsia.create(ShoplineAsiaApp.builder("my-handle").build(), runtime);
 * StoreRef store = StoreRef.of(Platform.SHOPLINE_ASIA, "5e840cae77cb07003243f7c7");
 * runtime.tokenStore().save(store, StoreToken.nonExpiring(staffToken)).block();
 * Order order = shoplineAsia.openApi(store).orders().getOrder(GetOrderRequest.builder().id(orderId).build()).block();
 * }</pre>
 */
public final class ShoplineAsia {

    /** The one host of the Open API, for all merchants. */
    public static final String OPEN_API_HOST = "https://open.shopline.io";
    /** The API has this one version and no policy for others. */
    static final String OPEN_API_PATH = "/v1";
    static final String STOREFRONT_PATH = "/storefront-api/v1";

    private final CommerceRuntime runtime;
    private final ApiCallExecutor openApiExecutor;
    private final String openApiUrl;
    private final ApiCallExecutor storefrontExecutor;
    private final String storefrontHost;
    private final ShoplineAsiaAuth auth;
    private final ShoplineAsiaWebhookVerifier webhookVerifier;
    private final ShoplineAsiaAdapter adapter;

    /**
     * @param storefrontHost replaces {@code https://{handle}.shoplineapp.com} for every store; null in production
     */
    private ShoplineAsia(ShoplineAsiaApp app, CommerceRuntime runtime, String openApiHost, String authorizationServer,
                         String storefrontHost, LongSupplier nanoTime) {
        this.runtime = runtime;
        this.openApiUrl = openApiHost + OPEN_API_PATH;
        this.storefrontHost = storefrontHost;
        // No token store (the tokens come with each client) and no throttle: the Storefront API documents no limit
        this.storefrontExecutor = ApiCallExecutor.builder()
            .transport(runtime.transport())
            .authorizer((call, token) -> call.withHeader("User-Agent", app.userAgent()))
            .errorDecoder(new ShoplineAsiaErrorDecoder(runtime.mapper()))
            .listeners(runtime.listeners())
            .build();
        this.auth = new ShoplineAsiaAuth(app, runtime.transport(), runtime.tokenStore(), runtime.mapper(), authorizationServer);
        this.webhookVerifier = new ShoplineAsiaWebhookVerifier(app, runtime.mapper());
        // One executor for all stores: it holds the throttle of each
        this.openApiExecutor = ApiCallExecutor.builder()
            .transport(runtime.transport())
            .authorizer(new ShoplineAsiaAuthorizer(app.userAgent()))
            .throttle(store -> new ShoplineAsiaThrottle(nanoTime))
            .errorDecoder(new ShoplineAsiaErrorDecoder(runtime.mapper()))
            .tokens(new AccessTokenProvider(runtime.tokenStore(), auth, runtime.listeners()))
            .listeners(runtime.listeners())
            .build();
        // One adapter: it keeps the default language of each store
        this.adapter = new ShoplineAsiaAdapter(this, runtime, app.timeZone());
    }

    public static ShoplineAsia create(ShoplineAsiaApp app, CommerceRuntime runtime) {
        return new ShoplineAsia(Objects.requireNonNull(app, "app"), Objects.requireNonNull(runtime, "runtime"),
            OPEN_API_HOST, ShoplineAsiaAuth.AUTHORIZATION_SERVER, null, System::nanoTime);
    }

    /**
     * For tests against a mock server: every request, API and authorization alike, goes to
     * {@code baseUrl} followed by the path the platform documents after its host ({@code /v1/orders},
     * {@code /oauth/token}).
     *
     * @param baseUrl without a trailing slash
     */
    public static ShoplineAsia create(ShoplineAsiaApp app, CommerceRuntime runtime, String baseUrl) {
        return create(app, runtime, baseUrl, System::nanoTime);
    }

    // For the tests of the throttle: the clock every store's throttle counts its window on
    static ShoplineAsia create(ShoplineAsiaApp app, CommerceRuntime runtime, String baseUrl, LongSupplier nanoTime) {
        Objects.requireNonNull(baseUrl, "baseUrl");
        return new ShoplineAsia(Objects.requireNonNull(app, "app"), Objects.requireNonNull(runtime, "runtime"), baseUrl, baseUrl,
            baseUrl, nanoTime);
    }

    /** The generated client of the Open API for one store. Its calls use the token stored for the store. */
    public ShoplineAsiaOpenApi openApi(StoreRef store) {
        checkStore(store);
        return new ShoplineAsiaOpenApi(RestInvoker.create(openApiExecutor, runtime.mapper(), store, openApiUrl));
    }

    /**
     * The eight Open API operations that manage storefront tokens and storefront OAuth applications.
     * They use the store's Open API token and need the scopes {@code storefront_tokens} and
     * {@code storefront/oauth_applications}.
     */
    public ShoplineAsiaStorefrontAdminApi storefrontAdmin(StoreRef store) {
        checkStore(store);
        return new ShoplineAsiaStorefrontAdminApi(RestInvoker.create(openApiExecutor, runtime.mapper(), store, openApiUrl));
    }

    /**
     * The generated client of the Storefront API (carts and promotions) of one store, at
     * {@code https://{handle}.shoplineapp.com/storefront-api/v1}.
     *
     * @param handle          the store's handle, as {@link #merchantHandle} reports it
     * @param storefrontToken made with {@code storefrontAdmin(store).storefrontTokens().createStorefrontToken(..)}
     * @param customerToken   the access token of a logged-in customer, or null for a guest
     */
    public ShoplineAsiaStorefrontApi storefront(StoreRef store, String handle, String storefrontToken, String customerToken) {
        checkStore(store);
        if (handle == null || !handle.matches("[A-Za-z0-9_-]+")) {
            throw new IllegalArgumentException("'" + handle + "' is not a store handle (the first part of {handle}.shoplineapp.com)");
        }
        String url = (storefrontHost != null ? storefrontHost : "https://" + handle + ".shoplineapp.com") + STOREFRONT_PATH;
        return new ShoplineAsiaStorefrontApi(new ShoplineAsiaStorefrontInvoker(
            RestInvoker.create(storefrontExecutor, runtime.mapper(), store, url), storefrontToken, customerToken));
    }

    /** The OAuth flow, the token refresh and the installation tokens. */
    public ShoplineAsiaAuth auth() {
        return auth;
    }

    public ShoplineAsiaWebhookVerifier webhookVerifier() {
        return webhookVerifier;
    }

    /** The adapter of this platform for {@code Commerce.of(..)}. */
    public CommerceAdapter adapter() {
        return adapter;
    }

    /**
     * A check for start-up: asks the platform whose token is stored for the store
     * ({@code GET /token/info}).
     *
     * @return the handle of the merchant, the {@code {handle}} of {@code {handle}.shoplineapp.com}.
     *         It fails with kind {@code AUTHENTICATION} when the token belongs to another merchant
     *         than the store names, and as the call fails for a token the platform does not accept
     *         (a token of SHOPLINE global, for one).
     */
    public Mono<String> merchantHandle(StoreRef store) {
        return Mono.defer(() -> openApi(store).tokens().getTokenInfo())
            .map(info -> {
                // The reference types 'merchant' as an object without fields and shows _id, email, handle, name
                Map<?, ?> merchant = info.getMerchant() instanceof Map<?, ?> map ? map : Map.of();
                if (!store.storeId().equals(merchant.get("_id"))) {
                    throw CommerceException.builder(ErrorKind.AUTHENTICATION,
                        "The token stored for " + store + " belongs to merchant " + merchant.get("_id")).store(store).build();
                }
                return String.valueOf(merchant.get("handle"));
            });
    }

    private static void checkStore(StoreRef store) {
        if (store.platform() != Platform.SHOPLINE_ASIA) {
            throw new IllegalArgumentException(store + " is not a SHOPLINE Asia store");
        }
        if (store.storeId().toLowerCase(Locale.ROOT).endsWith("myshopline.com")) {
            throw new IllegalArgumentException(store.storeId() + " is a store of SHOPLINE global (*.myshopline.com): use the "
                + "module shopline-global and Platform.SHOPLINE_GLOBAL. A SHOPLINE Asia store (*.shoplineapp.com) is "
                + "identified by its merchant ID");
        }
    }
}
