# 20 — Design: the multi-platform commerce SDK

Design only, written on 2026-12-09 on branch `feature/multi-commerce-sdk`. No code, build file or other document
was changed, nothing was committed, and Gradle was not run. It builds on the research reports `10` (Shopify),
`11` (SHOPLINE global), `12` (Cafe24), `13` (SHOPLINE Asia) and on `02-service-logic.md` and `05-review-fixes.md`.
Nothing in it was checked against a real store. Section 11 lists what this design assumes without proof.

## 0. Summary (one page)

**What is built.** One SDK for four platforms: Shopify, SHOPLINE global (`*.myshopline.com`), SHOPLINE Asia
(`*.shoplineapp.com`) and Cafe24. The two SHOPLINE platforms share only the brand name and are separate modules.

**Three layers.**

1. **Native client** per platform: the platform's whole API, generated from a schema file that is stored in this
   repository. A build never needs the network.
2. **Adapter** per platform: translates the unified API to native calls.
3. **Unified API**: one hand-designed model for products, variants, inventory, orders, fulfillments, customers,
   webhooks and store information. Anything else is reached through the native client.

**REST and GraphQL.** The unified API hides the style. The adapter uses the style that works for each operation.
The native layer exposes every style the platform offers and invents none:

| Platform | Styles the platform offers | Native layer in 2.0 | Adapter uses |
| - | - | - | - |
| Shopify | Admin GraphQL (main), Admin REST (legacy, no schema), Storefront GraphQL | Admin and Storefront GraphQL generated from introspection; REST as a generic untyped client | Admin GraphQL |
| SHOPLINE global | Admin REST (446 operations), Admin GraphQL (160, none for orders, no published schema), Storefront GraphQL | REST generated from OpenAPI; Storefront GraphQL generated; Admin GraphQL as a raw client until its schema can be introspected | Admin REST |
| SHOPLINE Asia | REST only (319 Open API + 15 Storefront operations) | REST generated from an OpenAPI file we assemble | REST |
| Cafe24 | REST only (Admin 533, Front 18, Customer 6) | REST generated from OpenAPI files we assemble | Admin REST |

**Decisions.**

| # | Decision |
| - | - |
| 1 | New coordinates `io.github.astroryan:commerce-sdk-*`, version `2.0.0`, root package `io.github.astroryan.commerce`. The old artifact `shopify-spring-sdk` stays at 1.x and gets no 2.x. |
| 2 | Six modules: `core`, `shopify`, `shopline-global`, `shopline-asia`, `cafe24`, `spring-boot-starter`. The core has no Spring dependency. |
| 3 | One style of API everywhere: Reactor (`Mono`, `Flux`), as today. |
| 4 | Expiring tokens and refresh are a core feature for all four platforms, behind one `TokenStore` that guarantees one refresh at a time per store. |
| 5 | Retry rule, the same for all platforms: a throttled request is always sent again; a request answered with 5xx is sent again only if it is a read or carries an idempotency key; a connection failure or timeout is not sent again. This is the rule of review finding 1, generalised. |
| 6 | One OpenAPI generation pipeline for three platforms (OpenAPI Generator with our own templates, after a normalising step). One GraphQL generator for Shopify and for SHOPLINE global's Storefront API, chosen by a one-day trial. |
| 7 | Platform-specific fields are typed extension objects, one class per platform and entity (`Cafe24Product`). An extension for another platform is ignored, so the same request can be sent to any platform. A missing required extension field fails before any HTTP request. |
| 8 | Capabilities are a static table per adapter, queried without a request. An unsupported operation fails with `UnsupportedCapabilityException`. |
| 9 | The same contract scenarios run against every adapter, on a mock server by default and against a real store when its credentials are configured. |

**Modules.**

```
                 commerce-sdk-spring-boot-starter
                 (auto-configuration, webhook endpoint)
                    |            | optional: only the platforms on the classpath
                    v            v
   +-----------+-----------+------------------+----------------+
   | shopify   | cafe24    | shopline-global  | shopline-asia  |   each: generated native client
   |           |           |                  |                |   + auth, throttle, errors, webhooks
   |           |           |                  |                |   + adapter to the unified API
   +-----------+-----------+------------------+----------------+
                    |  every platform module depends only on core
                    v
                 commerce-sdk-core
                 unified API and model, extensions, capabilities,
                 tokens, HTTP, retry, throttle, paging, errors, webhooks, JSON
                 (Reactor, Reactor Netty, Jackson, SLF4J; no Spring)

   build-logic (not published): Gradle conventions, OpenAPI pipeline, GraphQL generator
```

**Tasks** (section 9 has scope, files and evidence).

| Order | Task | Runs in parallel with |
| - | - | - |
| 1 | `T0` module split and build conventions; existing code and tests moved unchanged | — |
| 2 | `T1a` core runtime · `T1b` unified API, extensions, contract kit · `T2` OpenAPI pipeline | each other |
| 3 | Per platform: `-RT` hand-written runtime, `-GEN` schema and generated client, then `-AD` adapter. Platforms: `SH`, `SG`, `SA`, `C24` | all four platforms; `-RT` and `-GEN` of one platform |
| 3 | `ST` Spring Boot starter | the platform Tasks |
| 4 | Per platform: `-LIVE` confirm with a live store | each other |
| 5 | `REL` documentation, changelog, publishing | — |

**Blocking questions for the owner** (section 10 has all questions with recommendations).

1. May we collect the SHOPLINE Asia and Cafe24 references page by page, and use the SHOPLINE global OpenAPI file
   found at an undocumented URL, as generation sources stored in the repository? This blocks `SG-GEN`, `SA-GEN`
   and `C24-GEN`. The alternatives are asking each platform for its file, or a hand-maintained spec for the
   unified domains only.
2. Are the names of decision 1 accepted?

---

## 1. Names

| Item | Decision | Reason | Rejected |
| - | - | - | - |
| Group | `io.github.astroryan` (unchanged) | The Maven Central namespace is already verified and the publishing setup works. | A new group: needs a new namespace verification and gains nothing. |
| Product name and root project | `commerce-sdk` | Names no platform. The configuration prefix `commerce.*` was already proposed in report 13. | `multi-commerce-sdk` (longer, same meaning); keeping `shopify-spring-sdk` (wrong for three of four platforms). |
| Artifact IDs | `commerce-sdk-core`, `commerce-sdk-shopify`, `commerce-sdk-shopline-global`, `commerce-sdk-shopline-asia`, `commerce-sdk-cafe24`, `commerce-sdk-spring-boot-starter` | One per module. The two SHOPLINE names follow report 13: the bare word `shopline` is never used. | `shoplineapp` / `myshopline` as suffixes: exact, but harder to tell apart at a glance. |
| Module directories | `core/`, `shopify/`, `shopline-global/`, `shopline-asia/`, `cafe24/`, `spring-boot-starter/`, `build-logic/` | Short paths; the convention plugin adds the `commerce-sdk-` prefix to the artifact. | — |
| Root package | `io.github.astroryan.commerce` | Follows the group. `com.shopify.sdk` is in Shopify's namespace and names one platform. | Keeping `com.shopify.sdk`; `com.astroryan.commerce` (no evidence in the repository that the domain is the owner's). |
| Platform packages | `…commerce.shopify`, `…commerce.shoplineglobal`, `…commerce.shoplineasia`, `…commerce.cafe24` | Report 13, section 11. | — |
| Class prefixes | `Shopify`, `ShoplineGlobal`, `ShoplineAsia`, `Cafe24` | Same. No class is called `Shopline…` alone. | — |
| Platform enum | `SHOPIFY`, `SHOPLINE_GLOBAL`, `SHOPLINE_ASIA`, `CAFE24` | Same. | — |
| Configuration keys | `commerce.shopify.*`, `commerce.shopline-global.*`, `commerce.shopline-asia.*`, `commerce.cafe24.*` | Same. | Keeping `shopify.*`: three prefixes would then look different from the fourth. |
| Version | `2.0.0` | The current version is 1.2.2 and every public class changes. | `1.3.0`: hides a full break. |
| Old artifact `shopify-spring-sdk` | Stays on Maven Central at 1.x. The 2026-10 refresh that is still "Unreleased" in `CHANGELOG.md` is published as the last 1.x release with a README notice that names the new coordinates. No 2.x is published under the old ID and no relocation POM. | A relocation POM tells build tools that the new artifact replaces the old one. It does not: packages, classes and properties all differ. | A relocation POM; a compatibility facade in 2.0 (a second public API to maintain). |

Two consequences the owner should know:

- 1.x has no token refresh. Shopify rejects non-expiring offline tokens of public apps from 2027-04-01 (report 10,
  section 7). Public apps on 1.x must move to 2.x before that date; 1.x is not given refresh support.
- The Git remote is `astroryan/shopify-sdk-graphql-java` and the POM names `astroryan/shopify-sdk-java`. Renaming
  the repository is the owner's choice (question 12).

## 2. Modules

### 2.1 Layout and dependencies

| Module | Depends on (api) | Third-party dependencies | Contains |
| - | - | - | - |
| `core` | — | `reactor-core`, `reactor-netty-http`, `jackson-databind`, `jackson-datatype-jsr310`, `slf4j-api` | Unified API and model, extension types, capabilities, token model and store, HTTP transport, retry, throttle, paging, error model, webhook types, JSON mapper, listener hook. Test fixtures: the contract kit (section 8). |
| `shopify` | `core` | `jjwt` (session token validation, as today) | Generated Admin and Storefront GraphQL clients, generic REST client, OAuth and token grants, cost throttle, webhook verifier, bulk operations, adapter. |
| `shopline-global` | `core` | — | Generated Admin REST client, generated Storefront GraphQL client, raw Admin GraphQL client, signed OAuth, throttle, webhook verifier, adapter. |
| `shopline-asia` | `core` | — | Generated Open API client, three token kinds, throttle, webhook verifier with handshake, adapter. |
| `cafe24` | `core` | — | Generated Admin, Front and Customer clients, OAuth with rotating refresh, two-layer throttle, webhook key check, app-launch check, adapter. |
| `spring-boot-starter` | `core`; the four platform modules as `compileOnly` | `spring-boot-autoconfigure`, `spring-web` | One auto-configuration per platform, each active only when its module is on the classpath and its properties are set; the common beans; the webhook endpoint. |
| `build-logic` (included build, not published) | — | OpenAPI Generator, a JSON library | Convention plugins (`commerce.java-library`, `commerce.publish`, `commerce.openapi-client`, `commerce.graphql-client`), the spec normaliser, the templates, the GraphQL generator. |

A consumer writes, for example, `commerce-sdk-spring-boot-starter` plus `commerce-sdk-cafe24`, or only
`commerce-sdk-shopify` without Spring.

Rules:

- A platform module never depends on another platform module.
- All modules have the same version. No BOM is published: with one version for everything it adds a seventh
  artifact and no information.
- Generated sources are not committed. They are produced at build time from the committed schema file, in a
  source set of their own (`generated`) so that Gradle caches their compilation separately from hand-written
  code. The module's jar and sources jar contain both. Rejected: committing generated code (about 3,700 files
  for Shopify Admin alone, report 10 section 4.3; every schema update would bury the review).

### 2.2 Spring in the core: optional, and what it costs

The core has no Spring dependency. Today the transport is Spring's `WebClient` on top of a Reactor Netty
`HttpClient` that `HttpClientConfig` already builds once (`02-service-logic.md`, section 8). The design keeps
that Reactor Netty client and removes the `WebClient` layer.

Cost: the transport classes are rewritten against Reactor Netty directly (`HttpClientConfig`, `GraphQLClient`,
`RestClientImpl`, the request and response wrappers); JSON encoding and decoding become direct calls to the SDK's
mapper; Spring's `@Service`, `@Component` and `@Value` annotations leave every class outside the starter. The
HTTP-level tests run against MockWebServer and do not depend on `WebClient`, so they keep their assertions. The
size of this rewrite was not measured.

Gain: a non-Spring application gets no Spring jars, and the core does not depend on the Spring Framework major
version, so a later move of the starter to Spring Boot 4 does not touch the core or the platform modules.

Rejected: `WebClient` in the core (pulls `spring-web`, `spring-webflux` and `spring-core` into every consumer);
the JDK `HttpClient` (no dependency at all, but it discards the connection pool, timeout and compression setup
that exists and is tested, and has no automatic response decompression).

### 2.3 Public API of each module

| Module | Public API |
| - | - |
| `core` | `Commerce`, `CommerceRuntime`, `CommerceClient`, `Platform`, `StoreRef`; packages `model`, `api`, `extension`, `auth`, `http`, `paging`, `error`, `webhook`, `json`, `observe`, `spi`. |
| each platform module | One entry class (`Shopify`, `ShoplineGlobal`, `ShoplineAsia`, `Cafe24`), its app credentials class (`Cafe24App`), its native clients, its auth class, its webhook verifier, its extension classes. Adapter and mapper classes are package-private. |
| `spring-boot-starter` | The configuration properties and the bean types. Nothing else. |

Without Spring, wiring looks like this:

```java
CommerceRuntime runtime = CommerceRuntime.builder()
        .tokenStore(new InMemoryTokenStore())          // replace for more than one application instance
        .build();                                      // shared HTTP client, JSON mapper, listeners

Shopify shopify = Shopify.create(ShopifyApp.builder().clientId("…").clientSecret("…").build(), runtime);
Cafe24 cafe24  = Cafe24.create(Cafe24App.builder().clientId("…").clientSecret("…").webhookKey("…").build(), runtime);

Commerce commerce = Commerce.of(shopify.adapter(), cafe24.adapter());
CommerceClient client = commerce.client(StoreRef.of(Platform.CAFE24, "acmemall"));
```

With the starter, `Commerce` and the four entry classes are beans.

## 3. Core

### 3.1 Store identity and credentials

`StoreRef(Platform platform, String storeId)` identifies one store. It is the key of tokens, throttles and
listeners.

| Platform | `storeId` | App credentials class and fields |
| - | - | - |
| Shopify | shop domain, `acme.myshopify.com` | `ShopifyApp`: client ID, client secret, scopes; optional Storefront tokens |
| SHOPLINE global | store handle (the `{handle}` of `{handle}.myshopline.com`) | `ShoplineGlobalApp`: app key, app secret, scopes |
| SHOPLINE Asia | merchant ID (24 hexadecimal characters; taken from the token response or `GET /token/info`) | `ShoplineAsiaApp`: client ID, client secret, scopes, redirect URI, the `User-Agent` value |
| Cafe24 | mall ID | `Cafe24App`: client ID, client secret, scopes, webhook key; optional Front API key |

Guards from report 13: `ShoplineGlobal` rejects a store ID that ends in `shoplineapp.com`, `ShoplineAsia` rejects
one that ends in `myshopline.com`, and both messages name the other module.

Cafe24's `shop_no` (one mall has several shops, one token serves all) is not part of the identity. It is a
request extension (`Cafe24Shop.of(2)`, section 6) and defaults to shop 1. Rejected: a third field in `StoreRef`
that only one platform uses.

### 3.2 Tokens and refresh

Every platform has tokens that expire, so this is core code, not a Cafe24 special case.

