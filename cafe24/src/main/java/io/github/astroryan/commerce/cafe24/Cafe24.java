package io.github.astroryan.commerce.cafe24;

import com.fasterxml.jackson.core.type.TypeReference;
import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.AccessTokenProvider;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.Cafe24AdminApi;
import io.github.astroryan.commerce.cafe24.auth.Cafe24Auth;
import io.github.astroryan.commerce.cafe24.customer.v2026_09_01.Cafe24CustomerApi;
import io.github.astroryan.commerce.cafe24.front.v2026_09_01.Cafe24FrontApi;
import io.github.astroryan.commerce.cafe24.http.Cafe24Authorizer;
import io.github.astroryan.commerce.cafe24.http.Cafe24ErrorDecoder;
import io.github.astroryan.commerce.cafe24.http.Cafe24Throttle;
import io.github.astroryan.commerce.cafe24.http.Cafe24Urls;
import io.github.astroryan.commerce.cafe24.webhook.Cafe24WebhookVerifier;
import io.github.astroryan.commerce.http.ApiCallExecutor;
import io.github.astroryan.commerce.http.RequestAuthorizer;
import io.github.astroryan.commerce.http.RestCall;
import io.github.astroryan.commerce.http.RestInvoker;
import io.github.astroryan.commerce.http.RestResponse;
import io.github.astroryan.commerce.spi.CommerceAdapter;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * The entry to Cafe24 for one app: the generated clients of the Admin, Front and Customer APIs
 * (version {@value Cafe24Authorizer#API_VERSION}) for a mall, the authorization flow and the
 * webhook verifier. A store is a mall: {@code StoreRef.of(Platform.CAFE24, mallId)}.
 *
 * <pre>{@code
 * Cafe24 cafe24 = Cafe24.create(Cafe24App.builder().clientId("…").clientSecret("…").build(), runtime);
 * cafe24.admin(mall).orderOrders().getOrders(GetOrdersRequest.builder()
 *         .startDate("2026-12-01").endDate("2026-12-09").embed("items,receivers").limit(100).build());
 * }</pre>
 *
 * <p>A mall has several shops (languages or markets), numbered by {@code shop_no}; one token serves
 * all. The shop is a field of each request: {@code shopNo(2)} on a read, {@code shopNo(2)} next to
 * {@code request(…)} in the body of a write. Without it Cafe24 uses shop 1.
 *
 * <p>No write is sent again after an HTTP 5xx or a timeout, because Cafe24 has no idempotency key:
 * read back before repeating one (a shipment by {@code tracking_no}, a product by
 * {@code custom_product_code}).
 */
public final class Cafe24 {

    private final Cafe24App app;
    private final CommerceRuntime runtime;
    private final Cafe24Urls urls;
    private final Cafe24Auth auth;
    private final AccessTokenProvider tokens;
    private final Cafe24WebhookVerifier webhookVerifier;
    private final ApiCallExecutor admin;
    private final ApiCallExecutor front;
    private final ApiCallExecutor customer;
    private final Cafe24Adapter adapter;

    private Cafe24(Cafe24App app, CommerceRuntime runtime, String baseUrl, Clock clock) {
        this.app = Objects.requireNonNull(app, "app");
        this.runtime = Objects.requireNonNull(runtime, "runtime");
        this.urls = new Cafe24Urls(baseUrl);
        this.auth = new Cafe24Auth(app, urls, runtime.transport(), runtime.mapper(), runtime.tokenStore(), clock);
        this.tokens = new AccessTokenProvider(runtime.tokenStore(), auth, runtime.listeners());
        this.webhookVerifier = new Cafe24WebhookVerifier(app, runtime.mapper());
        this.admin = executor(Cafe24Authorizer.admin()).tokens(tokens).build();
        this.front = executor(Cafe24Authorizer.front(app)).build();
        this.customer = executor(Cafe24Authorizer.customer()).build();
        this.adapter = new Cafe24Adapter(this, runtime, clock);
    }

    public static Cafe24 create(Cafe24App app, CommerceRuntime runtime) {
        return new Cafe24(app, runtime, null, Clock.systemUTC());
    }

    /**
     * @param baseUrl replaces {@code https://{mall_id}.cafe24api.com} for every mall: all requests,
     *                authorization included, go to it plus the path Cafe24 documents (a mock server)
     */
    public static Cafe24 create(Cafe24App app, CommerceRuntime runtime, String baseUrl) {
        return new Cafe24(app, runtime, Objects.requireNonNull(baseUrl, "baseUrl"), Clock.systemUTC());
    }

    /**
     * For tests: {@code clock} is the adapter's "now", the end of an order search without {@code createdBefore},
     * and the moment a token response is counted from.
     */
    static Cafe24 create(Cafe24App app, CommerceRuntime runtime, String baseUrl, Clock clock) {
        return new Cafe24(app, runtime, baseUrl, clock);
    }

    /**
     * The adapter of this platform for {@code Commerce.of(..)}: the unified API of a mall on its
     * Admin client. Always the same object; it keeps the shops of each mall it has read.
     */
    public CommerceAdapter adapter() {
        return adapter;
    }

    /**
     * An adapter bound to one shop of a mall: its clients read and write shop {@code shopNo} wherever
     * the request names no other one with {@code scope(Cafe24Shop.of(n))}, including the operations
     * that take only IDs ({@code get}, {@code delete}, the variant and inventory reads,
     * {@code fulfillments().list}, {@code storeInfo()}), which a client of {@link #adapter()} does on
     * shop 1. {@code Commerce.of(..)} takes one adapter per platform; for several shops of a mall, keep
     * the clients: {@code cafe24.adapter(2).client(mall)}.
     *
     * @param shopNo Cafe24's {@code shop_no}, from 1
     */
    public CommerceAdapter adapter(int shopNo) {
        return adapter.forShop(shopNo);
    }

    // One executor per API: it holds the throttle of every mall for that API
    private ApiCallExecutor.Builder executor(RequestAuthorizer authorizer) {
        return ApiCallExecutor.builder()
            .transport(runtime.transport())
            .authorizer(authorizer)
            .throttle(store -> new Cafe24Throttle(store.storeId()))
            .errorDecoder(new Cafe24ErrorDecoder(runtime.mapper()))
            .listeners(runtime.listeners());
    }

    /** The Admin API of a mall, called with the mall's token from the runtime's token store. */
    public Cafe24AdminApi admin(StoreRef store) {
        return new Cafe24AdminApi(RestInvoker.create(admin, runtime.mapper(), store, urls.admin(store)));
    }

    /** The Front API of a mall: what a visitor may see, called with the app's Front API key. */
    public Cafe24FrontApi front(StoreRef store) {
        return new Cafe24FrontApi(RestInvoker.create(front, runtime.mapper(), store, urls.front(store)));
    }

    /**
     * The Customer API of a mall on behalf of one shopper.
     *
     * @param shopperAccessToken the shopper's OIDC access token. The SDK neither obtains nor
     *                           refreshes it: an HTTP 401 goes to the caller.
     */
    public Cafe24CustomerApi customer(StoreRef store, String shopperAccessToken) {
        Objects.requireNonNull(shopperAccessToken, "shopperAccessToken");
        RestInvoker invoker = RestInvoker.create(customer, runtime.mapper(), store, urls.front(store));
        return new Cafe24CustomerApi(new RestInvoker() {
            @Override
            public <T> Mono<RestResponse<T>> invoke(RestCall call, TypeReference<T> type) {
                Map<String, String> headers = new LinkedHashMap<>(call.headers());
                headers.put("Authorization", "Bearer " + shopperAccessToken);
                return invoker.invoke(new RestCall(call.operation(), call.method(), call.pathTemplate(), call.pathParams(),
                    call.queryParams(), headers, call.body(), call.replaySafety()), type);
            }
        });
    }

    /** The authorization flow, and the check of an app launch from the mall admin. */
    public Cafe24Auth auth() {
        return auth;
    }

    /**
     * The tokens of the malls. A mall whose token is not refreshed for two weeks loses its grant:
     * an application that must keep idle malls alive calls {@code refreshNow} from its scheduler.
     */
    public AccessTokenProvider tokens() {
        return tokens;
    }

    public Cafe24WebhookVerifier webhookVerifier() {
        return webhookVerifier;
    }

    public Cafe24App app() {
        return app;
    }
}
