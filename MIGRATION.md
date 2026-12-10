# Migrating from 1.x to commerce-sdk 2.0

Version 1.x was a Shopify-only SDK, `io.github.astroryan:shopify-spring-sdk` (last release 1.2.2), in the
package `com.shopify.sdk`. Version 2.0 is a new SDK for four platforms under new coordinates and a new
package. **There is no drop-in upgrade**: every public class, every configuration key and several behaviours
changed. This guide maps what 1.x had to what replaces it.

The mapping was built from the 1.x sources (the last 1.x state of this repository) and from the record of
what became of each 1.x test. Like the rest of 2.0.0, it has not been verified against a live store.

- [Coordinates](#coordinates) · [Packages](#packages) · [Configuration keys](#configuration-keys)
- [Entry points](#entry-points) · [Behaviour changes](#behaviour-changes) · [No replacement](#what-has-no-replacement)
- [A migration in steps](#a-migration-in-steps)

## Coordinates

| | 1.x | 2.0 |
| - | - | - |
| Artifact | `io.github.astroryan:shopify-spring-sdk:1.2.2`, one jar | `io.github.astroryan:commerce-sdk-shopify:2.0.0`, and `io.github.astroryan:commerce-sdk-spring-boot-starter:2.0.0` for Spring Boot. Both bring `commerce-sdk-core` |
| Spring | Required: the jar was a Spring Boot starter | Only the starter needs Spring (Boot 3.4 or later). `commerce-sdk-shopify` alone works in any Java 17 application |
| Old artifact | — | `shopify-spring-sdk` stays on Maven Central at 1.x. It gets no 2.x and no relocation: the new artifacts do not replace it class for class |

**1.x has no token refresh.** Shopify rejects non-expiring offline tokens of public apps from 2027-04-01;
a public app must be on 2.x, which asks for expiring tokens and refreshes them, before that date.

## Packages

Root package `com.shopify.sdk` → `io.github.astroryan.commerce`.

| 1.x package | 2.0 |
| - | - |
| `com.shopify.sdk` (`ShopifyApi`) | `io.github.astroryan.commerce.shopify` (`Shopify`), `io.github.astroryan.commerce` (`Commerce`, `CommerceRuntime`, `StoreRef`) |
| `com.shopify.sdk.auth` | `io.github.astroryan.commerce.shopify.auth` |
| `com.shopify.sdk.session` | `io.github.astroryan.commerce.shopify.session` (unchanged classes) |
| `com.shopify.sdk.client`, `.client.graphql`, `.client.rest` | `io.github.astroryan.commerce.shopify.admin`, `.storefront`, `.rest`; the shared pipeline is `io.github.astroryan.commerce.http` |
| `com.shopify.sdk.model.**` (535 hand-written classes) | Generated from the 2026-10 schemas: `io.github.astroryan.commerce.shopify.admin.v2026_10`, `.storefront.v2026_10`. The unified model is `io.github.astroryan.commerce.model` |
| `com.shopify.sdk.service.**` (69 services) | Generated operations (`AdminQueries`, `AdminMutations`, `StorefrontQueries`, `StorefrontMutations`); for products, variants, inventory, orders, fulfillments, customers and webhook subscriptions also the unified API (`io.github.astroryan.commerce.api`) |
| `com.shopify.sdk.exception` | `io.github.astroryan.commerce.error` |
| `com.shopify.sdk.webhook` | `io.github.astroryan.commerce.webhook` (types), `io.github.astroryan.commerce.shopify.webhook` (verifier), `io.github.astroryan.commerce.starter.webhook` (endpoint, `WebhookHandler`) |
| `com.shopify.sdk.config` | `io.github.astroryan.commerce.starter.shopify` (properties, auto-configuration), `io.github.astroryan.commerce.json` (the mapper) |
| `com.shopify.sdk.retry`, `.ratelimit` | Built into the call pipeline (`RetryPolicy`, `Throttle` in `io.github.astroryan.commerce.http`); nothing to configure or call |
| `com.shopify.sdk.monitoring` | `io.github.astroryan.commerce.observe.CommerceListener` |

## Configuration keys

`shopify.*` → `commerce.shopify.*`. An application that still sets only `shopify.*` keys starts **without
any bean of the SDK**; the 2.0 starter logs one warning at start-up that names the old keys it found.

| 1.x key | 2.0 |
| - | - |
| `shopify.enabled` | `commerce.shopify.enabled` |
| `shopify.api-key` | `commerce.shopify.client-id` |
| `shopify.api-secret-key` | `commerce.shopify.client-secret` |
| `shopify.scopes` | `commerce.shopify.scopes` |
| `shopify.webhook-secret` | `commerce.shopify.webhook-secret` |
| `shopify.webhook.enabled` | `commerce.webhook.enabled`. The endpoint is registered by the auto-configuration; it need not be imported or scanned |
| `shopify.admin-api-access-token` | No key. A store's token is saved in the `TokenStore` (see [Token handling](#token-handling)) |
| `shopify.api-version` | No key. A release of the SDK speaks one API version: 2.0.0 speaks 2026-10 |
| `shopify.host-name`, `shopify.host-scheme`, `shopify.is-embedded-app`, `shopify.is-custom-store-app`, `shopify.user-agent-prefix`, `shopify.private-app-storefront-access-token`, `shopify.custom-shop-domains`, `shopify.logging.*`, `shopify.is-testing` | No counterpart |

New in 2.0: `commerce.shopify.redirect-uri`, `commerce.shopify.client-credentials`,
`commerce.webhook.max-body-size`, `commerce.http.max-response-size`.

## Entry points

In 1.x every service method took the shop domain and the access token. In 2.0 a call names the store with
a `StoreRef`, and the SDK takes the store's token from the `TokenStore`.

| 1.x | 2.0 |
| - | - |
| `ShopifyApi` (the facade over all services) | `Shopify` for the native API, `Commerce` / `CommerceClient` for the unified API. With the starter both are beans |
| `ProductService`, `OrderService`, `CustomerService`, `InventoryService`, `FulfillmentGraphQLService`, `WebhookSubscriptionService`, `ShopService`, `LocationGraphQLService` | The unified API: `client.products()`, `.variants()`, `.orders()`, `.customers()`, `.inventory()`, `.fulfillments()`, `.webhooks()`, `.storeInfo()`. Or the generated operation of the same name: `shopify.admin(store).execute(AdminMutations.productCreate()…)` |
| Every other GraphQL service (`CollectionService`, `MetafieldService`, `DiscountGraphQLService`, `BillingService`, `BulkOperationService`, the `Storefront…Service` classes, …) | The generated operation: `AdminQueries.<rootField>(..)` / `AdminMutations.<rootField>(..)` with `shopify.admin(store).execute(..)`; `StorefrontQueries` / `StorefrontMutations` with `shopify.storefront(store, access).execute(..)`. Every root field of the 2026-10 schemas has one |
| The REST services (`RestProductService`, `RestOrderService`, `DiscountService`, `DraftOrderService`, `GiftCardService`, `LocationService`, `ScriptTagService`, `FulfillmentService`) and their REST-shaped models | `shopify.rest(store)`: `get`, `post`, `put`, `delete`, `pages` with a path and JSON. There are no typed REST resources (Shopify publishes no schema for the REST Admin API) |
| `ShopifyGraphQLClient.query(shop, token, document, variables)` | `shopify.admin(store).raw(document, variables)` |
| `StorefrontGraphQLClient` | `shopify.storefront(store, ShopifyStorefrontAccess.publicToken(..))` |
| `ShopifyRestClient` / `RestClient` | `shopify.rest(store)` |
| `ShopifyOAuth` (`getAuthorizationUrl`, `exchangeCodeForToken`, `validateCallback`, `validateHmac`) | `shopify.auth()`: `authorizationUrl(store, state)`, `complete(store, callbackParameters, expectedState)` (verifies the callback, exchanges the code, saves the token), plus `exchangeSessionToken` and `clientCredentials` |
| `JwtTokenValidator`, `SessionManager`, `SessionStore`, `InMemorySessionStore` | The same classes in `io.github.astroryan.commerce.shopify.auth` and `.session` |
| `WebhookProcessor.processWebhook(bytes, headers)`, `WebhookEvent`, `WebhookEventType` | `shopify.webhookVerifier().verify(new WebhookRequest(body, headers, query))` → `VerifiedWebhook` (`topic()`, `unifiedTopic()`, `store()`, `json()`). With the starter: a `WebhookHandler` bean |
| `WebhookController` at `POST /webhooks/shopify` | The starter's endpoint `POST /webhooks/{platform key}`; the same address for Shopify. The `GET`, `/stats`, `/stats/reset` and `/health` endpoints are gone |
| `ShopifyApiException`, `ShopifyGraphQLException`, `ShopifyHttpException`, `ShopifyAuthException`, `ShopifyWebhookException`, `ShopifyConfigException` | One type, `CommerceException`, with `kind()` (`ErrorKind`) and subclasses `ValidationException`, `RateLimitedException`, `ReauthorizationRequiredException`, `UnsupportedCapabilityException`, `WebhookVerificationException`. The errors of `ShopifyGraphQLException.getErrors()` and the user errors of a mutation → `platformCode()` and `fieldErrors()` |
| `ApiVersion` | Gone: one version per release |
| `@ShopifyObjectMapper` and the bean `shopifyObjectMapper` | The bean `commerceObjectMapper` (`@Qualifier("commerceObjectMapper")`), or `runtime.mapper()` |

The README shows each of the 2.0 calls as compiled code: [Shopify](README.md#shopify),
[With Spring Boot](README.md#with-spring-boot).

## Behaviour changes

### Retry rule

1.2.2 sent every GraphQL operation again after an HTTP 5xx, mutations included, so a `productCreate`
answered with a 502 could create the product twice; and applications added their own `retryWhen` around
service calls.

2.0 has one rule, applied inside the SDK ([README, Errors and retries](README.md#errors-and-retries)):
a throttled request is always sent again; after a 5xx or a dropped connection only a read, or a mutation
with an idempotency key, is sent again; after a timeout nothing is. **Remove your own retries around SDK
calls**: a blind retry of a write is exactly what the rule prevents. A write that fails with kind
`TRANSPORT` or `SERVER` may have arrived: look the resource up before sending it again.

Rate limiting is also inside the pipeline now, per store and on by default (Shopify's cost bucket for
GraphQL, the leaky bucket for REST). `RateLimitService`, `RateLimiter` and `RetryService` have no successor
to call.

### Webhook verification

- 1.2.2 verified **no delivery** for an application configured through `shopify.*` properties when no
  webhook secret was set. 2.0 verifies every delivery, over the bytes as they arrived, in constant time,
  and gives an application's code only verified deliveries.
- The key is the app's client secret (`commerce.shopify.client-secret`). Webhooks created by hand in the
  Shopify admin are signed with a secret of their own: put it in `commerce.shopify.webhook-secret`, which
  then replaces the client secret for verification.
- The endpoint that processed deliveries without verification (`/webhooks/shopify/test`) is gone.
- Pass the body as bytes. A body that was parsed and written again does not verify.

### Token handling

- 1.x passed `(shop, accessToken)` into every call and read a single token from
  `shopify.admin-api-access-token`. 2.0 keeps tokens per store in a `TokenStore`: the authorization flow
  saves the token, and a custom app with a token from the Shopify admin saves it once itself:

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

- The authorization code flow now asks for an **expiring** offline token (one hour, with a refresh token
  that Shopify replaces on every refresh), and the SDK refreshes it. That makes the token store part of
  your production setup: the default in-memory store loses every token on restart and is not safe with
  more than one instance ([README, Tokens](README.md#tokens)).
- When a refresh is refused the call fails with `ReauthorizationRequiredException`: send the merchant
  through the flow again.

### ObjectMapper

- 1.2.2 published a `@Primary` `ObjectMapper`: the SDK's mapper became the application's. 2.0 does not
  touch the application's mapper. Its own is the bean `commerceObjectMapper`, which is not a default
  autowire candidate; `spring.jackson.*` applies to the application's mapper only.
- An application that relied on the SDK's settings for its own JSON (dates as ISO strings, unknown
  properties ignored) must configure its own mapper.
- An unknown enum value is no longer read as `null`: generated types have the constant `UNKNOWN_TO_SDK`,
  the unified model `UNKNOWN`.

### Other changes a 1.x user meets

- **A resource that does not exist**: 1.x ended with a `NullPointerException` from Reactor for
  `{"data":{"product":null}}`. In 2.0 `execute` and the unified `get` complete empty.
- **User errors of a mutation** fail the call (kind `VALIDATION`, `fieldErrors()`); they are always
  selected by the generated mutation.
- **Query cost**: a generated query whose estimated cost is above Shopify's limit of 1,000 points fails
  before it is sent; nested connections need an explicit page size.
- **API version** is 2026-10 and cannot be chosen.
- **Redirects are not followed** and a response body above 64 MB fails the call (`TRANSPORT`).
- **No scheduling** is enabled by the starter.

## What has no replacement

| 1.x | Why |
| - | - |
| Typed REST resources and the REST services | Shopify publishes no schema for the REST Admin API and calls it legacy. Use the GraphQL operation, or `shopify.rest(store)` with your own classes |
| The `@Deprecated` service methods and their fallbacks; `NavigationService.getMenuByHandle` | Removed. Use the generated operation of the current API |
| `ApiVersion` and choosing a version per call; the version-specific `collectionCreate` documents | One version per release |
| `MonitoringService`, `ApiMetrics`, the webhook statistics endpoints | A `CommerceListener` receives every call, retry and token event; export what you need from it |
| `ShopifyConfigFactory`, `ShopifyAuthContext`, `ConfigValidator`, the `shopify.*` keys without a counterpart (table above) | The app credentials are `ShopifyApp`; a store is a `StoreRef` |
| `BillingWebhookHandler`, `DefaultWebhookHandler`, per-topic handler registration | A `WebhookHandler` bean receives every verified delivery and decides by `topic()` |
| `AppProxyService` (`validateProxyRequest` and its helpers), `FileUploadService.uploadFile` (sending the file to a staged upload target) | Not in 2.0. The staged-upload mutations are generated; sending the bytes to the upload target, and checking the signature of an app proxy request, are the application's code |
| A compatibility layer with the 1.x class names | Not provided |

## A migration in steps

1. Replace the dependency (see [Coordinates](#coordinates)) and rename the configuration keys.
2. Decide where tokens live. Implement `TokenStore` over your database, or start with the in-memory store
   in development. Move every stored `(shop, token)` pair into it:
   `tokenStore.save(StoreRef.of(Platform.SHOPIFY, shopDomain), StoreToken.nonExpiring(token))`.
3. Replace service calls: unified API for the common domains, generated operations for the rest. Delete
   `(shop, accessToken)` parameters and your own retry and rate-limit code.
4. Replace exception handling with `CommerceException.kind()`.
5. Replace webhook code with a `WebhookHandler` bean (or the verifier without Spring) and check which
   secret signs your webhooks.
6. If your application used the SDK's `ObjectMapper` as its own, configure yours.
7. Run your flows against a development store before production: 2.0.0 itself has not been verified
   against live stores ([README, Status](README.md#status)).