| Platform, token kind | Access token lives | Renewal | Source |
| - | - | - | - |
| Shopify, expiring offline token | 1 hour | refresh token, 90 days, rotated on each refresh | report 10, section 7 |
| Shopify, client credentials | 24 hours | ask again with the client credentials | same |
| Shopify, online token | 24 hours | none; a new token exchange or authorization | same |
| Shopify, non-expiring token (custom app, legacy) | does not expire | none. Public apps: rejected from 2027-04-01 | same |
| SHOPLINE global, OAuth | 10 hours | signed call `token/refresh`, no refresh token; the old token works 5 more minutes | report 11, section 5 |
| SHOPLINE global, private app | 3 years | by hand in the admin | same |
| SHOPLINE Asia, OAuth | about 6 months | refresh token, valid until about one day after the access token expires; new pair each time | report 13, section 5 |
| SHOPLINE Asia, staff token, installation token | does not expire in practice | none | same |
| Cafe24 | 2 hours | refresh token, 2 weeks, rotated; the old one is revoked at once | report 12, section 4.1 |

Types in `core.auth`:

```java
public record StoreToken(String accessToken, Instant accessExpiresAt,      // null: does not expire
                         String refreshToken, Instant refreshExpiresAt,    // null: none
                         Set<String> scopes) {}

public interface TokenStore {
    Mono<StoreToken> load(StoreRef store);
    Mono<Void> save(StoreRef store, StoreToken token);
    Mono<Void> delete(StoreRef store);
    /** Runs {@code refresher} for this store at most once at a time, across all users of the store. */
    Mono<StoreToken> refreshExclusively(StoreRef store, StoreToken seen,
                                        Function<StoreToken, Mono<StoreToken>> refresher);
}

public interface TokenRefresher {                    // one implementation per platform
    Duration refreshAhead();                         // how long before expiry a refresh starts
    Mono<StoreToken> refresh(StoreRef store, StoreToken current);
}

public interface OAuthFlow {                         // one implementation per platform
    URI authorizationUrl(StoreRef store, String state);
    Mono<StoreToken> complete(StoreRef store, Map<String, String> callbackParameters, String expectedState);
}
```

Behaviour of the core class `AccessTokenProvider`, used by every native client:

1. Load the token. If it does not expire, or expires later than `refreshAhead()`, use it.
2. Otherwise call `TokenStore.refreshExclusively`. Inside the exclusive section the store is read again: if the
   stored token is no longer the one the caller saw, another caller has refreshed it and it is returned without
   a second refresh. This is what makes Cafe24's rotation safe: a second refresh with the old refresh token
   would be rejected and the merchant would have to authorize again.
3. A data call answered with 401 causes one forced refresh and one more send. A 401 means the request was not
   processed, so this is safe for writes.
4. A refresh that the platform rejects (`invalid_grant`, an expired refresh token, an uninstalled app) fails
   with `ReauthorizationRequiredException`, and the listener is told.

`InMemoryTokenStore` is the only implementation shipped. An application with more than one instance must
supply its own `TokenStore` over its database, holding a lock during `refreshExclusively`; the Javadoc and the
README say so (risk R4).

`OAuthFlow.complete` verifies what the platform sends back (Shopify: HMAC of the query; SHOPLINE global: `sign`
and the 10-minute timestamp window; Cafe24: `state`; SHOPLINE Asia documents no `state`, the SDK still adds and
checks one if the platform returns it, which `SA-LIVE` confirms), exchanges the code and saves the token.
Platform-only steps are extra methods on the platform's auth class: Shopify token exchange and client
credentials, SHOPLINE global install-request verification, Cafe24 app-launch HMAC, SHOPLINE Asia installation
tokens that arrive by webhook and are saved by the webhook receiver.

Shopify online sessions (`SessionManager`, `SessionStore`, `InMemorySessionStore` with its own cleanup scheduler,
review finding 6) stay in the `shopify` module unchanged: they are per user and only Shopify has them.

The SDK starts no background thread to refresh tokens of idle stores. A Cafe24 mall whose token is not used for
two weeks loses its grant; an application that wants to prevent that calls
`AccessTokenProvider.refreshNow(store)` from its own scheduler (risk R5).

### 3.3 HTTP client and call pipeline

- `HttpTransport`: `Mono<HttpResult> exchange(HttpCall call)` with the body as bytes. One implementation on one
  shared Reactor Netty `HttpClient` (connection pool, timeouts, compression), created once in `CommerceRuntime`.
- `ApiCallExecutor` (core) runs every native call through the same steps and is configured per platform with
  four small interfaces. These four are also where the facts that need a live store are isolated.

| Step | Interface | Platform supplies |
| - | - | - |
| 1. Add credentials and fixed headers | `RequestAuthorizer` | Shopify `X-Shopify-Access-Token`; both SHOPLINE platforms `Authorization: Bearer` (Asia adds the mandatory `User-Agent`); Cafe24 `Bearer`, `X-Cafe24-Api-Version` and `Content-Type` on every request |
| 2. Wait for a permit | `Throttle` (one instance per store) | bucket sizes and how responses update them (3.4) |
| 3. Send | `HttpTransport` | — |
| 4. Turn a failure into an exception | `ErrorDecoder` | the platform's error bodies (3.6) |
| 5. Decide whether to send again | `RetryPolicy` | how throttling is signalled and how long to wait (3.4) |

Two thin invokers sit on top and are what generated code calls:

- `RestInvoker`: `<T> Mono<RestResponse<T>> invoke(RestCall call, TypeReference<T> type)`. Used by three
  generated REST clients and Shopify's generic REST client.
- `GraphQlInvoker`: `Mono<GraphQlResult> invoke(GraphQlCall call)`. Used by Shopify (Admin, Storefront) and
  SHOPLINE global (Storefront, raw Admin).

Every call carries a `ReplaySafety` value:

| Call | Value |
| - | - |
| REST `GET`, `HEAD`; a GraphQL query | `SAFE` |
| A GraphQL mutation with an idempotency key (`@idempotent(key:)` or an `idempotencyKey` argument with a value) | `SAFE` |
| Every other write | `UNSAFE` |

Generated operations set the value from the schema. For a raw GraphQL document the existing
`GraphQLOperationInspector` decides, as today; a document it cannot read counts as `UNSAFE`.

### 3.4 Retry and throttle

One rule for all platforms (decision 5):

| Outcome | Sent again? |
| - | - |
| Throttled (HTTP 429, or the platform's throttle code in a 200 response) | Yes, for reads and writes: the request was not processed. At most 3 more sends. |
| HTTP 5xx | Only when the call is `SAFE`. |
| HTTP 401 | Once, after a token refresh. |
| Connection failure, timeout | No. |
| Anything else | No. |

This is today's behaviour for Shopify GraphQL (review finding 1). Two things change: REST reads are now also
sent again after a 5xx (today the REST client repeats only 429), and the rule applies to the three new platforms.
None of them has an idempotency key, so on those platforms no write is ever replayed after a 5xx. Their adapters'
Javadoc says how to check instead (Cafe24: read back by `tracking_no` or `custom_product_code`; SHOPLINE Asia:
`ref_order_id`).

Per platform:

| | Client-side throttle (one per store) | Throttle signal | Wait before sending again |
| - | - | - | - |
| Shopify Admin GraphQL | Cost bucket; size and restore rate taken from `extensions.cost.throttleStatus` of each response | 200 with `THROTTLED`; 429 | `(requested − available) / restoreRate`, or 1 s without cost data; `Retry-After` on 429 |
| Shopify REST | Leaky bucket 40, 2/s, corrected from `X-Shopify-Shop-Api-Call-Limit` | 429 | `Retry-After` |
| SHOPLINE global REST | Leaky bucket 40, 4/s, counted by the client (no headers exist) | 429 | 1 s, doubling |
| SHOPLINE global GraphQL | none (limits are not published) | 429, or 200 with `TOO_MANY_REQUESTS` / `REQUEST_LIMIT_EXCEEDED` | 1 s, doubling |
| SHOPLINE Asia | 20 per second, counted by the client | 429 with `RateLimitExceeded` | 1 s, doubling |
| Cafe24 | Leaky bucket 40, 2/s, corrected from `X-Api-Call-Limit`; all calls pause for `X-Cafe24-Call-Remain` / `-Time-Remain` seconds when a usage header reaches 100 % | 429 | `Retry-After` |

- `LeakyBucketThrottle` is one core class (the present `RateLimiter` with the deadline and capacity checks of
  review finding 9) used by four of the six rows. `ShopifyCostThrottle` is Shopify-only and lives in `shopify`.
- The throttle is on by default and keyed by `StoreRef`. This removes today's flaw of one bucket for the whole
  application (`02-service-logic.md`, section 8, "not done").
- A wait longer than the limiter's deadline fails with `RateLimitedException`, as `RateLimitPermitException`
  does today.
- Not sent again and reported as "store unavailable": 402, 423 and SHOPLINE global's 433 to 436.
- Confirm with a live store: what Cafe24's bucket is counted per (mall, mall and app, or token; two official
  pages disagree), what SHOPLINE Asia's 20 is counted per, and whether a throttled Shopify response carries
  `extensions.cost`. Each is one constant or one key function inside a `Throttle` implementation.

### 3.5 Pagination

```java
public record Page<T>(List<T> items, String nextCursor) {      // nextCursor null: last page
    public boolean hasNext() { return nextCursor != null; }
}
```

Every list operation exists twice: `Mono<Page<T>> list(query)` for one page and `Flux<T> listAll(query)`, which
follows the cursor lazily as the subscriber asks for more.

The cursor is an opaque string made by the adapter. It is valid only for the same store and the same query.

| Platform | What the cursor holds |
| - | - |
| Shopify | the GraphQL `endCursor` |
| SHOPLINE global | `page_info` from the `link` header |
| SHOPLINE Asia | `previous_id` (the ID of the last row) on the lists that have it; a page number on the others. `page` is never used on the six lists that lose it on 2027-04-01 |
| Cafe24 | offset, plus the date window or `since_product_no`; when the offset would pass the endpoint's cap the adapter moves the window or the keyset instead |

`OffsetCursor` (encode and decode an offset or page with a window) is a core helper, used by Cafe24 and SHOPLINE
Asia. The page size is `pageSize` on the query; a value above the platform's maximum for that list is reduced
to the maximum. No total count is offered: Shopify has no cheap one and SHOPLINE Asia removes its own in 2027.

Confirm with a live store: Cafe24's `limit` and `offset` caps for the Admin lists other than orders (only orders
were read), SHOPLINE Asia's maximum `per_page` (not documented), SHOPLINE global's per-endpoint `limit` maximum.
All are constants in one class per adapter (`Cafe24PagingLimits`).

### 3.6 Error model

One unchecked exception type with a kind, and four subclasses for the cases a caller handles differently.

```java
public class CommerceException extends RuntimeException {
    public Platform platform();   public StoreRef store();
    public ErrorKind kind();
    public int httpStatus();              // 0 when there was no response
    public String platformCode();         // as the platform sent it, never mapped to an enum
    public String requestId();            // Shopify X-Request-Id, SHOPLINE traceId, Cafe24 X-Trace-ID
    public List<FieldError> fieldErrors();// field, message, code
    public String rawBody();
}
public enum ErrorKind { AUTHENTICATION, REAUTHORIZATION_REQUIRED, PERMISSION, NOT_FOUND, VALIDATION, CONFLICT,
                        RATE_LIMITED, STORE_UNAVAILABLE, SERVER, TRANSPORT, UNSUPPORTED }
```

Subclasses: `ReauthorizationRequiredException`, `RateLimitedException` (with the wait), `ValidationException`,
`UnsupportedCapabilityException`. Webhook failures use `WebhookVerificationException`.

| Platform | What the `ErrorDecoder` reads |
| - | - |
| Shopify GraphQL | HTTP status; top-level `errors[].extensions.code`; the mutation's user errors (any payload field whose type implements `DisplayableError`) become `VALIDATION` with field errors |
| Shopify REST | HTTP status; `errors` or `error` as string, list or object |
| SHOPLINE global | HTTP status; `{"errors": string}`; GraphQL `errors[].extensions.code`; the token endpoints' `{code, i18nCode, message}`; `traceId` header |
| SHOPLINE Asia | HTTP status; `error` as string or array, or `message`; `code` kept as a string (four shapes exist, report 13 section 6) |
| Cafe24 | HTTP status; `{"error": {code, message, more_info}}`; `{"errors": [...]}`. A 403 with the "uninstalled app" message becomes `REAUTHORIZATION_REQUIRED`. A 409 on an unchanged `PUT` is treated as success by the adapter |

Rules: `get` returns an empty `Mono` when the resource does not exist (this also ends the `NullPointerException`
of open review finding 10); every other operation fails with `NOT_FOUND`. A Cafe24 bulk call that succeeds in
part (HTTP 207) is a native-layer result with per-item outcomes; the unified API has no bulk operations in 2.0.

Confirm with a live store: the real 401 and 403 bodies of both SHOPLINE platforms and the error bodies in
general. Each decoder is one class with fixture-driven tests, so a correction is a fixture and a few lines.

### 3.7 Webhooks

```java
public record WebhookRequest(byte[] body, Map<String, List<String>> headers, Map<String, String> query) {}

public interface WebhookVerifier {                       // one per platform
    VerifiedWebhook verify(WebhookRequest request);      // throws WebhookVerificationException
}

public interface VerifiedWebhook {
    Platform platform();   StoreRef store();
    String topic();                 // as sent: "orders/create", "order/create", "90023"
    WebhookTopic unifiedTopic();    // UNKNOWN when it has no unified counterpart
    String deliveryId();            // for de-duplication by the application
    byte[] body();   JsonNode json();   <T> T payloadAs(Class<T> nativeType);
    Optional<byte[]> replyBody();   // SHOPLINE Asia's subscription handshake; otherwise empty
}
```

The rule of review finding 2 holds for every platform: verification works on the bytes that arrived, and the
SDK's mapper parses nothing and no handler runs before verification has succeeded.

| Platform | Verification | Store from | `deliveryId` from |
| - | - | - | - |
| Shopify | `X-Shopify-Hmac-SHA256` = base64 HMAC-SHA256 of the raw body with the client secret (unchanged code) | `X-Shopify-Shop-Domain` | `X-Shopify-Webhook-Id` |
| SHOPLINE global | `X-Shopline-Hmac-Sha256` = HMAC-SHA256 of the raw body with the app secret. The documentation shows base64, SHOPLINE's Go sample compares hex. The verifier accepts either encoding until `SG-LIVE` settles it, then only the real one | `X-Shopline-Shop-Domain` | `X-Shopline-Webhook-Id` |
| SHOPLINE Asia | Query parameter `sign` = hex HMAC-SHA256 of `timestamp + ":" + canonical JSON` (keys sorted at every level), timestamp from `x-shopline-developer-event-timestamp`. The canonical form is built from the raw bytes by a small tokenizer that copies number text and string escapes exactly as received; it does not go through the mapper. The documentation's test vector is the first unit test. A subscription made with a staff token is unsigned: the verifier then fails unless the app is configured as "unsigned staff-token webhooks", which the Javadoc marks as unauthenticated | `merchant_id` in the body | `trace_id` in the body |
| Cafe24 | `X-API-Key` compared in constant time with the app's webhook key. Nothing signs the body; the Javadoc says that integrity is not checked | `resource.mall_id` in the body | `X-Trace-ID` |

De-duplication storage is the application's; the SDK supplies the ID. The unified topics and their platform
names are in section 5.9.

### 3.8 JSON

- One mapper, built by `CommerceJson.mapper()` in the core and owned by the SDK. The starter exposes it as a
  bean that is not a default candidate, as today (review finding 8, Spring Boot 3.4 minimum), so it never
  replaces the application's mapper.
- Settings: unknown properties ignored; `java.time` support; inputs written without null fields (this ends the
  accidental clearing of risk R5 in `02-service-logic.md`); decimals read as `BigDecimal`.
- Unknown enum values are read as a generated `UNKNOWN_TO_SDK` constant (`@JsonEnumDefaultValue`), not as `null`
  as today, so "absent" and "unknown" differ (report 10, section 5.2). Unknown GraphQL union members are read as
  a generated fallback type that keeps `__typename` and the raw JSON.
