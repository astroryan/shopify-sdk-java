# commerce-sdk

A Java SDK for four commerce platforms: **Shopify**, **SHOPLINE global** (stores at `*.myshopline.com`),
**SHOPLINE Asia** (stores at `*.shoplineapp.com`) and **Cafe24**.

- **One unified API.** Products, variants, inventory, orders, fulfillments, customers, webhook
  subscriptions and store information have one model and one set of operations on every platform.
- **Typed platform extensions.** What only one platform has (Cafe24's supply price, Shopify's product
  type) is a typed extension object on the unified request or entity, never a map of strings.
- **The whole native API as well.** Each platform module carries clients generated from the platform's
  schema: REST, and GraphQL where the platform has it. The unified client hands out the native client
  of the same store (`client.unwrap(..)`).
- **The same rules everywhere** for tokens and their refresh, rate limits, retries, errors and webhook
  verification.

> **Status of 2.0.0: not yet verified against live stores.** See [Status](#status) before you rely on it.

Coming from version 1.x, the Shopify-only SDK? Everything changed: see [MIGRATION.md](MIGRATION.md).

## Contents

- [Artifacts](#artifacts) · [Requirements](#requirements) · [Quick start](#quick-start)
- Platforms: [Shopify](#shopify) · [SHOPLINE global](#shopline-global) · [SHOPLINE Asia](#shopline-asia) · [Cafe24](#cafe24)
- [With Spring Boot](#with-spring-boot) · [Configuration keys](#configuration-keys)
- [What each platform supports](#what-each-platform-supports)
- [Errors and retries](#errors-and-retries) · [Tokens](#tokens) · [Status](#status)

## Artifacts

Group `io.github.astroryan`, one version for all six.

| Artifact | Depend on it when |
| - | - |
| `commerce-sdk-shopify` | you call Shopify |
| `commerce-sdk-shopline-global` | you call SHOPLINE global |
| `commerce-sdk-shopline-asia` | you call SHOPLINE Asia |
| `commerce-sdk-cafe24` | you call Cafe24 |
| `commerce-sdk-spring-boot-starter` | your application is a Spring Boot application: auto-configuration and a webhook endpoint for the platform modules you added |
| `commerce-sdk-core` | never directly: every artifact above brings it. It holds the unified API and the shared runtime, and has no Spring dependency |

Add one platform module per platform you use, and the starter if you use Spring Boot. A platform module
never depends on another one.

```groovy
dependencies {
    implementation 'io.github.astroryan:commerce-sdk-shopify:2.0.0'
    implementation 'io.github.astroryan:commerce-sdk-cafe24:2.0.0'
    // Spring Boot only:
    implementation 'io.github.astroryan:commerce-sdk-spring-boot-starter:2.0.0'
}
```

```xml
<dependency>
    <groupId>io.github.astroryan</groupId>
    <artifactId>commerce-sdk-shopify</artifactId>
    <version>2.0.0</version>
</dependency>
```

## Requirements

- **Java 17** or later.
- **Spring Boot 3.4 or later, only for the starter** (built and tested with 3.5.16; the webhook endpoint
  needs Spring MVC). The platform modules and the core use no Spring.
- The API is reactive ([Reactor](https://projectreactor.io/)): operations return `Mono` or `Flux`. In
  blocking code call `.block()`.

## Quick start

Without Spring, an application builds one `CommerceRuntime`, one entry object per platform, and a
`Commerce` over the platforms it wants behind the unified API:

```java
CommerceRuntime runtime = CommerceRuntime.builder()
        .tokenStore(new InMemoryTokenStore())      // development only: see "Tokens"
        .build();                                  // one per application: HTTP client, JSON mapper, token store

Shopify shopify = Shopify.create(ShopifyApp.builder()
        .clientId(System.getenv("SHOPIFY_CLIENT_ID"))
        .clientSecret(System.getenv("SHOPIFY_CLIENT_SECRET"))
        .build(), runtime);
Cafe24 cafe24 = Cafe24.create(Cafe24App.builder()
        .clientId(System.getenv("CAFE24_CLIENT_ID"))
        .clientSecret(System.getenv("CAFE24_CLIENT_SECRET"))
        .build(), runtime);

// the unified API over every platform the application uses
Commerce commerce = Commerce.of(shopify.adapter(), cafe24.adapter());
CommerceClient client = commerce.client(StoreRef.of(Platform.CAFE24, "acmemall"));
```

One app serves many stores. A store is never configuration: every call names its store with a
`StoreRef`, and the store's token is looked up in the runtime's token store, where the platform's
authorization flow saved it. Code written against `CommerceClient` does not know its platform:

```java
/** The same code for a store of any platform. */
Flux<Order> ordersSince(CommerceClient client, Instant since) {
    return client.orders().listAll(OrderQuery.builder().createdAfter(since).pageSize(50).build());
}

/** One page at a time: the cursor of a page is the platform's own continuation value. */
Mono<Page<Order>> nextPage(CommerceClient client, OrderQuery query, Page<Order> page) {
    return client.orders().list(query.withCursor(page.nextCursor()));
}
```

Rules of the unified API, on every platform (the Javadoc of `CommerceClient` has all of them):

- `get` of one resource completes empty when it does not exist; identifiers are the platform's own.
- An extension of another platform is ignored, so one request can be sent to any platform. A missing
  extension field that the platform requires fails before anything is sent.
- Nothing moves money and nothing writes to a customer unless the request asks: `refund` and
  `notifyCustomer` that are not set mean "no".
- An operation a platform lacks fails with `UnsupportedCapabilityException` and sends nothing; the table
  [below](#what-each-platform-supports) and `client.capabilities()` tell beforehand.

The four sections that follow show the same steps per platform without Spring. With Spring Boot the
setup is configuration instead ([With Spring Boot](#with-spring-boot)); everything else is the same code.

## Shopify

A store is its shop domain. The native API is the Admin GraphQL API and the Storefront API of version
2026-10, generated from their schemas, and the REST Admin API as an untyped client.

**Set up**

```java
Shopify shopify = Shopify.create(ShopifyApp.builder()
        .clientId(System.getenv("SHOPIFY_CLIENT_ID"))
        .clientSecret(System.getenv("SHOPIFY_CLIENT_SECRET"))
        .scopes("read_products", "write_products", "read_orders")
        .redirectUri(URI.create("https://app.example/shopify/callback"))
        .build(), runtime);
StoreRef store = StoreRef.of(Platform.SHOPIFY, "acme.myshopify.com");   // the shop domain
```

**Authenticate**

```java
/** Step 1: send the merchant to this address. Keep the state in the merchant's session. */
URI install(Shopify shopify, StoreRef store, String state) {
    return shopify.auth().authorizationUrl(store, state);
}

/** Step 2: Shopify calls the redirect URI. The callback is verified, the code exchanged, the token saved. */
Mono<StoreToken> callback(Shopify shopify, StoreRef store, Map<String, String> queryParameters, String state) {
    return shopify.auth().complete(store, queryParameters, state);
}

/** Instead of the flow, for a custom app whose token was made in the Shopify admin. */
Mono<Void> customApp(StoreRef store, String adminApiAccessToken) {
    return runtime.tokenStore().save(store, StoreToken.nonExpiring(adminApiAccessToken));
}
```

The flow asks for an expiring offline token and the SDK refreshes it by itself. `shopify.auth()` also has
token exchange for embedded apps (`exchangeSessionToken`) and the client credentials grant.

**A unified call**

```java
Mono<Order> order(Shopify shopify, StoreRef store, String orderId) {
    CommerceClient client = Commerce.of(shopify.adapter()).client(store);
    return client.orders().get(orderId);          // "gid://shopify/Order/450789469"; empty when there is none
}
```

**A call with a platform extension**

```java
Mono<Product> create(CommerceClient client) {
    return client.products().create(CreateProduct.builder()
            .title("Linen shirt")
            .variant(CreateVariant.builder().sku("LS-01").price(Money.of("39.00", "USD")).build())
            .extension(ShopifyProduct.builder().productType("Shirts").seoTitle("Washed linen shirt").build())
            .build());
}

String productType(Product product) {
    return product.extension(ShopifyProduct.class).map(ShopifyProduct::productType).orElse(null);
}
```

**A native GraphQL call**

```java
Mono<Shop> shop(Shopify shopify, StoreRef store) {
    // one static factory per root field of the Admin API 2026-10; the selection is typed
    return shopify.admin(store).execute(AdminQueries.shop().select(shop -> shop.name().currencyCode()));
}
```

`AdminQueries` and `AdminMutations` are in `io.github.astroryan.commerce.shopify.admin.v2026_10`;
`shopify.storefront(store, access)` is the same for the Storefront API.

**A native REST call**

```java
Mono<JsonNode> restOrder(Shopify shopify, StoreRef store) {
    // the REST Admin API has no published schema: a path after the API version, and JSON
    return shopify.rest(store).get("/orders/450789469.json", JsonNode.class);
}
```

**Receive a webhook**

```java
/** @return the HTTP status to answer with */
int receive(Shopify shopify, byte[] body, Map<String, List<String>> headers, Map<String, String> query) {
    VerifiedWebhook webhook;
    try {
        webhook = shopify.webhookVerifier().verify(new WebhookRequest(body, headers, query));   // the bytes as they arrived
    } catch (WebhookVerificationException e) {
        return 401;
    }
    if (webhook.unifiedTopic() == WebhookTopic.ORDER_CREATED) {
        enqueue(webhook.store(), webhook.deliveryId(), webhook.json());   // answer fast; work later
    }
    return 200;
}
```

## SHOPLINE global

For stores at `*.myshopline.com`; a store is its handle. The native API is the Admin REST API
(v20260901, 446 operations) and the Storefront GraphQL API, both generated, and the Admin GraphQL API as
a raw client because SHOPLINE publishes no schema for it.

**Set up**

```java
ShoplineGlobal shoplineGlobal = ShoplineGlobal.create(ShoplineGlobalApp.builder()
        .appKey(System.getenv("SHOPLINE_GLOBAL_APP_KEY"))
        .appSecret(System.getenv("SHOPLINE_GLOBAL_APP_SECRET"))
        .scopes("read_products", "write_products", "read_orders")
        .redirectUri("https://app.example/shopline/callback")
        .build(), runtime);
StoreRef store = StoreRef.of(Platform.SHOPLINE_GLOBAL, "acme");   // the handle of acme.myshopline.com
```

**Authenticate**

```java
/** Step 1: SHOPLINE opens the app URL. The request is verified; then send the merchant to the returned address. */
URI install(ShoplineGlobal shoplineGlobal, Map<String, String> queryParameters, String state) {
    StoreRef store = shoplineGlobal.auth().verifyInstallRequest(queryParameters);
    return shoplineGlobal.auth().authorizationUrl(store, state);
}

/** Step 2: SHOPLINE calls the redirect URI. The callback is verified, the code exchanged, the token saved. */
Mono<StoreToken> callback(ShoplineGlobal shoplineGlobal, StoreRef store, Map<String, String> queryParameters, String state) {
    return shoplineGlobal.auth().complete(store, queryParameters, state);
}
```

**A unified call**

```java
Mono<Page<Product>> products(ShoplineGlobal shoplineGlobal, StoreRef store) {
    CommerceClient client = Commerce.of(shoplineGlobal.adapter()).client(store);
    return client.products().list(ProductQuery.builder().pageSize(50).build());
}
```

**A call with a platform extension**

```java
Mono<Product> create(CommerceClient client) {
    return client.products().create(CreateProduct.builder()
            .title("Linen shirt")
            .variant(CreateVariant.builder().sku("LS-01").price(Money.of("39.00", "USD")).build())
            .extension(ShoplineGlobalProduct.builder().subtitle("Washed linen").spu("LS").build())
            .build());
}
```

**A native REST call**

```java
Mono<GetProductsResponse> nativeProducts(ShoplineGlobal shoplineGlobal, StoreRef store) {
    // the generated Admin REST client: 446 operations of v20260901, grouped as the reference groups them
    return shoplineGlobal.admin(store).product()
            .getProducts(GetProductsRequest.builder().status("active").limit("50").build());
}
```

**A native GraphQL call**

```java
Mono<Shop> storefrontShop(ShoplineGlobal shoplineGlobal, StoreRef store, String storefrontAccessToken) {
    // the Storefront API is generated from its schema
    return shoplineGlobal.storefront(store, storefrontAccessToken)
            .execute(StorefrontQueries.shop().select(shop -> shop.id().name()));
}

Mono<JsonNode> adminGraphQl(ShoplineGlobal shoplineGlobal, StoreRef store) {
    // the Admin GraphQL API publishes no schema: a document and variables, read as JSON
    return shoplineGlobal.adminGraphQl(store).raw("query { shop { id name } }", Map.of());
}
```

**Receive a webhook**

```java
/** @return the HTTP status to answer with */
int receive(ShoplineGlobal shoplineGlobal, byte[] body, Map<String, List<String>> headers, Map<String, String> query) {
    try {
        VerifiedWebhook webhook = shoplineGlobal.webhookVerifier().verify(new WebhookRequest(body, headers, query));
        enqueue(webhook.store(), webhook.topic(), webhook.json());   // topic(): SHOPLINE's own name of the event
        return 200;
    } catch (WebhookVerificationException e) {
        return 401;
    }
}
```

## SHOPLINE Asia

For stores at `*.shoplineapp.com`; a store is its merchant ID. The platform has a REST API only (the
Open API, generated here from a specification assembled from its reference); there is no GraphQL API.

**Set up**

```java
ShoplineAsia shoplineAsia = ShoplineAsia.create(ShoplineAsiaApp
        .builder("my-handle")                                    // the User-Agent the platform requires
        .clientId(System.getenv("SHOPLINE_ASIA_CLIENT_ID"))      // the three app values: not needed
        .clientSecret(System.getenv("SHOPLINE_ASIA_CLIENT_SECRET"))   // for an integration by staff token
        .applicationId(System.getenv("SHOPLINE_ASIA_APPLICATION_ID"))
        .scopes("products", "orders", "customers")
        .redirectUri("https://app.example/shopline-asia/callback")
        .build(), runtime);
StoreRef store = StoreRef.of(Platform.SHOPLINE_ASIA, "5d3594c276e7ec003b7021bf");   // the merchant ID
```

**Authenticate**

```java
/** An app, step 1: send the merchant to this address. Keep the state in the merchant's session. */
URI install(ShoplineAsia shoplineAsia, String state) {
    return shoplineAsia.auth().authorizationUrl(state);
}

/** An app, step 2: the callback. The code is exchanged and the token saved; the answer names the merchant. */
Mono<StoreRef> callback(ShoplineAsia shoplineAsia, Map<String, String> queryParameters, String state) {
    return shoplineAsia.auth().complete(queryParameters, state);
}

/** Instead of an app: the access token a merchant made in the admin for their own store. */
Mono<Void> staffToken(StoreRef store, String accessToken) {
    return runtime.tokenStore().save(store, StoreToken.nonExpiring(accessToken));
}
```

**A unified call**

```java
Mono<StoreInfo> storeInfo(ShoplineAsia shoplineAsia, StoreRef store) {
    CommerceClient client = Commerce.of(shoplineAsia.adapter()).client(store);
    return client.storeInfo().get();
}
```

**A call with a platform extension**

```java
Mono<Customer> create(CommerceClient client) {
    return client.customers().create(CreateCustomer.builder()
            .fullName("Mei Lin")
            .email("mei@example.com")
            .extension(ShoplineAsiaCustomer.builder().memo("met at the fair").sendWelcome(true).build())
            .build());
}
```

**A native REST call**

```java
Mono<GetOrdersResponse> nativeOrders(ShoplineAsia shoplineAsia, StoreRef store) {
    // the generated client of the Open API (REST; the platform has no GraphQL API)
    return shoplineAsia.openApi(store).orders().getOrders(GetOrdersRequest.builder().perPage(50).build());
}
```

**Receive a webhook**

```java
/** @return the body to answer 200 with, or null to answer 401 */
byte[] receive(ShoplineAsia shoplineAsia, byte[] body, Map<String, List<String>> headers, Map<String, String> query) {
    VerifiedWebhook webhook;
    try {
        webhook = shoplineAsia.webhookVerifier().verify(new WebhookRequest(body, headers, query));   // ?sign= is in the query
    } catch (WebhookVerificationException e) {
        return null;
    }
    if (webhook.replyBody().isPresent()) {
        return webhook.replyBody().get();     // the subscription handshake: answer with these bytes as text/plain
    }
    enqueue(webhook.store(), webhook.topic(), webhook.json());
    return new byte[0];
}
```

## Cafe24

A store is its mall ID. The platform has REST APIs only (Admin, Front and Customer of version
2026-09-01, generated here from specifications assembled from its reference); there is no GraphQL API.

**Set up**

```java
Cafe24 cafe24 = Cafe24.create(Cafe24App.builder()
        .clientId(System.getenv("CAFE24_CLIENT_ID"))
        .clientSecret(System.getenv("CAFE24_CLIENT_SECRET"))
        .scopes("read_product", "write_product", "read_order")     // without the "mall." prefix
        .redirectUri("https://app.example/cafe24/callback")
        .webhookKey(System.getenv("CAFE24_WEBHOOK_KEY"))           // without it every webhook is refused
        .build(), runtime);
StoreRef store = StoreRef.of(Platform.CAFE24, "acmemall");         // the mall ID
```

**Authenticate**

```java
/** Step 1: Cafe24 opens the app from the mall admin. The request is verified; then send the operator on. */
URI launch(Cafe24 cafe24, Map<String, String> queryParameters, String state) {
    StoreRef store = cafe24.auth().verifyAppLaunch(queryParameters);
    return cafe24.auth().authorizationUrl(store, state);
}

/** Step 2: Cafe24 calls the redirect URI. The code is exchanged and the token pair saved. */
Mono<StoreToken> callback(Cafe24 cafe24, StoreRef store, Map<String, String> queryParameters, String state) {
    return cafe24.auth().complete(store, queryParameters, state);
}
```

A Cafe24 access token lives two hours and its refresh token is replaced with every refresh; the SDK
refreshes by itself. A refresh token dies after two weeks without use: an application that must keep an
idle mall calls `cafe24.tokens().refreshNow(store)` from its own scheduler.

**A unified call**

```java
Mono<Page<Product>> products(Cafe24 cafe24, StoreRef store) {
    CommerceClient client = Commerce.of(cafe24.adapter()).client(store);
    return client.products().list(ProductQuery.builder().pageSize(50).build());
}
```

**A call with a platform extension**

```java
Mono<Product> create(CommerceClient client) {
    return client.products().create(CreateProduct.builder()
            .title("Linen shirt")
            .variant(CreateVariant.builder().sku("LS-01").price(Money.of("39000", "KRW")).build())
            // Cafe24 requires a supply price: without this extension the call fails before any request
            .extension(Cafe24Product.builder().supplyPrice(new BigDecimal("21000")).taxType("A").build())
            .scope(new Cafe24Shop(2))            // optional: another shop of a multi-shop mall
            .build());
}
```

**A native REST call**

```java
Mono<GetOrdersResponse> nativeOrders(Cafe24 cafe24, StoreRef store) {
    // the generated Admin API client (REST; Cafe24 has no GraphQL API): 533 operations of version 2026-09-01
    return cafe24.admin(store).orderOrders().getOrders(GetOrdersRequest.builder()
            .startDate("2026-12-01").endDate("2026-12-09").embed("items,receivers").limit(100).build());
}
```

**Receive a webhook**

```java
/** @return the HTTP status to answer with */
int receive(Cafe24 cafe24, byte[] body, Map<String, List<String>> headers, Map<String, String> query) {
    VerifiedWebhook webhook;
    try {
        webhook = cafe24.webhookVerifier().verify(new WebhookRequest(body, headers, query));
    } catch (WebhookVerificationException e) {
        return 401;
    }
    // SHARED_KEY: the sender knew the app's webhook key, but Cafe24 signs nothing, so the body proves
    // nothing. Treat it as a hint and read the resource through the API before acting on it.
    if (webhook.assurance() == WebhookAssurance.SHARED_KEY) {
        enqueueRefresh(webhook.store(), webhook.topic());
    }
    return 200;
}
```

Cafe24 has no API to subscribe to webhooks: the events and the address are set in the Developer Center.

## With Spring Boot

Add the starter and the platform modules. A platform is active when its module is on the classpath and
its credentials are configured:

```yaml
commerce:
  webhook:
    enabled: true                       # POST /webhooks/{shopify|shopline-global|shopline-asia|cafe24}
  shopify:
    client-id: ${SHOPIFY_CLIENT_ID}
    client-secret: ${SHOPIFY_CLIENT_SECRET}
    scopes: read_products,write_products,read_orders
    redirect-uri: https://app.example/shopify/callback
  shopline-global:
    app-key: ${SHOPLINE_GLOBAL_APP_KEY}
    app-secret: ${SHOPLINE_GLOBAL_APP_SECRET}
  shopline-asia:
    user-agent: my-handle
    client-id: ${SHOPLINE_ASIA_CLIENT_ID}
    client-secret: ${SHOPLINE_ASIA_CLIENT_SECRET}
    application-id: ${SHOPLINE_ASIA_APPLICATION_ID}
  cafe24:
    client-id: ${CAFE24_CLIENT_ID}
    client-secret: ${CAFE24_CLIENT_SECRET}
    webhook-key: ${CAFE24_WEBHOOK_KEY}
```

The starter then provides one `CommerceRuntime`, the entry object of each active platform, and a
`Commerce` over all of them. Authentication, unified calls, extensions and native calls are the code of
the platform sections above, on injected beans:

```java
@Service
static class OrderSync {

    private final Commerce commerce;      // the unified API over every active platform
    private final Shopify shopify;        // the platform's own entry: native clients, auth(), webhookVerifier()

    OrderSync(Commerce commerce, Shopify shopify) {
        this.commerce = commerce;
        this.shopify = shopify;
    }

    Flux<Order> ordersSince(StoreRef store, Instant since) {
        return commerce.client(store).orders().listAll(OrderQuery.builder().createdAfter(since).build());
    }

    URI install(String shopDomain, String state) {
        return shopify.auth().authorizationUrl(StoreRef.of(Platform.SHOPIFY, shopDomain), state);
    }

    Mono<StoreToken> callback(String shopDomain, Map<String, String> queryParameters, String state) {
        return shopify.auth().complete(StoreRef.of(Platform.SHOPIFY, shopDomain), queryParameters, state);
    }
}
```

```java
@Service
static class Platforms {

    Platforms(Shopify shopify, ShoplineGlobal shoplineGlobal, ShoplineAsia shoplineAsia, Cafe24 cafe24) {
        // each is a bean when its module is on the classpath and its keys are set;
        // inject only the ones the application configures
    }
}
```

**Receive webhooks.** With `commerce.webhook.enabled=true` in a Spring MVC application, register
`https://<host>/webhooks/<platform key>` at each platform. The endpoint verifies every delivery with the
platform's verifier, answers 401 to one that fails and answers SHOPLINE Asia's subscription handshake
itself, and gives the verified deliveries to every `WebhookHandler` bean:

```java
@Configuration
static class Webhooks {

    @Bean
    WebhookHandler orders(DeliveryQueue queue) {
        return webhook -> {
            // every verified delivery of every platform arrives here, on the request thread
            if (webhook.unifiedTopic() == WebhookTopic.ORDER_CREATED && webhook.assurance() == WebhookAssurance.SIGNED_BODY) {
                queue.add(webhook.store(), webhook.deliveryId(), webhook.body());
            }
        };
    }
}
```

The platform waits for the answer and delivers again when the handler throws: store or queue the
delivery, return, and de-duplicate by `deliveryId()`. `assurance()` says how a delivery was
authenticated: `SIGNED_BODY` (Shopify, both SHOPLINE platforms), `SHARED_KEY` (Cafe24: the body is not
protected) or `UNSIGNED`.

## Configuration keys

All keys are under `commerce`. No store, shop or mall is ever a key.

| Key | Meaning |
| - | - |
| `commerce.shopify.client-id`, `commerce.shopify.client-secret` | Required for Shopify. Also `scopes`, `redirect-uri`, `client-credentials`, `webhook-secret` |
| `commerce.shopline-global.app-key`, `commerce.shopline-global.app-secret` | Required for SHOPLINE global. Also `scopes`, `redirect-uri` |
| `commerce.shopline-asia.user-agent` | Required for SHOPLINE Asia. An app adds `client-id`, `client-secret`, `application-id`; also `scopes`, `redirect-uri`, `time-zone`, `unsigned-webhook-merchant-id` |
| `commerce.cafe24.client-id`, `commerce.cafe24.client-secret` | Required for Cafe24. Also `scopes`, `redirect-uri`, `webhook-key` (without it every webhook is refused), `front-api-key`, `orders-since` |
| `commerce.<platform>.enabled` | `false` switches a platform off whatever else is set; `true` makes a missing required key stop the start |
| `commerce.webhook.enabled` | `true` registers the webhook endpoint. Default `false` |
| `commerce.webhook.max-body-size` | The longest webhook body that is read. Default `5MB` |
| `commerce.http.max-response-size` | The longest response body the SDK reads from a platform. Default `64MB` |

A partial configuration (one of two required keys) stops the application at start-up with a message that
names the missing key. The full reference, with every key, the beans, the answers of the webhook endpoint
and what each platform's webhook verification proves, is
[spring-boot-starter/README.md](spring-boot-starter/README.md).

## What each platform supports

The unified API has 29 operations. `yes`: supported. `limited`: supported with a restriction that
`client.capabilities().describe(capability).note()` states. `needs …`: supported, and the request must
carry that extension. `no`: the call fails with `UnsupportedCapabilityException` before anything is sent.

| Capability | Shopify | SHOPLINE global | SHOPLINE Asia | Cafe24 |
| - | - | - | - | - |
| `PRODUCT_GET` | limited | yes | yes | yes |
| `PRODUCT_LIST` | limited | yes | yes | yes |
| `PRODUCT_CREATE` | limited | limited | limited | needs `Cafe24Product` |
| `PRODUCT_UPDATE` | yes | yes | yes | yes |
| `PRODUCT_DELETE` | yes | yes | yes | yes |
| `VARIANT_LIST` | yes | limited | limited | yes |
| `VARIANT_GET` | yes | limited | limited | yes |
| `VARIANT_CREATE` | limited | yes | limited | no |
| `VARIANT_UPDATE` | limited | yes | limited | yes |
| `VARIANT_DELETE` | yes | yes | yes | yes |
| `INVENTORY_GET` | limited | yes | limited | limited |
| `INVENTORY_SET` | limited | limited | limited | limited |
| `INVENTORY_ADJUST` | limited | limited | limited | limited |
| `LOCATION_LIST` | yes | yes | yes | no |
| `ORDER_GET` | limited | limited | yes | yes |
| `ORDER_LIST` | limited | limited | yes | limited |
| `ORDER_CANCEL` | limited | limited | limited | limited |
| `FULFILLMENT_LIST` | limited | yes | limited | yes |
| `FULFILLMENT_CREATE` | limited | limited | limited | needs `Cafe24Fulfillment` |
| `FULFILLMENT_UPDATE_TRACKING` | yes | limited | limited | needs `Cafe24Fulfillment` |
| `CUSTOMER_GET` | yes | yes | yes | limited |
| `CUSTOMER_LIST` | limited | yes | yes | limited |
| `CUSTOMER_CREATE` | limited | limited | limited | no |
| `CUSTOMER_UPDATE` | limited | limited | limited | no |
| `CUSTOMER_DELETE` | yes | yes | yes | yes |
| `WEBHOOK_LIST` | yes | yes | limited | no |
| `WEBHOOK_SUBSCRIBE` | yes | yes | limited | no |
| `WEBHOOK_UNSUBSCRIBE` | yes | yes | yes | no |
| `STORE_GET` | yes | yes | limited | yes |

The limits that matter most when one code path serves several platforms:

- **Prices are in the store's currency**; another currency is refused before the write.
- **Product with variants**: SHOPLINE Asia and Cafe24 create a product with one variant only.
- **Inventory**: Shopify and SHOPLINE global need a `locationId`; SHOPLINE Asia and Cafe24 have one
  level per variant and refuse a `locationId`.
- **Order lists**: Shopify shows the last 60 days without the scope `read_all_orders`; Cafe24 cannot
  filter by status or update time and walks date windows; SHOPLINE global cannot filter closed orders.
- **Fulfillment**: SHOPLINE Asia ships the whole order only; Cafe24 needs the shipping company code.
- A filter the platform cannot apply on its server fails as unsupported and names the filter. The SDK
  never filters on the client and never ignores a filter.

Ask at run time instead of branching on the platform:

```java
if (client.capabilities().supports(Capability.WEBHOOK_SUBSCRIBE)) {
    client.webhooks().subscribe(WebhookTopic.ORDER_CREATED, URI.create("https://app.example/webhooks/shopify")).block();
}
CapabilitySupport create = client.capabilities().describe(Capability.PRODUCT_CREATE);
create.note();                 // the limit, in words; null for an operation without one
create.requiredExtension();    // Cafe24: Optional[Cafe24Product.class]
```

## Errors and retries

Every failure of a call is a `CommerceException` with a `kind()`, the same on all platforms, and the
platform's own details (`httpStatus()`, `platformCode()`, `requestId()`, `fieldErrors()`).

| Kind | Meaning | What to do |
| - | - | - |
| `VALIDATION` (`ValidationException`) | The request is wrong, or holds a value this platform cannot take. `fieldErrors()` names the fields | Change the request |
| `UNSUPPORTED` (`UnsupportedCapabilityException`) | The platform lacks the operation or cannot apply the filter. Nothing was sent | Use the native client, or another operation |
| `NOT_FOUND`, `CONFLICT`, `PERMISSION` | As the names say; `PERMISSION` is usually a missing scope | — |
| `AUTHENTICATION` | The platform rejected the credentials, or a callback or signature did not verify | — |
| `REAUTHORIZATION_REQUIRED` (`ReauthorizationRequiredException`) | The store's grant is gone: revoked, expired, or the refresh was refused | The merchant must authorize the app again |
| `TOKEN_NOT_SAVED` | The platform issued a new token and your `TokenStore` failed to save it | Repair the store; the old token may be dead |
| `RATE_LIMITED` (`RateLimitedException`) | Throttled, and the SDK's own resends did not get through. `retryAfter()` is the platform's wait | Try again after that wait |
| `STORE_UNAVAILABLE` | The store is locked or unpaid (HTTP 402, 423) | — |
| `SERVER` | The platform answered with 5xx | For a write: see below |
| `TRANSPORT` | No response: the connection failed or timed out, or the answer was a redirect (never followed) | For a write: see below |
| `PARTIAL_WRITE` | An operation that is several writes on the platform did some. `resourceId()` is what was written | Read that resource; do not call again blindly |

**The retry rule**, the same for every platform, applied by the SDK and nowhere else:

- A **throttled** request (HTTP 429, or the platform's throttle code) was not processed. It is sent
  again, reads and writes alike, up to three times, after the wait the platform names or after 1, 2 and
  4 seconds. When the platform asks for more than 30 seconds the call fails with `RateLimitedException`.
- After an **HTTP 5xx or a dropped connection** the outcome is unknown. Only a call that is safe to
  repeat is sent again: a read, or on Shopify a mutation that carries an idempotency key. No other write
  is ever sent twice.
- After a **timeout** or a connection that could not be made, nothing is sent again.
- An HTTP 401 causes one token refresh and one more send.

> **`TRANSPORT` or `SERVER` after a write is no proof that the write did not arrive.** The connection can
> fail after the platform processed the request. Before sending the write again, look the resource up by
> its ID or by a reference of your own (a handle, an order name), and send again only when it is not there.

```java
Order cancel(CommerceClient client, String orderId) {
    try {
        return client.orders().cancel(orderId, CancelOrder.builder().reason("customer").build()).block();
    } catch (ValidationException e) {
        // a field the platform does not take, or refuses: nothing to send again as it is
        throw new IllegalArgumentException("Rejected: " + e.fieldErrors(), e);
    } catch (RateLimitedException e) {
        // the SDK already waited and sent again; the platform asks for a longer wait than it takes itself
        Duration wait = e.retryAfter();
        throw new IllegalStateException("Try again in " + wait, e);
    } catch (CommerceException e) {
        if (e.kind() == ErrorKind.TRANSPORT || e.kind() == ErrorKind.SERVER) {
            // unknown outcome: the cancellation may have arrived. Read the order before sending it again
            return client.orders().get(orderId).block();
        }
        throw e;
    }
}
```

A `CommerceListener` (a bean with the starter, `CommerceRuntime.builder().listener(..)` without) hears
every call, retry, token refresh and ignored extension: the one hook for metrics and logs.

## Tokens

The SDK keeps each store's token in a `TokenStore` (`io.github.astroryan.commerce.auth`), saves what an
authorization flow returns, and refreshes expiring tokens by itself, one refresh at a time per store.

> **`InMemoryTokenStore`, the default, is not for production.** It loses every token when the process
> ends, so every merchant must authorize again; and with more than one instance, two instances refresh
> the same token, the platform revokes the pair of the one that lost (Cafe24, Shopify and SHOPLINE Asia
> replace the refresh token with every refresh), and the merchant must authorize again.

A production application implements `TokenStore` over storage that all its instances share:

```java
CommerceRuntime runtime(TokenStore sharedStore) {     // your implementation over a database all instances share
    return CommerceRuntime.builder().tokenStore(sharedStore).build();
}
```

```java
@Configuration
static class Tokens {

    @Bean
    TokenStore tokenStore(MyJdbcTokenStore store) {     // replaces the in-memory store of the starter
        return store;
    }
}
```

The contract in brief (the Javadoc of `TokenStore` and
[spring-boot-starter/README.md](spring-boot-starter/README.md#7-a-shared-tokenstore) have all of it, with a
sketch over JDBC):

- `load`, `save`, `delete` by the pair (platform key, store ID). All five fields of a `StoreToken` are kept.
  Encrypt tokens at rest.
- `refreshExclusively(store, seen, refresher)` is what protects the grant: take a lock that every instance
  honours, read the token again, call `refresher` only when it is still the one the caller saw, and save
  the result durably before the lock is released. Once the platform has answered, the old refresh token
  is dead, so a result that is lost is a lost grant.
- `deleteIfUnchanged` and `updateAtomically` are atomic per store. `updateAtomically` also keeps a small
  mark per store that outlives the token (the time of the last credential event and the digest of a
  revoked token); it is how SHOPLINE Asia's installation events, which arrive in any order, are applied
  in order.

## Status

**2.0.0 has not yet been verified against live stores.** Every test of this release runs against mock
servers, fixtures written from the platforms' documentation, and the stored schemas. No request of this
SDK has reached a real store of any of the four platforms.

What that means for you:

- What the documentation of a platform leaves open or states wrongly is not found yet: authorization
  and request signatures, webhook signatures, token refresh, rate-limit headers, and the mapping of
  fields and statuses may differ from what the platform really does.
- The specifications of SHOPLINE Asia and Cafe24 were assembled from the platforms' reference pages,
  and SHOPLINE global's from a file the platform does not document; a native operation can differ from
  the platform where its reference does.
- Try your flows in a development store or a test mall before production, and do not point a write at a
  production store first.
- A check against real stores of all four platforms is planned; its results will be in the changelog
  of the release that follows it.

Also not in 2.0.0: stock per warehouse on SHOPLINE Asia through the unified API, and streaming or
multipart request bodies in the transport (an operation that uploads a file is not generated).

## Building from source

```bash
./gradlew build integrationTest      # compiles, generates the native clients, runs every test on mock servers
```

A JDK 17 or later is all that is needed. [TEST_SETUP.md](TEST_SETUP.md) describes the tests,
[PUBLISHING.md](PUBLISHING.md) the release, [CHANGELOG.md](CHANGELOG.md) what changed.

## License

MIT: see [LICENSE](LICENSE).