- No naming strategy: generated classes carry `@JsonProperty` on every field.
- To send an explicit `null` (clear a field) a caller uses the native client's raw call in 2.0 (risk R9).

### 3.9 Observability

One listener interface in `core.observe`; `CommerceRuntime` holds a list of them.

```java
public interface CommerceListener {
    default void onCall(CallEvent event) {}             // platform, store, operation, attempt, status, duration,
                                                        // request ID, throttle state, deprecation header if any
    default void onRetry(RetryEvent event) {}           // why and after what wait
    default void onTokenRefresh(TokenEvent event) {}    // refreshed, or reauthorization required
    default void onExtensionIgnored(Platform target, Class<?> extensionType) {}
}
```

The SDK logs through SLF4J at debug level and ships no metrics binding; a Micrometer listener is a few lines in
the application. The classes `ApiMetrics` and `MonitoringService` are removed. Rejected: a Micrometer module
(nobody asked for it, and the hook is enough to add one later without a break).

## 4. Native layers

### 4.1 Common rules

- **Source files are committed.** Each platform module has `spec/` with the schema file or files, a
  `PROVENANCE.md` (source URLs, date taken, checksum, the platform's version or documentation build, the command
  that rebuilds the file) and, for assembled specs, `overrides.json`. The rebuild scripts are in the module's
  `spec/tools/`. Only those scripts use the network, and only when a person runs them.
- **Version in the package name** where the platform has dated versions; an SDK release binds to one version per
  platform. A version bump is a rebuild that shows every break at compile time (report 10, section 5.1).
  Rejected: one unversioned package (two versions could never be shipped side by side) and several versions in
  one jar (about 3,700 classes each for Shopify).

| Platform | Pinned in 2.0 | Package | How the version is sent |
| - | - | - | - |
| Shopify Admin, Storefront | `2026-10` | `…shopify.admin.v2026_10`, `…shopify.storefront.v2026_10` | URL path |
| SHOPLINE global REST, Storefront | `v20260901` | `…shoplineglobal.admin.v20260901`, `…shoplineglobal.storefront.v20260901` | URL path |
| SHOPLINE Asia | none exists; documentation build `2.353.5` recorded in `PROVENANCE.md` | `…shoplineasia.openapi`, `…shoplineasia.storefront` | — |
| Cafe24 | `2026-09-01` | `…cafe24.admin.v2026_09_01`, `…cafe24.front.v2026_09_01`, `…cafe24.customer.v2026_09_01` | header `X-Cafe24-Api-Version` on every request |

- **Generated code holds no HTTP logic.** A generated REST class builds a `RestCall` and gives it to the
  `RestInvoker`; a generated GraphQL operation builds a `GraphQlCall`. Authentication, throttle, retry and error
  decoding are the hand-written pipeline of section 3.3, wired in the platform's entry class.
- **Generated models are lenient**: every field optional, unknown fields ignored, enums with the unknown
  constant.

### 4.2 The shared OpenAPI pipeline (SHOPLINE global, SHOPLINE Asia, Cafe24)

One pipeline, applied by the convention plugin `commerce.openapi-client`:

```
spec/raw.json  --(1) normalise-->  build/spec/normalised.json  --(2) OpenAPI Generator-->  generated sources
     +  spec/overrides.json            (offline, deterministic)       (our templates)
     +  the platform's NormaliserRules
```

**Step 1, normaliser** (our code in `build-logic`, plain JSON processing). Common rules, each needed by at least
two of the three specs:

| Rule | Needed by |
| - | - |
| Give every operation an `operationId` when it has none, from method and path | SHOPLINE Asia; hand-added Cafe24 operations |
| Move every inline schema to `components.schemas` under a stable name derived from the operation, and merge schemas that are structurally identical | SHOPLINE global (no named schemas at all), SHOPLINE Asia and Cafe24 list responses |
| Drop every `required` flag on response schemas; keep them on requests only as documentation | all three (the flags are not trustworthy) |
| Remove `Authorization` and `Content-Type` header parameters (the pipeline of 3.3 adds them) | SHOPLINE global, Cafe24 |
| Apply `spec/overrides.json` last, as a JSON merge patch: hand corrections and hand-added operations | all three |
| Fail when two fragments define the same schema name differently | SHOPLINE Asia, Cafe24 (assembled specs) |

Platform hooks (`NormaliserRules`, one small class per platform): Cafe24 turns a list response typed `object`
into an array, types money as a decimal string and replaces the wrong security entry of Front operations;
SHOPLINE Asia repairs enums written as one space-separated string and the dotted `required` names.

**Step 2, generation**: OpenAPI Generator's Gradle plugin, generator `java`, with our own template directory and
only models and API classes generated (no supporting files, no generated HTTP client). The templates produce:
one API class per tag with one method per operation; one request class with a builder per operation that has
parameters; model classes with builders and `@JsonProperty`; `Mono<T>` return types plus a `…WithResponse`
variant that also returns the headers (SHOPLINE global's paging needs `link`).

Why this tool: it is the standard generator for OpenAPI and supports a template directory and selective
generation (its documentation, read through Context7 on 2026-12-09). Rejected: its stock `webclient` or `native`
client libraries (each brings its own HTTP client and a second place for auth and retry); three separate
generators (three conventions to learn).

`T2` must establish first, because this design did not run it:

1. that the plugin runs on Gradle 9.9.3 and its output compiles for Java 17;
2. that the normalised SHOPLINE-shaped input (446 operations, all schemas inline) generates in acceptable time
   and with stable names across two runs;
3. that the templates need no post-processing of the output.

If point 1 or 2 fails, the fallback is our own emitter over the normalised file, reusing the Java-writing part of
the GraphQL generator. The normaliser and the conventions stay the same, so the platform Tasks are not affected.

### 4.3 Shopify

**Generated from**: the introspection results of Admin 2026-10 (3,708 types, 298 queries, 537 mutations) and
Storefront 2026-10 (421 types), committed as `shopify/spec/admin-2026-10.json` and `storefront-2026-10.json`.
The files that the earlier Tasks saved are not in the repository (they were in session scratch directories), so
`SH-GEN` fetches them again, this time with the deprecation of input fields and arguments, `isOneOf` and the
directive list, which the saved files lacked (report 10, section 1.1).

**Tool: decided by a trial, first step of `SH-GEN`, one working day.** Candidates: (a) a generator of our own in
`build-logic`, which report 10 recommends; (b) Netflix DGS codegen with `generateClientv2`; (c)
graphql-java-generator. Each is run on the committed Admin 2026-10 file. A third-party tool is chosen only if it
meets every criterion without edits to its output; otherwise (a).

| # | Criterion | Why |
| - | - | - |
| 1 | Runs on Gradle 9.9.3 without network; the whole output compiles for Java 17 | build rule |
| 2 | Generation plus compilation of the Admin schema fits the present Gradle heap (2 GB, `gradle.properties`) and takes under 5 minutes on the worker's machine | DGS warns about memory on large schemas |
| 3 | Unknown enum values and unknown union or interface members are read without an error | section 3.8 |
| 4 | The generated code needs no runtime library beyond Jackson and the core | section 2.1 |
| 5 | A generated operation can be turned into a document and variables for `GraphQlInvoker` and its response parsed with the SDK's mapper | section 4.1 |
| 6 | The caller controls the selection; the default selection is the type's scalar and enum fields only | the 1,000-point limit, report 10 section 5.4 |
| 7 | Inputs are written without null fields; a mutation can carry `@idempotent(key:)` | `02-service-logic.md`; review finding 1 |
| 8 | The API version can be part of the package name | section 4.1 |
| 9 | The 298-field and 537-field root types do not become classes with one constructor parameter per field | JVM limit, report 10 section 4.3 |

The trial's result (a table of these nine rows per candidate, with times and file counts) is written to
`claudedocs/` before the generator is built.

**What is generated**, whichever tool wins: types, inputs, enums, sealed interfaces for unions and interfaces;
one typed operation per root field; one generic `Connection<T>` instead of 207 connection and 207 edge classes;
a static cost estimate per built selection, so a request over 1,000 points is refused before it is sent; the
`ReplaySafety` flag; `@Deprecated` with Shopify's reason; the webhook topic enum from `WebhookSubscriptionTopic`.

**Hand-written parts** (`SH-RT`), kept from today unless marked new: OAuth authorization code flow and HMAC
checks; **new:** token exchange, refresh of expiring offline tokens, client credentials grant; session token
validation; `ShopifyCostThrottle`; the idempotency-key detector for raw documents; the generic REST client
(`RestClientImpl` reduced to path, verb, JSON, `Link` paging, 429, and the deprecation header reported to the
listener); webhook verifier; bulk operation polling with a JSONL reader; **new:** Storefront private token and
buyer IP headers.

**A call:**

```java
ShopifyAdminClient admin = shopify.admin(store);

Mono<Product> product = admin.execute(
        AdminQueries.product(productId)                       // default selection: scalar fields
                .select(p -> p.variants(10, v -> v.sku().price())));

Mono<ProductCreatePayload> created = admin.execute(
        AdminMutations.productCreate(ProductCreateInput.builder().title("Linen shirt").build())
                .select(r -> r.product(p -> p.id().handle())));   // user errors are selected and thrown for you

Flux<Order> open = admin.paginate(AdminQueries.orders().query("status:open"), 50);

Mono<JsonNode> raw  = admin.raw("query { shop { name } }", Map.of());         // any document
Mono<JsonNode> rest = shopify.rest(store).get("/orders/450789469.json", JsonNode.class);
```

**The implementation Task must establish first:**

| Open point (report 10, "Not verified") | How |
| - | - |
| Whether a third-party generator can do the job | the trial above |
| Compile time and jar size of about 3,700 classes | measured in the trial, recorded in the Task report |
| The header string of each webhook topic (seven could not be found) | derive by rule, compare with the 227 known strings in a test, keep the raw string for the rest |
| Eligibility rules of the client credentials grant | read the page before coding the grant |
| Real query costs | `SH-LIVE` with the header `Shopify-GraphQL-Cost-Debug=1` |

Not in 2.0: the Customer Account, Partner and Payments Apps APIs (their schemas were not introspected; the same
generator can produce them later, question 6), and typed REST resources (no schema exists; the 22 REST-shaped
model files and the REST services are deleted, section 7).

### 4.4 SHOPLINE global

**Generated from**: `shopline-global/spec/openapi-v20260901.json`, downloaded once from the URL in SHOPLINE's own
MCP registry with its MD5 tag recorded (report 11, section 3); and `storefront-v20260901.json`, the published
introspection result of the Storefront API, which goes through the GraphQL generator of 4.3.

**Admin GraphQL** has no published schema. In 2.0 it is exposed as a raw client (`document`, `variables`,
`JsonNode` or a caller's class) on the same `GraphQlInvoker`. `SG-LIVE` sends the standard introspection query to
a real store's `/admin/graph/v20260901/graphql.json`; if it answers, the result is committed and the typed
client is generated like Storefront; if not, the raw client stays and the README says why.

**Hand-written parts** (`SG-RT`): the install-request and callback `sign` checks; token create and refresh as
signed calls; `link`-header paging helper; `LeakyBucketThrottle` 40 and 4/s; error decoder; webhook verifier.

**A call:**

```java
ShoplineGlobalAdminApi api = shoplineGlobal.admin(store);
Mono<CreateAProductResponse> created = api.products().createAProduct(
        CreateAProductRequest.builder().product(body).build());        // operationId "create-a-product"
Mono<JsonNode> companies = shoplineGlobal.adminGraphQl(store).raw("query { companies(first: 10) { nodes { id } } }", Map.of());
```

**Establish first:** whether `v20261201` has become stable (it changes the customer model; 2.0 pins `v20260901`
and the first minor release after it moves on); required fields of product creation (the file marks none);
the per-endpoint `limit` maximum. All three in `SG-LIVE`.

### 4.5 SHOPLINE Asia

**Generated from**: `shopline-asia/spec/openapi.json`, assembled by `spec/tools/assemble` from the 334 fragments
(read `llms.txt`, fetch each `/reference/*.md`, take the JSON block, union paths and components). The common
normaliser adds operation IDs and fails on conflicting schema names. Because the API has no versions, the
assemble script also writes a diff against the committed file, and `PROVENANCE.md` records the documentation
build and the date; a re-crawl is a deliberate change that a person reviews.

The 15 Storefront operations are in the same crawl and are generated into `…shoplineasia.storefront` with their
own authorizer (`X-Storefront-Token`, `X-Customer-Token`). They are the last step of `SA-GEN` and are dropped
from 2.0 if the owner prefers (question 7).

**Hand-written parts** (`SA-RT`): OAuth against the central server with refresh; staff tokens and installation
tokens as non-expiring `StoreToken`s (the installation token arrives by webhook and the receiver saves it);
`User-Agent`; throttle 20/s; `previous_id` paging; error decoder for the four shapes; webhook verifier with the
canonical JSON and the `webhook/verification` handshake; a startup check `GET /token/info` that reports the
merchant handle.

**A call:**

```java
ShoplineAsiaOpenApi api = shoplineAsia.openApi(store);
Mono<Order> order = api.orders().getOrder(GetOrderRequest.builder().id(orderId).build());
```

**Establish first:** that all 334 fragments have the form of the 9 that were read (the assemble script reports
every fragment it cannot parse); whether quantity endpoints replace or adjust; the customer, return and
metafield models, which were not read. The first is `SA-GEN`, the others `SA-AD` reads from the assembled spec.

### 4.6 Cafe24

**Generated from**: three files assembled by `cafe24/spec/tools/extract` from the 557 embedded operations of
version 2026-09-01 (sitemap, page, script chunk, base64 and zlib decoding, as in report 12 section 2.2):
`admin-2026-09-01.json` (533), `front-2026-09-01.json` (18), `customer-2026-09-01.json` (6). The Cafe24 hooks of
the normaliser correct the three systematic defects. Operations that exist without a reference page
(`POST /admin/orders`, `GET /admin/items`) can be added in `overrides.json` once a mall confirms them.

**Hand-written parts** (`C24-RT`): OAuth with Basic client authentication and rotating refresh; the app-launch
HMAC check; `X-Cafe24-Api-Version` and `Content-Type` on every request; the write envelope
`{"shop_no": …, "request": …}`; the two-layer throttle; offset paging with caps; error decoder; webhook key
check; Front API authorizer (Basic with the front key, or `X-Cafe24-Client-Id`).

**A call:**

```java
Cafe24AdminApi api = cafe24.admin(store);
Mono<OrdersResponse> orders = api.orders().getOrders(GetOrdersRequest.builder()
        .startDate("2026-12-01").endDate("2026-12-09").embed("items,receivers").limit(100).build());
```

**Establish first:** that the other 552 operations decode like the 5 that were read, and whether the embedded
request schemas already contain the `request` envelope (if they do, the generated request classes carry it and
the hand-written envelope code is not needed) — both in `C24-GEN`; the key of the app-launch HMAC (the page is
garbled) and the complete order status code list — in `C24-RT` and `C24-AD`, confirmed in `C24-LIVE`.

## 5. The unified API

### 5.1 Style and entry point

Reactor, like the current code and all its tests: `Mono<T>` for one result, `Flux<T>` for streams. A blocking
caller writes `.block()`. Reasons: the transport, the throttle waits and the paging streams are already
reactive; one style keeps the generated native surface single. Rejected: a blocking API as the main one (Java 17
has no virtual threads, so it would hold a platform thread per waiting call); both styles side by side (twice
the public surface, including the generated one).

```java
public interface CommerceClient {                      // one per store, the same type on every platform
    StoreRef store();
    Capabilities capabilities();
    ProductOperations products();        VariantOperations variants();     InventoryOperations inventory();
    OrderOperations orders();            FulfillmentOperations fulfillments();
    CustomerOperations customers();      WebhookSubscriptionOperations webhooks();
    StoreOperations storeInfo();
    <N> N unwrap(Class<N> nativeClientType);           // drop down to the native client of this store
}
```

### 5.2 Domains and operations in 2.0

| Domain | Operations |
| - | - |
| Products | `get`, `list`, `listAll`, `create`, `update`, `delete` |
| Variants | `list(productId)`, `get(productId, variantId)`, `create`, `update`, `delete` |
| Inventory | `get(productId, variantId)` (levels per location), `set`, `adjust`, `locations` |
| Orders | `get`, `list`, `listAll`, `cancel` |
| Fulfillments | `list(orderId)`, `create(orderId, …)`, `updateTracking` |
| Customers | `get`, `list`, `listAll`, `create`, `update`, `delete` |
| Webhook subscriptions | `list`, `subscribe(topic, address)`, `unsubscribe` |
| Store | `get` (name, domain, currency, time zone, default locale) |

Deliberately not unified in 2.0, with the reason:

| Left to the native client | Reason |
| - | - |
| Creating orders | The required input has almost nothing in common: Shopify needs line items; SHOPLINE global also `price_info`; SHOPLINE Asia a delivery option, a payment method and totals it recomputes; Cafe24 publishes no endpoint. A common request would be extensions only. |
| Refunds, returns, exchanges | Three different process models (report 12 section 7.5, report 13 section 8). |
| Collections and categories | Rule-based sets against manual trees; no report asked for it in the first version. |
| Discounts, metafields, gift cards, B2B, points and credits | Present on one or two platforms, or shaped too differently. |
| Bulk operations | Shopify-only as a job; Cafe24's bulk calls have per-item results. |

Variant operations take the product ID as well because Cafe24 and SHOPLINE Asia cannot address a variant without
it.

### 5.3 Common types

| Topic | Decision | Reason and rejected alternative |
| - | - | - |
| Identifiers | `String`, exactly as the platform's API uses them: Shopify GID (`gid://shopify/Product/1`), SHOPLINE global numeric string (up to 26 digits), SHOPLINE Asia 24 hexadecimal characters, Cafe24 `product_no` as text, `variant_code`, `order_id`, `member_id` | An ID read from the unified API can be passed to the native client unchanged. Rejected: `long` (three platforms do not fit) and an SDK-made composite ID (must be decoded before every native call). |
| Money | `Money(BigDecimal amount, String currency)`, ISO 4217 | Cafe24 sends no currency per amount: the adapter adds the shop's currency, read once per store and shop number and cached. SHOPLINE Asia: the amount is taken from `dollars`, not from `cents`, because `cents` is not multiplied for currencies the platform treats as having no decimals (TWD), and the JDK's currency table gives TWD two decimals. |
| Time | `Instant` | Every platform sends an offset. The store's zone is in `StoreInfo`. Rejected: `OffsetDateTime` (the offset is the store's setting, not information about the event). |
| Enums | Each has `UNKNOWN`; the platform's raw value is always in the extension | New platform values must not break reading. |
| Text | Plain `String`. On SHOPLINE Asia the adapter reads and writes the store's default locale; all locales are in the extension | Question 5 of report 13, recommendation 9 in section 10. |
| Updates | A field that is not set is left unchanged | See 3.8 for explicit null. |

Status enums: `ProductStatus { ACTIVE, DRAFT, ARCHIVED, UNKNOWN }`, `OrderStatus { OPEN, CLOSED, CANCELLED,
UNKNOWN }`, `PaymentStatus { PENDING, AUTHORIZED, PARTIALLY_PAID, PAID, PARTIALLY_REFUNDED, REFUNDED, VOIDED,
UNKNOWN }`, `FulfillmentStatus { UNFULFILLED, PARTIALLY_FULFILLED, FULFILLED, UNKNOWN }`.

**About the mapping tables below (revised on 2026-12-09 by Task `X1`).** The tables of 5.4 to 5.10 are what
the four merged adapters do. The "?" cells of the first version are settled from the adapter reports (`40`
section 4, `42` section 9, `43` section 4, `44` section 5) and from the code; no "?" is left. **No cell has
been checked against a store.**

- A cell without a mark is a field or operation name of the committed schema or specification, which the
  adapter compiles against: a wrong name would not compile. The specifications are themselves assembled from
  documentation.
- **°** marks a cell that rests on documentation only in a way the compiler cannot check: a list of values, a
  default, a meaning, the shape of something the specification leaves open, or a behaviour of a write. Each of
  them has an item in `52-live-checklist.md`.
- "—" means the platform has no such value and the common field is `null`. "refused" means a value in a
  request fails with a `ValidationException` before anything is sent.

**Revised again on 2026-12-09 by Task `X2`**, which applied the owner's decisions on `51-owner-questions.md`
(`22-owner-decisions.md`; the detail is `53-decisions-applied.md`). The rules that now hold on all four
platforms, each pinned by the contract kit:

- Nothing moves money and nothing writes to a customer unless the request asks: `CancelOrder.refund` and every
  `notifyCustomer` that is not set mean "no", and the adapter sends that "no" where the platform has a switch.
- An order list without a filter is newest first by the time of creation where the platform can sort (not
  inside a date window of Cafe24, and on SHOPLINE global inside each of the six parts only).
- `UnsupportedCapabilityException` is for a whole operation or a filter. A value of a request that the platform
  cannot take is a `ValidationException` with the field.
- A price in another currency than the store's is refused before the write, on Shopify too.
- `get` of one resource is empty when it is missing; the levels of a missing variant fail with `NOT_FOUND`.
- `StoreInfo.timeZone` is `null` where the platform has none.

### 5.4 Product and variant

| Common field | Type | Shopify | SHOPLINE global | SHOPLINE Asia | Cafe24 |
| - | - | - | - | - | - |
| `id` | String | `id` | `id` | `id` | `product_no` |
| `title` | String | `title` | `title` | `title_translations[default language]` | `product_name` |
| `descriptionHtml` | String | `descriptionHtml` | `body_html` | `description_translations[default language]` | `description` |
| `handle` | String | `handle` | `handle` | — (refused) | — (refused) |
| `status` | ProductStatus | `status`: `ACTIVE`, `DRAFT`, `ARCHIVED` one to one; `UNLISTED`→UNKNOWN | `status`: `active`→ACTIVE, `draft`→DRAFT, `archived`→ARCHIVED ° | `active`→ACTIVE, `draft` and `hidden`→DRAFT, `removed`→ARCHIVED °; written as `active` or `draft`, ARCHIVED is refused | `display=T` and `selling=T`→ACTIVE, otherwise DRAFT; ARCHIVED is never returned and is refused on write |
| `vendor` | String | `vendor` | `vendor` | `brand` ° | — (refused; brand is a code, `brandCode` is in the extension) |
| `tags` | List<String> | `tags` | `tags` (one text on read, split at commas °; an array on write) | `tags` (an array on read; one comma-joined string on write, `""` for none °) | `product_tag` (an array) |
| `options` | List<ProductOption(name, values)> | `options` | `options[]` (up to 5): names with `values` on read; names only on write, the values come from the variants | `variant_options[]` with the same `index` are one option, named by `field_titles` at that index (up to 3) ° | the names and values the variants use (`embed=variants`); `embed=options` is not requested |
| `variants` | List<Variant> | `variants` (the first 250 on `get`, 10 per product on `list`) | `variants[]` | `variations[]`; one synthetic variant when the product has none | `embed=variants` ° |
| `images` | List<Image(url, altText)> | `media` of kind `MediaImage` (the first 20 on `get`, 3 on `list`) | `media[]` with `content_type = IMAGE` (`src`, `alt`); written with `original_source` | `medias[].images.original.url` °; written as URLs only | `detail_image` only; a value on a write is refused |
| `createdAt`, `updatedAt` | Instant | `createdAt`, `updatedAt` | `created_at`, `updated_at` | `created_at`, `updated_at` | `created_date`, `updated_date` |

| Common field (Variant) | Type | Shopify | SHOPLINE global | SHOPLINE Asia | Cafe24 |
| - | - | - | - | - | - |
| `id` | String | `id` | `id` | variation `id`; the product ID for the synthetic variant | `variant_code` |
| `productId` | String | `product.id` | `product_id` | parent | parent `product_no` |
| `sku` | String | `sku` (written as `inventoryItem.sku`) | `sku` | `sku` | `custom_variant_code` |
| `barcode` | String | `barcode` (deprecated in 2026-10) | `barcode` | `barcode` on read; refused on a write (`gtin` is in the extension) | — (refused) |
| `price` | Money | `price`, with the currency of `product.priceRangeV2.minVariantPrice` °; on a write the currency is not sent, and it must be the shop's (`shop { currencyCode }`, read once per store with the first write of a price), else the price is refused | `price`: a text without a currency; the currency is the store's (`GET /merchants/shop.json`, once per store) | `price_sale` when its `dollars` is above zero, else `price` (the product's with `same_price`) ° | product `price` + `additional_amount`; written as the difference |
| `compareAtPrice` | Money | `compareAtPrice` | `compare_at_price` | `price` when `price_sale` is above zero, else `null`; written the same way ° | — (refused) |
| `optionValues` | List<OptionValue(name, value)> | `selectedOptions` | `option1`…`option5` with the product's option names; a variant is therefore read from its product | `variant_option_ids` resolved in the same response; refused on an update | `options[{name, value}]`; refused on a write |
| `inventoryQuantity` | Integer | `inventoryQuantity` | `inventory_quantity` (read only) | `quantity` | `quantity` of the variant in `embed=variants` |

Extension fields (read and write unless marked):

| Extension class | Fields |
| - | - |
| `ShopifyProduct` | `productType`, `templateSuffix`, `seoTitle`, `seoDescription`, `category`; read only: `legacyResourceId`, `onlineStoreUrl`, `moreVariants` |
| `ShopifyVariant` | `tracked`; read only: `inventoryItemId`, `title` |
| `ShoplineGlobalProduct` | `subtitle`, `spu`, `productCategory`, `standardCategoryId` (update only; refused on create); read only: `path`, `rawStatus` |
| `ShoplineGlobalVariant` | `inventoryTracker`, `inventoryPolicy`; read only: `inventoryItemId` |
| `ShoplineAsiaProduct` | `titleTranslations`, `descriptionTranslations`, `summaryTranslations`, `categoryIds`, `samePrice`, `unlimitedQuantity`; read only: `retailStatus`, `rawStatus`, `syntheticVariant` |
| `ShoplineAsiaVariant` | `memberPrice`, `retailPrice`, `cost`, `priceSale`, `gtin`, `preorderLimit`; `mpn` only for a product without variations |
| `Cafe24Product` | **`supplyPrice` (required on create)**, `display`, `selling`, `retailPrice`, `taxType`, `taxRate`, `customProductCode`, `brandCode`, `manufacturerCode`, `supplierCode`, `categoryNos` (create only), `hscode`, `productCondition`, `engProductName`; read only: `productCode`, `shopNo`, `soldOut`, `approveStatus` |
| `Cafe24Variant` | `additionalAmount` (written only when no unified price is set), `useInventory`, `display`, `selling` |

Adapter notes: Shopify creates a product with its options and variants in one `productSet` mutation.
SHOPLINE global sends the option names and derives the values from the variants. SHOPLINE Asia creates a
product with exactly one variant without option values, whose price is required; variations are added with
`variants().create`. Cafe24 takes at most one variant, which gives the price, and makes the variants from the
product's options; a SKU or a `Cafe24Variant` on that variant is a second write after the product exists.
Cafe24 writes a variant price as `additional_amount` = price − product price. A product without variants gets
the platform's default variant (Shopify, SHOPLINE global, Cafe24 °); reading a product always shows at least
one variant.

### 5.5 Inventory

`InventoryLevel(productId, variantId, locationId, available, tracked)` and `Location(id, name)`.

| Common field | Shopify | SHOPLINE global | SHOPLINE Asia | Cafe24 |
| - | - | - | - | - |
| level source | `inventoryItem.inventoryLevels` (the first 50 locations), quantity named `available` | `GET inventory_levels.json` by the `inventory_item_id` of the variant (two requests) | variation or product `quantity`: one level, the total of all warehouses ° | `/products/{no}/variants/{code}/inventories` |
| `locationId` | location ID, **required on write** | location ID, **required on write** | always `null`; a value is refused (per warehouse: the native stock operations) | always `null`; a value is refused |
| `tracked` | `inventoryItem.tracked` | `inventory_tracker` of the variant | not `unlimited_quantity`; `null` on the answer to `set` and `adjust` | `use_inventory = T` |
| `set` | `inventorySetQuantities` (name `available`, reason `correction`) with an idempotency key ° | `POST inventory_levels/set.json` (`inventory_item_id`, `location_id`, `available`) ° | `PUT /products/{id}/update_quantity` or `…/variations/{id}/update_quantity` with `replace: true` ° | `quantity` |
| `adjust` | `inventoryAdjustQuantities` with `@idempotent` and a key ° | `POST inventory_levels/adjust.json` (`available_adjustment`) ° | the same with `replace: false` ° | `quantity_delta` ° |
| `locations` | `locations` | `GET locations/list.json` | `GET /warehouses` by `previous_id` ° | unsupported |

Extensions: `ShopifyInventory` (`idempotencyKey`; read only: `inventoryItemId`), `Cafe24Inventory`
(`safetyInventory`, `inventoryControlType`, `displaySoldout`), `ShoplineAsiaInventory` (read only:
`lockedInventoryCount`, `outOfStockOrderable`).

### 5.6 Order and order line

| Common field | Type | Shopify | SHOPLINE global | SHOPLINE Asia | Cafe24 |
| - | - | - | - | - | - |
| `id` | String | `id` | `id` | `id` | `order_id` |
| `number` | String | `name` | `name` | `order_number` | `order_id` |
| `status` | OrderStatus | `cancelledAt` set→CANCELLED, `closed`→CLOSED, else OPEN | `status`: `open`→OPEN, `cancelled` or `canceled`→CANCELLED °; without a `status`, `cancelled_at` set→CANCELLED; any other value→UNKNOWN; CLOSED is never returned | `temp`, `pending`, `confirmed`→OPEN; `completed`→CLOSED; `cancelled`, `removed`→CANCELLED; any other value→UNKNOWN ° | `canceled`: `T`→CANCELLED; `F`, `M` (partly)→OPEN; any other value→UNKNOWN °; CLOSED is never returned |
| `paymentStatus` | PaymentStatus | `displayFinancialStatus`: the seven equal names one to one; `EXPIRED`→VOIDED; unknown→UNKNOWN | `financial_status`: `unpaid`, `pending`→PENDING; `authorized`; `partially_paid`; `paid`; `partially_refunded`; `refunded`; unknown→UNKNOWN; VOIDED is never returned ° | `order_payment.status`: `pending`→PENDING; `completed`, `refunding`→PAID; `partially_refunded`; `refunded`; `failed`, `expired`→VOIDED; unknown→UNKNOWN ° | `paid`: `T`→PAID, `M`→PARTIALLY_PAID, `F`→PENDING, any other value→UNKNOWN ° |
| `fulfillmentStatus` | FulfillmentStatus | `displayFulfillmentStatus`: `FULFILLED`, `PARTIALLY_FULFILLED` one to one; `UNFULFILLED`, `OPEN`, `PENDING_FULFILLMENT`, `IN_PROGRESS`, `ON_HOLD`, `SCHEDULED`, `REQUEST_DECLINED`→UNFULFILLED; `RESTOCKED`, `FULFILLMENT_NOT_REQUIRED` and unknown→UNKNOWN ° | `fulfillment_status`: `fulfilled`; `partial`; null, empty or the text `null`→UNFULFILLED; unknown→UNKNOWN ° | `order_delivery.status`: `pending`→UNFULFILLED; `shipping`, `shipped`, `arrived`, `collected`, `returning`, `returned`→FULFILLED; unknown→UNKNOWN ° | from the items' `order_status` codes (the 52 codes of report `44`, section 2): none shipped→UNFULFILLED, all that count shipped→FULFILLED, both→PARTIALLY_FULFILLED; an unknown code or no items→UNKNOWN ° |
| `currency` | String | `currencyCode` | `currency` | `currency_iso` | `currency` |
| `subtotal` | Money | `subtotalPriceSet.shopMoney` | `subtotal_price` ° | `subtotal` | `actual_order_amount.order_price_amount` |
| `shippingTotal` | Money | `totalShippingPriceSet.shopMoney` | `total_shipping_price_set.shop_money` (there is no `total_shipping_price`) | `order_delivery.total` (typed as an amount by `spec/overrides.json` °) | `actual_order_amount.shipping_fee` |
| `taxTotal` | Money | `totalTaxSet.shopMoney` | `total_tax` | `total_tax_fee` | `actual_order_amount.tax` |
| `total` | Money | `totalPriceSet.shopMoney` ° | `current_total_price` (there is no `total_price`) ° | `total` ° | `actual_order_amount.payment_amount` ° (`initial_order_amount.payment_amount` is in the extension) |
| `customerId` | String | `customer.id` | `customer.id` | `customer_id` | `member_id` (`null` for guests °) |
| `email` | String | `email` | `email` | `customer_email` | the buyer's `email` from `embed=buyer`, else `member_email` |
| `lines` | List<OrderLine> | `lineItems` (the first 100 on `get`, 5 per order on `list`) | `line_items` | `subtotal_items` | `embed=items` ° |
| `shippingAddress` | Address | `shippingAddress` | `shipping_address` | `delivery_address` | first of `embed=receivers` ° |
| `createdAt` | Instant | `createdAt` | `created_at` | `created_at` | `order_date` |
| `updatedAt` | Instant | `updatedAt` | `updated_at` | `updated_at` | — |
| `cancelledAt` | Instant | `cancelledAt` | `cancelled_at` | — | `cancel_date` |

| Common field (OrderLine) | Shopify | SHOPLINE global | SHOPLINE Asia | Cafe24 |
| - | - | - | - | - |
| `id` | `id` | `id` | `id` | `order_item_code` |
| `productId`, `variantId` | `product.id`, `variant.id` | `product_id`, `variant_id` | `item_id`, `item_variation_key` (the `item_id` for a product without variations) | `product_no`, `variant_code` |
| `sku` | `sku` | `sku` | `sku` | `custom_variant_code` |
| `title` | `title` | `title` | `title_translations[default language]` | `product_name` |
| `quantity` | `quantity` | `quantity` | `quantity` | `quantity` |
| `unitPrice` | `originalUnitPriceSet.shopMoney` | `price` | `item_price` | `product_price` + `option_price` |
| `total` | `discountedTotalSet.shopMoney` ° | computed: `price` × `quantity` − `discount_allocations[].amount` ° | `total` ° | `payment_amount` ° |

`Address(name, company, address1, address2, city, province, postalCode, countryCode, phone)`; SHOPLINE Asia's
`district`, `layer1`–`layer3` and `logistic_codes` and Cafe24's multiple receivers are in the extensions.

Extensions (all read only): `ShopifyOrder` (`displayFinancialStatus`, `displayFulfillmentStatus`, `sourceName`,
`tags`, `note`, `presentmentCurrency`, `moreLines`), `ShoplineGlobalOrder` (`note`, `buyerNote`, `poNumber`,
`companyId`, `companyLocationId`, `rawStatus`, `financialStatus`, `fulfillmentStatus`), `ShoplineAsiaOrder`
(`rawStatus`, `paymentStatus`, `deliveryStatus`, `carrierDeliveryStatus`, `createdBy`, `orderSource`,
`refOrderId`, `invoiceNumber`, `parentOrderId`, `district`, `layer1`, `layer2`, `layer3`, `logisticCodes`),
`ShoplineAsiaOrderLine` (`itemType`, `titleTranslations`), `Cafe24Order` (`orderPlaceId`, `marketId`,
`paymentMethods`, `paymentGatewayNames`, `shippingStatus`, `paid`, `canceled`, `initialOrderAmount`, `shopNo`,
`receivers`), `Cafe24OrderLine` (`orderStatus`, `statusCode`, `claimCode`, `shippingCode`, `trackingNo`).

`OrderQuery` filters: `createdAfter`, `createdBefore`, `updatedAfter`, `updatedBefore`, `status`,
`pageSize`, `cursor`. `cancel(orderId, CancelOrder(reason, restock, notifyCustomer, refund))`; `refund` and
`notifyCustomer` that are not set mean "no". `inventory().get` of a variant that does not exist fails with
`NOT_FOUND` on all four. How each platform reads, lists and cancels:

| | Shopify | SHOPLINE global | SHOPLINE Asia | Cafe24 |
| - | - | - | - | - |
| `createdAfter`, `createdBefore` | search terms `created_at:>='…'`, `created_at:<='…'` ° | `created_at_min`, `created_at_max` (UTC) ° | `created_after`, `created_before` (UTC) ° | `start_date`, `end_date` in Seoul time, in windows of three months less a day, each counted first ° |
| `updatedAfter`, `updatedBefore` | `updated_at:` terms ° | `updated_at_min`, `updated_at_max` ° | `updated_after`, `updated_before` ° | unsupported: an order has no time of change |
| `status` | `status:open`, `closed`, `cancelled` | `status`: OPEN→`open`, CANCELLED→`cancelled`; CLOSED is unsupported | Search Orders with `statuses[]`: OPEN→`pending`, `confirmed`; CLOSED→`completed`; CANCELLED→`cancelled`, `removed` ° | unsupported: the search filters by item codes |
| no filter | no search term: the stored schema gives `status` no default ° | `status=any`, asked once for each of the six combinations of `fulfillment_status` (`unshipped`, `partial`, `shipped`) and `hidden_order` (`false`, `true`), whose documented defaults would leave orders out ° | Get Orders | every window back to `Cafe24App.ordersSince`, or to 2003 when the app names none |
| order of a list | `sortKey: CREATED_AT, reverse: true`: newest first (Shopify's default is `PROCESSED_AT`, oldest first) | `sort_condition=order_at:desc` in each of the six parts: a page is newest first, the list as a whole is not ° | newest first (`sort_by` default `desc`) ° | the windows newest first; inside a window Cafe24's own order, because its search has no sort parameter |
| `get` | `order(id)` | `GET orders.json?ids=&status=any`, one combination after the other until the order is found (there is no operation for one order) ° | `GET /orders/{id}` | `GET /orders/{id}` with `embed=items,receivers,buyer` |
| `cancel` | `orderCancel` with `restock` and `reason` (one of Shopify's six names, else `OTHER` with the text as `staffNote`); the order of `jobResult`, else one read ° | `POST orders/{id}/cancel.json` (`cancel_reason`, `restock`, `email`, `refund_type`) ° | `cancelOrder`, then `getOrder`; the platform restocks, `restock = false` is refused ° | `POST /orders/{id}/cancellation` (`status=canceled`, `payment_gateway_cancel`, `recover_inventory`), then a read ° |
| `cancel`: refund | always sent: `refundMethod.originalPaymentMethodsRefund` = `true` only with `refund = true` (the deprecated `refund` argument is not used); an authorized payment is voided either way ° | always sent: `refund_type` = `OriginalPayment Refund` with `refund = true`, else `Manual`, which moves no money; the API has no value for "no refund", and without the field a PayPal payment is refunded ° | always sent: `refund_order` = `true` only with `refund = true` (the platform's default is `true`) ° | always sent: `payment_gateway_cancel` = `T` only with `refund = true` ° |
| `cancel`: message to the customer | always sent: `notifyCustomer` = `true` only when asked | always sent: `email` = `true` only when asked ° | always sent: `mail_notify` = `true` only when asked (the platform's default is `true`) ° | no switch: `notifyCustomer = true` is refused |

### 5.7 Fulfillment

`Fulfillment(id, orderId, status, trackingNumber, trackingCompany, trackingUrl, lines, createdAt)`;
`CreateFulfillment(lines /* empty: everything unshipped */, trackingNumber, trackingCompany, trackingUrl,
notifyCustomer)`.

| | Shopify | SHOPLINE global | SHOPLINE Asia | Cafe24 |
| - | - | - | - | - |
| Object | `Fulfillment` (the first 10 of an order) | `orders/{id}/fulfillments` | none; the order's one delivery once it has left `pending` | shipment (`shipping_code`) |
| `create` | the adapter reads the order's fulfillment orders, then one `fulfillmentCreate`; what is fulfilled must be at one location ° | `POST orders/{id}/fulfillments.json`; without lines no `line_items` are sent, which ships what is left ° | `PATCH /orders/{id}/order_delivery_status` with `shipped`; whole order only. With tracking data first `PATCH /orders/{id}`: two writes, the one sequence of writes of the unified API ° | `POST /orders/{id}/shipments` with `status=shipping`; **requires `Cafe24Fulfillment.shippingCompanyCode` and a tracking number** ° |
| `id` | `id` | `id` | the order ID | `shipping_code` |
| tracking | `trackingInfo[0]` (`number`, `company`, `url`) | read from `tracking_info_list[0]`, else the single fields; written as `tracking_info_list` with one entry ° | written as `tracking_number`, `tracking_url`, `delivery_provider_name`; read from `delivery_data` ° | `tracking_no`; the carrier is the code of the extension; `trackingCompany` and `trackingUrl` are `null` on read, and `trackingUrl` is refused on a write |
| `updateTracking` | `fulfillmentTrackingInfoUpdate`, which replaces the whole tracking info: the fulfillment is read first when a field is unset ° | `POST …/update_tracking.json`; a tracking number is required; `notifyCustomer = true` is refused | `PATCH /orders/{id}`; `notifyCustomer = true` is refused | `PUT /orders/{id}/shipments/{code}`; **requires the extension's code and a tracking number**; `notifyCustomer = true` is refused |
| line selection | yes; a quantity is optional | yes; a quantity is required and the line ID is a whole number ° | no: `lines` is refused (a `ValidationException` on `lines`) | whole order items (`order_item_code[]`): a quantity is refused |
| message to the customer on `create` | always sent: `notifyCustomer` = `true` only when asked | always sent: `notify_customer` = `true` only when asked ° | always sent: `mail_notify` = `true` only when asked ° | no switch: `notifyCustomer = true` is refused |
| status | `SUCCESS`→FULFILLED, any other→UNKNOWN | `success`→FULFILLED, any other→UNKNOWN ° | `pending`→UNFULFILLED; `shipping`, `shipped`, `arrived`, `collected`→FULFILLED; any other→UNKNOWN ° | `standby`→UNFULFILLED; `shipping`, `shipped`→FULFILLED; mixed→PARTIALLY_FULFILLED ° |

Extensions: `ShopifyFulfillment` (read only: `status`, `displayStatus`), `ShoplineGlobalFulfillment` (read only:
`name`, `rawStatus`, `shipmentStatus`), `ShoplineAsiaFulfillment` (read only: `deliveryStatus`,
`carrierDeliveryStatus`, `deliveryOptionId`, `deliveryPlatform`), `Cafe24Fulfillment`
(**`shippingCompanyCode`**, `carrierId`; read only: `status`). A cancelled shipment has no unified status: it
reads as UNKNOWN on every platform, with the raw value in the extension.

### 5.8 Customer

`Customer(id, email, phone, fullName, firstName, lastName, defaultAddress, createdAt, updatedAt)`.
`firstName` and `lastName` are `null` where the platform has one name field.

| Common field | Shopify | SHOPLINE global (`v20260901`) | SHOPLINE Asia | Cafe24 |
| - | - | - | - | - |
| `id` | `id` | `id` | `id` | `member_id` |
| `email` | `defaultEmailAddress.emailAddress` on read; `email` on a write | `email` | `email` | `customersprivacy.email` |
| `phone` | `defaultPhoneNumber.phoneNumber` on read; `phone` on a write | `phone` | `mobile_phone` when the customer has one, else `phone`, else the last of `phones` °; written as `phone` with the extension's `phoneCountryCode` | `customersprivacy.cellphone` |
| `fullName` | `displayName`; cannot be set (Shopify derives it) | first and last name joined on read; alone it is refused on a write | `name`; on a write `fullName`, or the two names joined | `customersprivacy.name` |
| `firstName`, `lastName` | `firstName`, `lastName` | `first_name`, `last_name` | — | — |
| `defaultAddress` | `defaultAddress`; on create through the deprecated `addresses` °; refused on update | `default_address`; on create one entry of `addresses[]` marked `default`; refused on update ° | the first of `delivery_addresses` °; refused on update | the member's address fields |
| `createdAt`, `updatedAt` | `createdAt`, `updatedAt` | `created_at`, `updated_at` | `created_at`, `updated_at` | `created_date`, — |

Cafe24: `get` is one request, `GET /customersprivacy/{member_id}`, which carries the personal data and the
fields of `Cafe24Customer`, and needs the scope `mall.read_privacy`; `list` is `GET /customersprivacy` by
`since_member_id` and returns general members only (the default of `member_authority` °); `create` and `update`
are unsupported. SHOPLINE Asia's welcome message for a created customer is switched off
(`send_notification = false`) unless the request carries `ShoplineAsiaCustomer.sendWelcome = true` °.

Extensions: `ShopifyCustomer` (`tags`, `note`; read only: `numberOfOrders`, `amountSpent`),
`ShoplineGlobalCustomer` (`note`, `tags`, `acceptsMarketing`; read only: `state`, `ordersCount`, `totalSpent`,
`currency`), `ShoplineAsiaCustomer` (**`phoneCountryCode`, required on an update that sets `phone`**, `tags`,
`memo`, `member`, `sendWelcome` (create only); read only: `mobilePhoneVerified`, `membershipTierId`, `creditBalance`, `memberPointBalance`,
`blacklisted`, `localeCode`, `refUserId`), `Cafe24Customer` (read only: `groupNo`, `totalPoints`,
`availablePoints`, `availableCredits`, `memberAuthentication`).

### 5.9 Webhook topics

| Unified topic | Shopify | SHOPLINE global | SHOPLINE Asia | Cafe24 event |
| - | - | - | - | - |
| `ORDER_CREATED` | `orders/create` | `orders/create` | `order/create` | 90023 |
| `ORDER_UPDATED` | `orders/updated` | `orders/updated` (`orders/update` is also read) ° | `order/update`, `order_delivery/status_update` | 90024, 90025, 90064 |
| `ORDER_PAID` | `orders/paid` | `orders/paid` ° | `order_payment/complete` | — |
| `ORDER_CANCELLED` | `orders/cancelled` | `orders/cancelled` ° | `order/cancel` | 90026 |
| `ORDER_FULFILLED` | `orders/fulfilled` | `orders/fulfilled` ° | — (`subscribe` refuses the topic: a `ValidationException` on `topic`) | — |
| `PRODUCT_CREATED` / `_UPDATED` / `_DELETED` | `products/create`, `/update`, `/delete` | `products/create`, `/update`, `/delete` ° | `product/create`, `/update`, `/remove` | 90001, 90002, 90003 |
| `CUSTOMER_CREATED` / `_UPDATED` / `_DELETED` | `customers/create`, `/update`, `/delete` | `customers/create`, `/update`, `/delete` ° | `user/…` on merchant webhooks (what `subscribe` uses), `customer/…` on app webhooks: `create`, `update`, `remove` ° | 90032, 90080, 90147 |
| `INVENTORY_UPDATED` | `inventory_levels/update` | `inventory_levels/update` ° | `product/inventory_update`: mapped on a delivery; it cannot be subscribed to with Create Webhook ° | 90075 |
| `APP_UNINSTALLED` | `app/uninstalled` | `apps/installed_uninstalled` with `operate = UNINSTALL`; an install arrives as UNKNOWN ° | `application/uninstall`: mapped on a delivery; it cannot be subscribed to ° | 90077 |

Every other topic arrives with `unifiedTopic() == UNKNOWN` and its raw `topic()`. Subscription: Shopify by
`webhookSubscriptionCreate` (`WebhookSubscription.platformTopic` is the enum name, `ORDERS_CREATE`; a delivery
names `orders/create`); SHOPLINE global by `POST webhooks.json` with the pinned `api_version`; SHOPLINE Asia
by `POST /webhooks` with one topic (the address must already answer the verification handshake; a webhook made
natively with several topics lists as one subscription per topic; the list is read 50 webhooks a request by
`page`, the one list of the adapter that pages so); Cafe24
is configured in the Developer Center only, so `subscribe`, `unsubscribe` and `list` are unsupported there and
the native client offers the reception switch and the delivery log.

### 5.10 Capabilities and partial support

```java
public interface Capabilities {
    boolean supports(Capability capability);
    CapabilitySupport describe(Capability capability);   // supported, note, requiredExtension (a class or null)
}
```

`Capability` has one constant per unified operation. The table is fixed per adapter and answered without a
request. Calling an unsupported operation returns a `Mono` or `Flux` that fails with
`UnsupportedCapabilityException` (platform, capability, and what to use instead); nothing is sent. A missing
OAuth scope is not a capability question: it surfaces as `PERMISSION` at call time.

Y = supported; N = unsupported; Y¹ = supported with a required extension field; Y² = supported with a limit named
in `describe`. The table is the four capability tables of the code at the end of Task `X2`
(`ShopifyCommerceClient.CAPABILITIES`, `ShoplineGlobalCapabilities.TABLE`,
`ShoplineAsiaCommerceClient.CAPABILITIES`, `Cafe24Capabilities.TABLE`); `53-decisions-applied.md` has the notes
that changed in full, `50-cross-platform-review.md` the others.

| Capability | Shopify | SHOPLINE global | SHOPLINE Asia | Cafe24 |
| - | - | - | - | - |
| `PRODUCT_GET` | Y² (first 250 variants, 20 images) | Y | Y | Y |
| `PRODUCT_LIST` | Y² (20 a page; 10 variants, 3 images each) | Y | Y | Y |
| `PRODUCT_CREATE` | Y² (store currency) | Y² (store currency; 5 options) | Y² (one variant, no options; store currency) | Y¹ `Cafe24Product.supplyPrice` (at most one variant) |
| `PRODUCT_UPDATE`, `_DELETE` | Y | Y | Y | Y |
| `VARIANT_LIST`, `VARIANT_GET` | Y | Y² (read from the product) | Y² (read from the product) | Y |
| `VARIANT_CREATE` | Y² (store currency) | Y | Y² (one to three option values) | N (variants come from the product's options) |
| `VARIANT_UPDATE` | Y² (store currency) | Y | Y² (no barcode, no option values) | Y |
| `VARIANT_DELETE` | Y | Y | Y | Y |
| `INVENTORY_GET` | Y² (first 50 locations) | Y | Y² (one level, the total) | Y² (one level, no locations) |
| `INVENTORY_SET`, `INVENTORY_ADJUST` | Y² (`locationId` required) | Y² (`locationId` required) | Y² (a `locationId` is rejected) | Y² (a `locationId` is rejected) |
| `LOCATION_LIST` | Y | Y | Y | N |
| `ORDER_GET` | Y² (first 100 lines) | Y² (one to six requests) | Y | Y |
| `ORDER_LIST` | Y² (20 a page; 5 lines each; newest first; 60 days without `read_all_orders`) | Y² (`CLOSED` cannot be filtered; six parts, newest first inside each) | Y | Y² (`updatedAfter`, `updatedBefore`, `status` unsupported; date windows back to `ordersSince` or 2003; not sorted inside a window) |
| `ORDER_CANCEL` | Y² (refund only when asked) | Y² (refund only when asked, else `Manual`) | Y² (refund only when asked; always restocks) | Y² (payment gateway cancel only when asked; no notification) |
| `FULFILLMENT_LIST` | Y² (first 10) | Y | Y² (one per order) | Y |
| `FULFILLMENT_CREATE` | Y² (one location) | Y² (a line needs a quantity) | Y² (whole order only; two requests with tracking data) | Y¹ `Cafe24Fulfillment.shippingCompanyCode` |
| `FULFILLMENT_UPDATE_TRACKING` | Y | Y² (number required; no notification) | Y² (no notification) | Y¹ `Cafe24Fulfillment.shippingCompanyCode` |
| `CUSTOMER_GET` | Y | Y | Y | Y² (scope `mall.read_privacy`) |
| `CUSTOMER_LIST` | Y² (199 a page) | Y | Y | Y² (scope `mall.read_privacy`) |
| `CUSTOMER_CREATE` | Y² (`fullName` cannot be set) | Y² (`fullName` not alone) | Y² (one name field; welcome message only with `sendWelcome`) | N |
| `CUSTOMER_UPDATE` | Y² (no `fullName`, no `defaultAddress`) | Y² (no `fullName` alone, no `defaultAddress`) | Y² (a phone needs its country code; no `defaultAddress`) | N |
| `CUSTOMER_DELETE` | Y | Y | Y | Y |
| `WEBHOOK_LIST` | Y | Y | Y² (one subscription per topic of a webhook) | N |
| `WEBHOOK_SUBSCRIBE` | Y | Y | Y² (handshake; three topics are rejected) | N |
| `WEBHOOK_UNSUBSCRIBE` | Y | Y | Y | N |
| `STORE_GET` | Y | Y | Y² (no time zone unless the application configures one) | Y |

A filter that a platform cannot apply on its server fails with `UnsupportedCapabilityException` naming the
filter. The adapter never filters on the client and never ignores a filter silently: both would return wrong
pages without telling the caller. Every other restricted case of a Y² row (a second variant, a line, a topic, a
location, a currency) is a value of the request and fails with a `ValidationException` that names the field.

Cafe24 only: `cafe24.adapter(shopNo)` gives an adapter whose clients work on one shop of a mall, also for the
operations that take only IDs; `cafe24.adapter()` stays on shop 1.

### 5.11 The caller's view

Create a product with platform extensions. The same request works on any platform; each adapter reads its own
extension and ignores the others.

```java
CreateProduct request = CreateProduct.builder()
        .title("Linen shirt")
        .descriptionHtml("<p>Washed linen.</p>")
        .status(ProductStatus.DRAFT)
        .variant(CreateVariant.builder().sku("LS-01").price(Money.of("39000", "KRW")).build())
        .extension(Cafe24Product.builder().supplyPrice(new BigDecimal("21000")).taxType("A").build())
        .extension(ShopifyProduct.builder().productType("Shirts").build())
        .build();

Mono<Product> created = client.products().create(request);
```

List orders with pagination, the same code for two platforms:

```java
Flux<Order> ordersSince(CommerceClient client, Instant since) {
    return client.orders().listAll(OrderQuery.builder().createdAfter(since).pageSize(100).build());
}

ordersSince(commerce.client(StoreRef.of(Platform.SHOPIFY, "acme.myshopify.com")), since);
ordersSince(commerce.client(StoreRef.of(Platform.CAFE24, "acmemall")), since);

// or one page at a time
Mono<Page<Order>> first = client.orders().list(query);
Mono<Page<Order>> second = first.flatMap(p -> client.orders().list(query.withCursor(p.nextCursor())));
```

Read an extension from a response:

```java
order.extension(Cafe24Order.class)                       // Optional: empty for an order of another platform
     .map(Cafe24Order::orderPlaceId)
     .ifPresent(place -> log.info("ordered through {}", place));
```

Check a capability:

```java
if (client.capabilities().supports(Capability.WEBHOOK_SUBSCRIBE)) {
    client.webhooks().subscribe(WebhookTopic.ORDER_CREATED, URI.create("https://app.example/webhooks/…")).block();
}
CapabilitySupport create = client.capabilities().describe(Capability.PRODUCT_CREATE);
create.requiredExtension();                              // Cafe24: Optional[Cafe24Product.class]
```

Drop to a native call, from a client or from a unified object (its `store()` and `id()` are the native ones):

```java
Cafe24AdminApi cafe24Api = client.unwrap(Cafe24AdminApi.class);
cafe24Api.orders().getOrderReceivers(GetOrderReceiversRequest.builder().orderId(order.id()).build());

ShopifyAdminClient admin = commerce.client(product.store()).unwrap(ShopifyAdminClient.class);
admin.execute(AdminMutations.productPublish(product.id(), publications));
```

`unwrap` with a type the platform does not have throws `IllegalArgumentException` naming the types it has.

## 6. The extension mechanism

### 6.1 Types

In `core.extension`:

```java
public interface PlatformExtension { Platform platform(); }

public interface ProductExtension     extends PlatformExtension {}
public interface VariantExtension     extends PlatformExtension {}
public interface InventoryExtension   extends PlatformExtension {}
public interface OrderExtension       extends PlatformExtension {}
public interface OrderLineExtension   extends PlatformExtension {}
public interface FulfillmentExtension extends PlatformExtension {}
public interface CustomerExtension    extends PlatformExtension {}
public interface RequestScopeExtension extends PlatformExtension {}   // accepted by every request and query
```

- A platform module has at most one class per platform and entity: `Cafe24Product implements ProductExtension`.
  The same class is used on create, on update and on read, which is the form the owner asked for
  (`CreateProduct…extension(Cafe24Product…)`, `product.extension(Cafe24Product.class)`).
- The builder method is typed by entity: `CreateProduct.Builder.extension(ProductExtension)`. Attaching a
  `Cafe24Order` to a product request does not compile.
- Every unified entity has `<E extends PlatformExtension> Optional<E> extension(Class<E> type)`.
- `RequestScopeExtension` is for values that belong to the call, not to an entity. The only one in 2.0 is
  `Cafe24Shop.of(shopNo)`.
- Extension classes are immutable with a builder; all fields are nullable; read-only fields have no builder
  method.

Rejected: a string-keyed map (the owner excluded it); separate request and response classes per platform and
entity (twice the classes for the same fields); a generic type parameter on `Product` (`Product<Cafe24Product>`
spreads the platform through all unified code, which the unified API exists to avoid).

### 6.2 Validation of a request extension

Done by the adapter when the operation is called, before any HTTP request:

| Case | Result |
| - | - |
| The extension belongs to another platform | **Ignored.** `CommerceListener.onExtensionIgnored` is called. This is what lets one request serve several platforms. |
| Two extensions of the same platform and entity on one request | The builder throws `IllegalArgumentException`. |
| A field the operation requires is missing (`Cafe24Product.supplyPrice` on create), or the whole extension is missing | `ValidationException` with a field error that names the extension class and field. Nothing is sent. |
| A value is outside what the platform accepts and the adapter knows the rule (length, enum letter) | The same. |
| A common field that the platform cannot take (a `locationId` on Cafe24, `ARCHIVED` on Cafe24) | The same. The adapter never drops a common field silently. |

Rejected for the first row: failing on a foreign extension. Every multi-platform caller would then need a branch
per platform around the builder. The cost of ignoring is that an extension of the wrong SHOPLINE module is
dropped without an error; the listener call and the two distinct class prefixes are the guard.

### 6.3 Response extensions without extra requests

- The adapter's read request asks for the extension's fields in the same call that fetches the common fields: a
  REST resource already contains them; Cafe24 uses `embed` on the same request; Shopify adds the fields to the
  GraphQL selection.
- An extension holds only fields that the same response contains. A value that needs a second request (Cafe24's
  brand name, a Shopify metafield list) is not an extension field; it is read through the native client.
- On Shopify, extension fields are limited to scalar and enum fields and single objects of fixed cost, so a list
  query at the maximum page size still passes the 1,000-point limit. The generated cost estimate is asserted in
  the adapter's tests.
- The extension is always present on an entity that comes from its platform; it is not an option to switch on.

### 6.4 Serialisation

A unified entity or request can be written and read with the SDK's mapper, for an application's cache or queue.
This JSON is the SDK's own form, not any platform's.

```json
{ "id": "128", "title": "Linen shirt", "status": "DRAFT",
  "extensions": { "cafe24": { "supplyPrice": "21000.00", "productCode": "P000000T" } } }
```

The key is the platform (`shopify`, `shopline-global`, `shopline-asia`, `cafe24`). Each platform module declares
its extension classes through a `ServiceLoader` entry (`ExtensionTypes`); the mapper uses the key and the entity
type to find the class. When the module is not on the classpath, the value is kept as an `OpaqueExtension`
(platform key and JSON tree) and written back unchanged.

## 7. Migration of the existing Shopify code

### 7.1 What moves where

Paths are under `src/main/java/com/shopify/sdk/` today.

| Today | In 2.0 | Change |
| - | - | - |
| `client/HttpClientConfig`, `HttpClientService`, `ShopifyHttpRequest`, `ShopifyHttpResponse` | `core.http` | Rewritten on Reactor Netty without `WebClient` (2.2) |
| `client/graphql/GraphQLClient`, `GraphQLRequest`, `GraphQLResponse` | `core.http` (`GraphQlInvoker`) | Same behaviour; Shopify's throttle code handling moves to `ShopifyCostThrottle` and its `RetryPolicy` |
| `client/graphql/GraphQLOperationInspector`, `GraphQLRetryPolicy` | `core.http`; the idempotency-key detection in `shopify` | The rule becomes the core `RetryPolicy` (3.4) |
| `client/rest/RestClient`, `RestClientImpl` | `core.http` (`RestInvoker`) and `shopify` (`ShopifyRestClient`, generic) | Typed REST services are gone |
| `retry/*`, `ratelimit/*` | `core.http` (`RetryPolicy`, `LeakyBucketThrottle`, `RateLimitedException`) | Keyed per store, on by default |
| `auth/ShopifyOAuth`, `JwtTokenValidator`, `AccessTokenResponse`, `JwtClaims` | `shopify.auth` | Plus token exchange, refresh, client credentials |
| `session/*` | `shopify.session` | Unchanged |
| `webhook/WebhookProcessor`, `WebhookEvent`, `WebhookHandler`, handlers | `core.webhook` (types) and `shopify.webhook` (verifier) | Byte-based verification unchanged |
| `webhook/WebhookController` | `spring-boot-starter` | One endpoint per platform; the `/stats/reset` endpoint is removed |
| `config/ShopifyAutoConfiguration`, `ShopifyConfiguredCondition`, `ShopifyProperties`, `JacksonConfiguration` | `spring-boot-starter` | Prefix `commerce.shopify.*`; same activation rule |
| `config/ShopifyObjectMapper` | `core.json` (`CommerceJson`) | Unknown enum values no longer `null` |
| `exception/*` | `core.error` | Section 3.6 |
| `monitoring/*` | removed | Replaced by `CommerceListener` |

### 7.2 What is deleted, and what replaces it

| Deleted | Replaced by |
| - | - |
| 535 files under `model/**` | Generated types of Admin and Storefront 2026-10 |
| 69 files under `service/**` with their 279 GraphQL documents | Generated operations; for the unified domains, the Shopify adapter |
| `webhook/WebhookEventType` | The generated topic enum and `WebhookTopic` |
| `model/common/ApiVersion`, the two `collectionCreate` documents chosen by version | One pinned version per release |
| The REST services (`DiscountService`, `DraftOrderService`, `GiftCardService`, `LocationService`, `ScriptTagService`, `FulfillmentService`, `rest/*`) and 22 REST-shaped models | The generic REST client. Billing moves to the generated `appSubscriptionCreate` and `appPurchaseOneTimeCreate` |
| Every `@Deprecated` method of `02-service-logic.md` section 6 | Nothing; listed in the changelog with the native operation to call |
| `ShopifyApi.java` (the facade) | `Shopify` and `CommerceClient` |
| Dependencies `okhttp` (main), `graphql-java`, `graphql-java-extended-scalars`, `bcprov`, `commons-lang3`, the web, webflux and validation starters | Removed from the published modules where nothing imports them any more; `T0` and `T1a` decide each by compiling |

Convenience logic that generation does not produce and where it goes: the idempotency key of
`adjustInventoryQuantities` → the Shopify adapter and the generated `ReplaySafety` flag; reshaping GraphQL
responses into REST-shaped classes → gone with those classes; `getMenuByHandle`, the fallbacks of deprecated
methods → dropped and named in the changelog. The four open review findings (5, 10, 11, 14) disappear with the
services they are in; finding 10's cause is fixed by the rule "`get` returns empty".

### 7.3 Behaviour that must survive, and the tests that prove it

| Behaviour | Where it lives in 2.0 | Tests that move with it and keep their assertions |
| - | - | - |
| Retry rules for mutations (finding 1) | `core.http.RetryPolicy`, `ReplaySafety` | `MutationReplayIntegrationTest`, `GraphQLClientTest`, `GraphQLRetryPolicyTest`, `RestClientRetryPolicyTest`, `GraphQLOperationInspectorTest`, `ThrottlingIntegrationTest` |
| Webhook verification over raw bytes (finding 2) | `shopify.webhook`, starter endpoint | `WebhookControllerTest`, `WebhookProcessorTest`, `WebhookIntegrationTest` |
| The SDK's own mapper | `core.json`, starter bean | `JacksonConfigurationTest` (the enum case is updated to the new constant) |
| Conditional auto-configuration (finding 7), no `@EnableScheduling` (finding 6) | starter | `ShopifyAutoConfigurationRegistrationTest`, `SessionCleanupSchedulingTest`, `ShopifyPropertiesBindingTest` with the new prefix |
| Rate limiter deadline and capacity (finding 9), jitter cap (finding 12), no wall-clock upper bounds (finding 13) | `core.http` | `RateLimiterTest`, `RateLimitServiceTest`, `RetryServiceTest` |

### 7.4 Keeping the 160 unit and 125 integration tests meaningful

The counts will change, because 69 services and their tests lose their subject. The rule is that no test
disappears without a recorded reason. `SH-AD` writes a ledger (`claudedocs/2x-test-ledger.md`) with one row per
existing test class and one of three fates:

| Fate | Applies to | What happens |
| - | - | - |
| **Moved** | Transport, retry, throttle, auth, session, webhook, configuration tests (the table in 7.3 and `ShopifyOAuthTest`, `InMemorySessionStoreTest`, `SessionManagerTest`) | New package and module, same assertions. `T0` moves them; `T1a` keeps them green through the transport rewrite. |
| **Re-targeted** | Tests of services in the unified domains (`ProductServiceTest`, `OrderServiceTest`, `InventoryServiceTest`; `Product`, `Order`, `Customer`, `Fulfillment`, `Inventory`, `Webhook`, `UserErrors`, `ResponseMapping` integration tests) | The behaviour they assert on the wire (the `productCreate` variables, the `@idempotent` directive and key, the `orderCancel` variables, `fulfillmentCreate`, user errors becoming exceptions) is asserted on the Shopify adapter, as the recorded-request half of the contract scenarios (section 8). Their response fixtures become adapter fixtures. |
| **Replaced** | Tests of services outside the unified domains (billing, discount, metafield, collection, storefront, deprecated methods) | The hand-written documents they checked no longer exist. In their place: generator tests (every generated operation's document validates against the committed schema; the generated sources compile) and deserialisation tests that read the existing `src/test/resources/fixtures/admin-graphql` and `storefront` files into the generated types. |

Evidence for the migration: the ledger has no row without a fate; every test named in 7.3 exists and passes in
its new place; `queries2.py`'s job is taken over by the generator test.

## 8. Testing

### 8.1 Levels

| Level | Where | What |
| - | - | - |
| Unit | every module | Retry and throttle rules in virtual time, cursor codecs, mappers, extension validation, the canonical JSON of SHOPLINE Asia against the documented test vector |
| Transport | `core`, platform modules | MockWebServer: headers, signing, token refresh (including two concurrent callers and one refresh), throttling, error decoding from fixture bodies |
| Generation | `build-logic`, platform modules | Normaliser on a synthetic spec with every known defect; generated code compiles; names are stable across two runs; GraphQL documents validate against the schema |
| Contract | `core` test fixtures, run in each platform module | The same scenario against every adapter (8.2) |
| Live | each platform module | The contract scenarios and the "confirm with a live store" checks against a real store (8.4) |

### 8.2 Contract tests

The contract kit is the test-fixtures source set of `core` (Gradle `java-test-fixtures`), so no extra module is
published. It contains abstract JUnit classes, one per domain (`ProductContract`, `VariantContract`,
`InventoryContract`, `OrderContract`, `FulfillmentContract`, `CustomerContract`, `WebhookSubscriptionContract`,
`WebhookReceiveContract`, `StoreContract`, `PagingContract`, `ErrorContract`). Each scenario is written once
against `CommerceClient`:

```java
public abstract class ProductContract {
    protected abstract ContractBackend backend();          // supplied by the platform module

    @Test void createThenGetReturnsTheSameProduct() {
        CommerceClient client = backend().client();
        Product created = client.products().create(backend().sample(CreateProduct.class)).block();
        Product read = client.products().get(created.id()).block();
        assertThat(read.title()).isEqualTo(created.title());
        backend().verifyRecordedRequests("product-create-get");   // mock mode only
    }
}
```

- A platform module has one small subclass per contract (`Cafe24ProductContractTest extends ProductContract`)
  and one `ContractBackend`.
- A scenario first asks `capabilities()`. For an unsupported operation it asserts that the call fails with
  `UnsupportedCapabilityException` and that no request was sent. So the capability table of 5.10 is tested, not
  only documented.
- `sample(...)` returns a request that is valid for the platform, including its required extension.
- In mock mode the backend serves fixture responses and then compares the requests the adapter sent with the
  expected ones (method, path, the relevant headers, JSON body or GraphQL variables).

### 8.3 Fixtures

`<module>/src/test/resources/contract/<scenario>/` holds numbered pairs `01-request.json`, `01-response.json`,
and a `source.txt` that says where each response comes from: `docs <URL> <date>` or `live <date>`.

- Until real stores exist, responses are the examples of the documentation and of the committed specs.
- When a store is available, `-Pcommerce.record=true` runs the scenarios live and rewrites the response files,
  after a scrubber has replaced tokens, e-mail addresses, phone numbers, names and addresses. A recorded fixture
  is reviewed by a person before it is committed.
- The existing Shopify fixtures (`src/test/resources/fixtures/admin-graphql`, `rest`, `storefront`) are reused.

### 8.4 The live profile

- Live tests are the same contract classes with a live `ContractBackend`, plus one class per platform with the
  checks of 8.5. They carry the JUnit tag `live` and run only in the task `liveTest` of each platform module,
  never in `test` or `check`.
- **Switched on by configuration:** a platform's live tests run when its credentials are present and are
  reported as skipped when they are not.

| Platform | Environment variables (or the same keys in the Git-ignored file `live-test.properties`) |
| - | - |
| Shopify | `COMMERCE_LIVE_SHOPIFY_STORE`, `_CLIENT_ID`, `_CLIENT_SECRET`, `_ACCESS_TOKEN`, `_REFRESH_TOKEN` |
| SHOPLINE global | `COMMERCE_LIVE_SHOPLINE_GLOBAL_STORE`, `_APP_KEY`, `_APP_SECRET`, `_ACCESS_TOKEN` |
| SHOPLINE Asia | `COMMERCE_LIVE_SHOPLINE_ASIA_ACCESS_TOKEN`, `_CLIENT_ID`, `_CLIENT_SECRET`, `_REFRESH_TOKEN`, `_USER_AGENT` |
| Cafe24 | `COMMERCE_LIVE_CAFE24_MALL`, `_CLIENT_ID`, `_CLIENT_SECRET`, `_ACCESS_TOKEN`, `_REFRESH_TOKEN`, `_WEBHOOK_KEY` |

- Scenarios that write run only when `COMMERCE_LIVE_<PLATFORM>_ALLOW_WRITES=true`. Everything they create has
  the prefix `sdk-contract-` in its title or code and is deleted at the end of the scenario.
- Rotating tokens (Cafe24, Shopify, SHOPLINE Asia) are written back to `live-test.properties` after each run, so
  the next run still has a valid refresh token. In CI the live task is not run until the owner decides where
  such tokens may be stored (question 11).
- Adding a live test for a new scenario is: write the scenario once in the contract class. It then runs in mock
  mode for all four adapters and live for every configured platform.

### 8.5 Confirm with a live store

Each item is one named live test, and each is isolated behind one interface or one constants class, so a
different answer changes one small file.

| # | Question | Isolated in | Platform |
| - | - | - | - |
| L1 | Webhook signature encoding: base64 or hex | `ShoplineGlobalWebhookVerifier` | SHOPLINE global |
| L2 | The canonical-JSON signature on a real delivery; whether staff-token webhooks are unsigned; the handshake | `ShoplineAsiaWebhookVerifier` | SHOPLINE Asia |
| L3 | What the rate bucket is counted per; whether `Retry-After` is always sent | `Cafe24Throttle` | Cafe24 |
| L4 | `limit` and `offset` caps of the Admin lists; the default and maximum date range of an order search | `Cafe24PagingLimits` | Cafe24 |
| L5 | Real error bodies, especially 401 and 403 | the four `ErrorDecoder`s | all |
| L6 | Whether Admin GraphQL answers introspection | `spec/` of `shopline-global` | SHOPLINE global |
| L7 | `per_page` maximum; what the 20 per second is counted per; behaviour without `User-Agent`; whether `state` is returned by the OAuth server | `ShoplineAsiaPagingLimits`, `ShoplineAsiaThrottle`, `ShoplineAsiaAuth` | SHOPLINE Asia |
| L8 | Money: `dollars` against `cents` for TWD and HKD | `ShoplineAsiaMoney` | SHOPLINE Asia |
| L9 | Required fields on product creation; whether `v20261201` is stable; old-token validity after refresh | adapter mappers, `ShoplineGlobalAuth` | SHOPLINE global |
| L10 | The key of the app-launch HMAC; the time zone of token expiry fields; whether `POST /admin/orders` is callable | `Cafe24Auth`, `overrides.json` | Cafe24 |
| L11 | Query cost of the adapter's list queries; a throttled response with and without `extensions.cost`; token exchange and refresh of an expiring offline token | `ShopifyCostThrottle`, `ShopifyAuth` | Shopify |
| L12 | Every "?" cell of section 5 that the committed spec did not settle | adapter mappers | all |

## 9. Implementation plan

Each Task is one worker in one Git worktree. "Owns" lists the only paths the Task may edit. Two Tasks that are
marked parallel own disjoint paths. Shared files are created once by `T0` and are not edited again until `REL`:
`settings.gradle`, the root `build.gradle`, `gradle.properties`, `.gitignore`, the starter's
`AutoConfiguration.imports`.

### 9.1 Foundation (must land first)

| Task | Scope | Owns | Depends on | Evidence |
| - | - | - | - | - |
| **T0** Module split | `settings.gradle` with the six modules and `build-logic`; convention plugins for Java 17, tests, the `integrationTest` and `liveTest` tasks, publishing with the new coordinates; a `build.gradle` per module. All existing main and test code moves into `shopify/` (Spring-bound classes and their tests into `spring-boot-starter/`) with the package renamed to `io.github.astroryan.commerce.shopify`. No behaviour change. The `shopify` module keeps its Spring dependencies for now, because the legacy services are Spring beans; they go when `SH-AD` deletes the services. The starter's imports file names four auto-configuration classes; the three new ones are created with their `@ConditionalOnClass` and no beans, so that later Tasks never edit the shared file. `.gitignore` gains `live-test.properties`. | everything, once | — | `./gradlew build` passes; `test` reports 160 passed and `integrationTest` 125 passed, as in `05-review-fixes.md`; `publishToMavenLocal` produces six artifacts named as in section 1; `git grep com.shopify.sdk` finds nothing |
| **T1a** Core runtime | Sections 3.1 to 3.4 and 3.6 to 3.9: `core.auth`, `core.http`, `core.error`, `core.webhook`, `core.json`, `core.observe`, `core.spi`, `Commerce`, `CommerceRuntime`, `Platform`, `StoreRef`. The Shopify transport classes move into the core and lose `WebClient`; the legacy Shopify services keep working on the new transport until `SH-AD` deletes them. | `core/src/main/java/**/{auth,http,error,webhook,json,observe,spi}/**`, the core root package, `core/src/test/**` for those, `core/build.gradle`; in `shopify/` the files under `client/`, `retry/`, `ratelimit/`, `exception/`, `monitoring/` and their tests; in the starter, the bean definitions of the classes it moves | T0 | The core's dependency report shows no `org.springframework` artifact; every test of table 7.3 passes in its new place; new tests: one refresh for two concurrent callers, 401 → refresh → one resend, per-store throttle isolation, REST `GET` resent after 5xx and REST `POST` not; `test` and `integrationTest` of `shopify` still pass |
| **T1b** Unified API | Sections 3.5, 5 and 6: `core.model`, `core.api`, `core.extension`, `core.paging`; the contract kit in the core's test fixtures with a fake in-memory adapter that proves the scenarios run. No platform code. | `core/src/main/java/**/{model,api,extension,paging}/**`, `core/src/testFixtures/**`, `core/src/test/**` for those | T0 | The fake adapter passes every contract class; tests for extension rules of 6.2 (foreign ignored, duplicate rejected, missing required field), serialisation round trip including `OpaqueExtension`, cursor codec |
| **T2** OpenAPI pipeline | Section 4.2: normaliser with common rules and the `NormaliserRules` hook, `overrides.json` merge, templates, the convention plugin `commerce.openapi-client`. Proven on a synthetic spec that contains every defect listed in reports 11, 12 and 13; needs no platform file, so the terms question does not block it. Establishes the three points of 4.2 first and reports the result. | `build-logic/**/openapi/**`, `build-logic/src/test/**/openapi/**` | T0 | The three "establish first" results in the Task report; the synthetic spec generates, compiles for Java 17 and gives byte-identical output on a second run; a generated method called against MockWebServer through a `RestInvoker` returns the typed response and its headers |

`T1a`, `T1b` and `T2` run in parallel. `T1a` and `T1b` are in the same module but own different packages;
`core/build.gradle` belongs to `T1a`, and `T0` already declares the test-fixtures plugin that `T1b` needs.

### 9.2 Platforms (parallel after the foundation)

For each platform, `-RT` and `-GEN` own disjoint paths and run in parallel; `-AD` follows both.

| Task | Scope | Owns | Depends on | Evidence |
| - | - | - | - | - |
| **SH-GEN** | First step: the generator trial of 4.3, one day, result written to `claudedocs/21-graphql-generator-trial.md`. Then: commit the two introspection files with provenance; build the chosen generator and the plugin `commerce.graphql-client`; generated Admin and Storefront clients; `ShopifyAdminClient`, `ShopifyStorefrontClient` (`execute`, `paginate`, `raw`), cost estimate, bulk JSONL reader. | `build-logic/**/graphql/**`, `shopify/spec/**`, `shopify/build.gradle`, `shopify/src/main/java/**/shopify/{admin,storefront,bulk}/**` and their tests | T1a | The trial table; all 298 + 537 Admin and 34 + 41 Storefront operations exist and each generated document validates against the committed schema; generated sources compile; the existing `fixtures/admin-graphql` and `storefront` files deserialise into generated types; a selection over 1,000 points is refused before sending |
| **SH-RT** | 4.3 hand-written parts: token exchange, refresh, client credentials on `TokenRefresher` and `OAuthFlow`; `ShopifyCostThrottle`; generic REST client; webhook verifier on the core types; Storefront headers; the `Shopify` entry class. | `shopify/src/main/java/**/shopify/{auth,session,http,rest,webhook}/**`, `Shopify.java`, their tests | T1a | Moved tests of 7.3 pass; new MockWebServer tests for each grant, for refresh rotation, and for a 401 followed by a refresh |
| **SH-AD** | The Shopify adapter for section 5 with its extension classes; delete `service/**`, `model/**`, the REST services and the deprecated methods; the test ledger of 7.4; the Shopify auto-configuration in the starter on the new types. | `shopify/src/main/java/**/shopify/adapter/**`, `…/shopify/ext/**`, deletion of `shopify/**/service/**` and `model/**`, `shopify/src/test/**`, `spring-boot-starter/**/starter/shopify/**`, `claudedocs/2x-test-ledger.md` | SH-GEN, SH-RT, T1b | Every contract class passes in mock mode; the ledger is complete; the re-targeted wire assertions of 7.4 pass; the asserted cost of each list query at maximum page size is at most 1,000 |
| **SG-RT** | 4.4 hand-written parts and the `ShoplineGlobal` entry class. | `shopline-global/src/main/java/**/shoplineglobal/{auth,http,webhook}/**`, `ShoplineGlobal.java`, their tests | T1a | Signature tests for GET and POST signing; token create and refresh on MockWebServer; the verifier accepts base64 and hex and rejects an altered body; throttle test at 4 per second |
| **SG-GEN** | Commit `openapi-v20260901.json` and `storefront-v20260901.json` with provenance; SHOPLINE global `NormaliserRules`; generated Admin REST client; `link` paging helper; raw Admin GraphQL client. Second step, after `SH-GEN`: the Storefront GraphQL client. **Blocked by question 1.** | `shopline-global/spec/**`, `shopline-global/build.gradle`, `…/shoplineglobal/{admin,storefront,graphql}/**` and their tests | T2; T1a; step 2: SH-GEN | 446 operations generated and compiled; two runs give the same class names; one call per verb against MockWebServer; the storefront documents validate against the committed introspection file |
| **SG-AD** | Adapter, extension classes, the starter's SHOPLINE global auto-configuration. First step: settle the "?" cells of its column from the committed spec and update section 5 of this document. | `…/shoplineglobal/adapter/**`, `…/shoplineglobal/ext/**`, `shopline-global/src/test/**/contract/**`, `spring-boot-starter/**/starter/shoplineglobal/**` | SG-GEN step 1, SG-RT, T1b | Every contract class passes in mock mode; the capability table matches the tests |
| **SA-RT** | 4.5 hand-written parts and the `ShoplineAsia` entry class. | `shopline-asia/src/main/java/**/shoplineasia/{auth,http,webhook}/**`, `ShoplineAsia.java`, their tests | T1a | The documented signature test vector passes; numbers and escapes survive canonicalisation (tests with `10`, `10.0`, `<`, `&`, nested objects); the handshake answers base64 of the app ID; refresh on MockWebServer; `previous_id` paging ends on a short page |
| **SA-GEN** | The assemble script; commit `openapi.json` with provenance; SHOPLINE Asia `NormaliserRules` and `overrides.json`; generated Open API client; last step: the 15 Storefront operations. **Blocked by question 1.** | `shopline-asia/spec/**`, `shopline-asia/build.gradle`, `…/shoplineasia/{openapi,storefront}/**` and their tests | T2; T1a | The script's report: 334 fragments read, how many parsed, every conflict; 319 operations generated and compiled; a second assemble run on unchanged pages gives no diff |
| **SA-AD** | Adapter (default-locale text, synthetic variant, `dollars` money, order status mapping), extension classes, starter auto-configuration. First step: read the customer, fulfillment and inventory operations in the assembled spec and settle the "?" cells. | `…/shoplineasia/adapter/**`, `…/shoplineasia/ext/**`, `shopline-asia/src/test/**/contract/**`, `spring-boot-starter/**/starter/shoplineasia/**` | SA-GEN, SA-RT, T1b | Every contract class passes in mock mode; tests for a product without variations and for a zero-decimal currency |
| **C24-RT** | 4.6 hand-written parts and the `Cafe24` entry class. | `cafe24/src/main/java/**/cafe24/{auth,http,webhook}/**`, `Cafe24.java`, their tests | T1a | Rotation test: the new refresh token is stored before the access token is used, and a failed refresh leaves the old pair; two concurrent callers, one refresh; throttle reacts to each of the five headers; webhook key compared in constant time; 403 "uninstalled" becomes `REAUTHORIZATION_REQUIRED` |
| **C24-GEN** | The extract script; commit the three spec files with provenance; Cafe24 `NormaliserRules`; generated Admin, Front and Customer clients. **Blocked by question 1.** | `cafe24/spec/**`, `cafe24/build.gradle`, `…/cafe24/{admin,front,customer}/**` and their tests | T2; T1a | The script's report: 557 operations decoded or the list of those that failed; the three defect corrections each shown on one named operation; generated sources compile; a list response deserialises as a list and a price as `BigDecimal` from the documentation examples |
| **C24-AD** | Adapter (two-flag status, price delta, shop currency, order status from item codes, offset cursor with window moves, `Cafe24Shop`), extension classes, starter auto-configuration. First step: the complete order status code list from the decoded spec. | `…/cafe24/adapter/**`, `…/cafe24/ext/**`, `cafe24/src/test/**/contract/**`, `spring-boot-starter/**/starter/cafe24/**` | C24-GEN, C24-RT, T1b | Every contract class passes in mock mode; a paging test that crosses the offset cap; create without `supplyPrice` fails before any request |
| **ST** Starter | Common beans (`CommerceRuntime`, `Commerce`, mapper, `TokenStore` if the application has none), the activation condition as one class used with four prefixes, the webhook endpoint `POST /webhooks/{shopify\|shopline-global\|shopline-asia\|cafe24}` that passes bytes, headers and query to the verifier and returns its reply. | `spring-boot-starter/**` except the four `starter/<platform>/` packages | T1a | The tests of review findings 6, 7 and 8 pass with the new prefix; a context with only the Cafe24 module on the classpath starts and has no Shopify bean; a context without any `commerce.*` property has no SDK bean |

If question 1 is still open when the foundation is done, the three blocked `-GEN` Tasks wait and their `-RT`
Tasks proceed; nothing else is held up.

### 9.3 Live confirmation and release

| Task | Scope | Owns | Depends on | Evidence |
| - | - | - | - | - |
| **SH-LIVE**, **SG-LIVE**, **SA-LIVE**, **C24-LIVE** | The items of 8.5 for the platform; run the contract scenarios live; record fixtures; correct the constants, decoders and mapping cells that reality contradicts; update this document's tables. | the platform's `src/test/**/live/**`, its fixtures, and the small classes named in 8.5 | the platform's `-AD`; a store and credentials | A table with one row per item of 8.5: the observed answer and the commit that applied it; `liveTest` output with the scenario counts |
| **REL** | `README.md` (the platform table with the two SHOPLINE descriptions of report 13), `CHANGELOG.md`, a migration guide from 1.x, `PUBLISHING.md` for six artifacts, the workflows. | root documents, `.github/**`, `scripts/**` | all `-AD`, `ST` | `./gradlew build` and `publishToMavenLocal` for the six artifacts; the guide's examples compile in a sample project |

### 9.4 Order against the calendar

The stores arrive in about two days. `T0` is day one. `T1a`, `T1b`, `T2` and the generator trial fill the time
until the stores exist and need none. The first Tasks that can use a store are the `-RT` Tasks (webhook
signatures, token refresh, throttle headers): their live checks L1, L2, L3, L7 and L10 can start as soon as an
`-RT` Task and credentials exist, before the adapter is written.

## 10. Risks and open questions

### 10.1 Questions for the owner

| # | Question | Recommendation |
| - | - | - |
| 1 | **Blocking for `SG-GEN`, `SA-GEN`, `C24-GEN`.** May we store and generate from: the SHOPLINE global OpenAPI file found through SHOPLINE's MCP package at an undocumented URL; a SHOPLINE Asia spec assembled from 334 reference pages; Cafe24 specs assembled from 557 reference pages? No report read the platforms' terms on this. | Read the three terms pages first (an hour). In parallel ask each platform's partner contact for the source file; Cafe24's reference is generated from an internal file, so it exists. If collecting is not allowed and no file is given: a hand-maintained spec for the operations of the unified domains only (about 70 of 319 on SHOPLINE Asia), which keeps the pipeline and gives up "the whole API" for that platform. |
| 2 | Names: `commerce-sdk`, `io.github.astroryan.commerce`, `2.0.0`, `shopline-global` and `shopline-asia`. | Accept. The only real alternative is `myshopline` / `shoplineapp` for the two modules. |
| 3 | Publish the unreleased 2026-10 refresh as the last 1.x release, and state that 1.x gets no token refresh? | Yes, with the 2027-04-01 date in the README. |
| 4 | Reactor as the only style in 2.0? | Yes. A blocking facade can be added later without a break; removing one cannot. |
| 5 | Is it acceptable that creating orders, refunds, returns and collections are native-only in 2.0? | Yes; add the one that real use asks for first. |
| 6 | Shopify's Customer Account, Partner and Payments Apps APIs: in 2.0 or later? | Later, as generated modules of the same generator. Admin and Storefront are what the current SDK covers. |
| 7 | SHOPLINE Asia Storefront API (15 operations, no version policy yet): in 2.0? | Generate it as the last step of `SA-GEN`; drop it without consequence if time is short. |
| 8 | SHOPLINE Asia token kinds in 2.0. | All three: they are used the same way, and only OAuth needs refresh code. |
| 9 | SHOPLINE Asia text: one string in the store's default language in the unified model, all locales in the extension? | Yes. Translations in the unified model would burden three platforms that have plain strings. |
| 10 | Should the SDK ship a `TokenStore` for a database? | Not in 2.0; document the contract and give a JDBC example in the README. Decide after the first real deployment. |
| 11 | Where may rotating live-test tokens be kept, and should `liveTest` run in CI? | Locally only at first; CI when a secret store that tests can write to is available. |
| 12 | Rename the GitHub repository? | Yes, to `commerce-sdk-java`, when 2.0.0 is released; GitHub redirects the old URL. |
| 13 | Requests from report 13 to SHOPLINE's partner contact: the app-token rate limit, what the 20 per second is counted per, the maximum `per_page`. | Send them now; the answers replace three live checks. |

### 10.2 Risks

| # | Risk | Mitigation |
| - | - | - |
| R1 | Assembled specs are wrong in places (requiredness, types, error bodies) and SHOPLINE Asia's changes without a version. | Lenient generated models; `overrides.json`; live checks; the re-crawl diff. |
| R2 | The generated Shopify client is large: about 3,700 types per version. Compile time and jar size are unknown. | Measured in the trial (criterion 2) before anything is built on it; a separate source set keeps the cost out of everyday builds. |
| R3 | OpenAPI Generator was not run here on Gradle 9.9.3 or on these specs. | `T2` establishes it first; the fallback emitter keeps the same conventions. |
| R4 | `InMemoryTokenStore` in an application with several instances breaks Cafe24's rotation and forces merchants to authorize again. | Stated in the Javadoc, the README and a startup log line of the starter when the in-memory store is used with Cafe24. |
| R5 | A Cafe24 mall unused for two weeks, or a SHOPLINE Asia token unused past its refresh window, needs a new authorization. | `refreshNow` for the application's scheduler; `ReauthorizationRequiredException` and the listener event. |
| R6 | No idempotency on three platforms: a write that timed out may or may not have happened. | Never replayed by the SDK; the exception says that the outcome is unknown; adapters document how to read back. |
| R7 | An extension for the wrong platform is ignored without an error (6.2). | Listener event; distinct class prefixes; a contract test that asserts the event. |
| R8 | Cafe24 webhooks have no body signature, and SHOPLINE Asia staff-token webhooks have none at all. | The verifiers say so; the unsigned mode must be switched on explicitly. |
| R9 | Clearing a field with an explicit null is only possible through the native raw call in 2.0. | Named as a known limit; a typed "clear" can be added to the update requests later without a break. |
| R10 | Version treadmill: Shopify and SHOPLINE global quarterly, Cafe24 quarterly, SHOPLINE Asia by dated notice (`page` removed 2027-04-01; parameter changes 2027-01-01). | One pinned version per release; bumps are a rebuild with compile errors as the to-do list; the SHOPLINE Asia adapter uses `previous_id` from the first release and `SA-AD` reads the 2027-01-01 notice before mapping. |
| R11 | SHOPLINE global `v20261201` changes the customer model and may already be stable. | 2.0 pins `v20260901` (supported until 2027-09-01); the next minor release moves on. |
| R12 | The four platform Tasks interpret the unified model differently. | The contract kit and its fake adapter land in `T1b` before any adapter; a "?" cell is settled in this document, not only in code. |
| R13 | Spring Boot 4 and Jackson 3. | The core and the platform modules do not depend on Spring; Jackson 2 stays for 2.0 because Spring Boot 3.5 manages it. |
| R14 | The transport rewrite off `WebClient` changes behaviour in ways the tests do not cover (for example connection reuse or header case). | The existing connection-reuse and header-case tests move with the code; `T1a` keeps `shopify`'s 285 tests green before any service is deleted. |

## 11. What this design did not verify

- Nothing was run: no Gradle task, no generator, no request to any platform. Every statement about a tool rests
  on the research reports or on documentation.
- OpenAPI Generator: the template directory, selective generation and the custom-normaliser option were read in
  its documentation on 2026-12-09. Its behaviour on Gradle 9.9.3 and on the three specs is not known.
- The Shopify and SHOPLINE global columns of the mapping tables were partly from memory or by analogy with
  Shopify REST. Since Task `X1` (2026-12-09) the tables of section 5 are what the four adapters do, bound to the
  committed schemas; the cells marked ° still rest on documentation only (`52-live-checklist.md`).
- The capability table contained cells marked "?"; the adapter Tasks settled them and section 5.10 is now the
  four tables of the code.
- That an auto-configuration class without beans is harmless in the starter, and that Gradle's test fixtures
  serve the contract kit across modules, are standard practice but were not tried in this repository.
- The cost of removing `WebClient` was not measured.
- The introspection files of the earlier Tasks were not found in the repository; that they can be fetched again
  in the same way is assumed.
- `~/kb` has no earlier decision about this repository, code generation or multi-module publishing; the matches
  of a search belong to other projects and were not used.
