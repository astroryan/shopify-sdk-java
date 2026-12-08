# 27 — Foundation guide for the platform Tasks

Written on 2026-12-09 on branch `feature/multi-commerce-sdk`, after Task `T1-INT` joined `T1a` (core runtime),
`T1b` (unified API, contract kit) and `T2` (OpenAPI pipeline). It is for the workers of the four platform Tasks
(Shopify, SHOPLINE global, SHOPLINE Asia, Cafe24; each with a runtime, a generation and an adapter part). You do
not need the reports `24`, `25` and `26` to start; where they and this guide differ, this guide and the code win.
The design is `20-design-multi-commerce.md`, the owner's decisions are `22-owner-decisions.md`.

**Nothing here was checked against a real store.** All HTTP tests use MockWebServer. The base passes
`./gradlew clean build integrationTest --rerun-tasks` (section 7), which now also runs the tests of `build-logic`.

## 1. What the core offers

Root package `io.github.astroryan.commerce`, module `core`, plain Java 17, no Spring, no Lombok.

| Package | Main types | Use |
| - | - | - |
| root | `Platform` (`key()`: `shopify`, `shopline-global`, `shopline-asia`, `cafe24`), `StoreRef(platform, storeId)` | Identity of a store; key of tokens and throttles |
| root | `CommerceRuntime` (`tokenStore()`, `transport()`, `mapper()`, `listeners()`, `close()`) | What an application shares between platforms; every entry class takes one |
| root | `Commerce.of(adapters...)`, `platforms()`, `client(store)` | Entry of the unified API |
| `spi` | `CommerceAdapter` (`platform()`, `client(StoreRef)`) | What `<Platform>.adapter()` returns |
| `api` | `CommerceClient`, eight `…Operations`, `Capability` (29), `Capabilities.builder()`, `CapabilitySupport` | The unified API; its rules are the Javadoc of `CommerceClient` |
| `model` | `Product`, `Variant`, `Order`, `OrderLine`, `Fulfillment`, `Customer`, `InventoryLevel`, `Money`, `StoreInfo`, requests (`CreateProduct` …), queries (`ProductQuery`, `OrderQuery`, `CustomerQuery`), enums with `UNKNOWN`, `WebhookTopic` | Records with builders; JSON-readable with the SDK mapper |
| `extension` | `PlatformExtension`, eight entity interfaces (`ProductExtension` … `RequestScopeExtension`), `Extensions<X>`, `OpaqueExtension`, `ExtensionTypes` | Typed platform fields (section 4.2) |
| `paging` | `Page<T>(items, nextCursor)`, `Pages.all(firstCursor, fetch)`, `OffsetCursor` | Cursor paging; `listAll` is a default method on `list` |
| `auth` | `StoreToken`, `TokenStore`, `InMemoryTokenStore`, `AccessTokenProvider`, `TokenRefresher`, `OAuthFlow` | Tokens and refresh (section 2) |
| `http` | `ApiCallExecutor`, `RequestAuthorizer`, `Throttle`, `LeakyBucketThrottle`, `ErrorDecoder`, `RetryPolicy`, `ReplaySafety`, `HttpCall`, `HttpResult`, `HttpTransport` | The call pipeline (section 2) |
| `http` | `RestCall`, `RestInvoker`, `RestResponse` | What generated REST clients call (section 3) |
| `http` | `GraphQlCall`, `GraphQlInvoker`, `GraphQlResult`, `GraphQlOperationInspector` | GraphQL calls; the call names its store |
| `error` | `CommerceException` (`kind()`, `httpStatus()`, `platformCode()`, `requestId()`, `fieldErrors()`, `rawBody()`), `ErrorKind`, `FieldError`, `ReauthorizationRequiredException`, `RateLimitedException`, `ValidationException`, `UnsupportedCapabilityException`, `WebhookVerificationException` | The one exception type |
| `webhook` | `WebhookRequest`, `WebhookVerifier`, `VerifiedWebhook` (with `unifiedTopic()`) | Receiving webhooks |
| `json` | `CommerceJson.mapper()` | The SDK's mapper; use `runtime.mapper()` |
| `observe` | `CommerceListener`, `CallEvent`, `RetryEvent`, `TokenEvent` | The one hook for metrics and logs |
| test fixtures `contract` | 12 contract classes, `ContractBackend`, `MockContractBackend`, `fake.FakeCommerceClient` | The contract kit (section 4.3) |

An exception is built with `CommerceException.builder(kind, message).store(store)…build()`, which returns the
subclass of the kind (`VALIDATION` → `ValidationException`); only `UnsupportedCapabilityException(platform,
capability, message)` and `WebhookVerificationException(platform, message)` have public constructors.
`core/src/testFixtures/…/contract/fake/FakeErrors.java` shows the three failures an adapter raises itself.

## 2. Writing a platform runtime (`-RT`)

The entry class (`Shopify`, `ShoplineGlobal`, `ShoplineAsia`, `Cafe24`) builds one `ApiCallExecutor` per API of
the platform (Admin, Storefront, Front …) and keeps it: the executor holds the throttle of every store.

```java
ApiCallExecutor admin = ApiCallExecutor.builder()
        .transport(runtime.transport())
        .authorizer(new Cafe24Authorizer(app))                       // RequestAuthorizer
        .throttle(store -> new Cafe24Throttle())                     // one Throttle per store
        .errorDecoder(new Cafe24ErrorDecoder())                      // ErrorDecoder
        .tokens(new AccessTokenProvider(runtime.tokenStore(), new Cafe24TokenRefresher(app, …), runtime.listeners()))
        .listeners(runtime.listeners())
        .build();

public Cafe24AdminApi admin(StoreRef store) {                        // the generated client of one store
    return new Cafe24AdminApi(RestInvoker.create(admin, runtime.mapper(), store, adminBaseUrl(store)));
}
```

| You implement | Interface | Contract |
| - | - | - |
| Credentials and fixed headers | `http.RequestAuthorizer`: `HttpCall authorize(HttpCall, StoreToken)` | Use `call.withHeader(..)`. The token is the store's current one, or null when the executor has no `tokens(..)` (an API with a fixed key). `Authorization`, `Content-Type` and version headers belong here, never in generated code. |
| Token refresh | `auth.TokenRefresher`: `refreshAhead()`, `refresh(store, current)` | Return the new token; do not save it (`TokenStore.refreshExclusively` saves it inside the exclusive section). Fail with kind `REAUTHORIZATION_REQUIRED` when the platform rejects the refresh, with any other kind when the outcome is unknown. A token that cannot expire: `StoreToken.nonExpiring(..)`. |
| Authorization flow | `auth.OAuthFlow`: `authorizationUrl`, `complete` | `complete` verifies what the platform sends back, exchanges the code and saves the token. Platform-only grants are extra methods of your auth class. |
| Client-side throttle | `http.Throttle`: `acquire(call)`, `update(result)` | **Nothing throttles unless you pass `throttle(..)`**; the design wants it on by default. `LeakyBucketThrottle(name, capacity, refillPerSecond)` covers the bucket platforms; it corrects itself only when your `update` calls `updateFromHeaders` or `updateFromThrottleStatus`. |
| Error decoding | `http.ErrorDecoder`: `decode(store, result)` | Called for **every** response; return null for a success. Start from `ErrorDecoder.fromStatus(store, result)` (kind by status, body, `Retry-After`) and add `platformCode`, `requestId`, `fieldErrors`. A throttle signal in a 200 response: kind `RATE_LIMITED` with `retryAfter(..)` and the HTTP status. |
| Retry | `http.RetryPolicy` | Normally not implemented: `RetryPolicy.STANDARD` is the rule of section 5.1, and the wait comes from your decoder. |
| Webhook verification | `webhook.WebhookVerifier`: `verify(WebhookRequest)` | Verify on `request.body()` as it arrived, before any parsing. Throw `new WebhookVerificationException(platform, message)`. `VerifiedWebhook.unifiedTopic()` is `WebhookTopic.UNKNOWN` for a topic without a unified counterpart; `deliveryId()` may be null. Run `WebhookReceiveContract` (three deliveries, no backend). |

**Decided here, for `-RT` and `-AD` to meet without asking each other:** every entry class has, next to
`create(app, runtime)`, the overload `create(app, runtime, String baseUrl)`. With it every request of every
store, API and authorization alike, goes to `baseUrl` plus the path the platform documents after its host. The
adapter's mock backend passes the mock server's URL there, so fixture paths are the platform's real paths. The
entry class also has `adapter()` (a `CommerceAdapter`), written by the adapter part.

## 3. The OpenAPI plugin and the generated client (`-GEN`)

`build-logic/openapi-client-test/build.gradle` is a working module of the root build that applies the plugin;
`build-logic/src/test/resources/openapi/fixture/` has the synthetic specification with every known defect.

```groovy
plugins { id 'commerce.publish'; id 'commerce.live-test'; id 'commerce.openapi-client' }
class Cafe24Rules implements NormaliserRules {            // imports: …commerce.buildlogic.openapi.*
    @Override void apply(ObjectNode spec) { /* Specs.forEachOperation, Specs.forEachSchema, CommonRules.… */ }
}
openApiClients {
    admin {
        spec = file('spec/admin-2026-09-01.json')         // one OpenAPI 3 document, or a JSON array of fragments
        overrides = file('spec/admin-overrides.json')     // optional: a JSON merge patch on the normalised document
        rules = new Cafe24Rules()                         // optional
        packageName = 'io.github.astroryan.commerce.cafe24.admin.v2026_09_01'
        clientName = 'Cafe24AdminApi'
    }
}
```

- Tasks `normaliseOpenApi<Name>` (writes `build/openapi/<name>/normalised.json`; read it to name schemas in the
  overrides) and `generateOpenApi<Name>`. The output is a source directory of `main`; nothing is committed.
- Order: merge fragments → your rules → common rules → overrides → common rules again. A failure lists all
  conflicts at once. Set better operation IDs and schema names in the rules, not in the overrides.
- Not handled, silently: `oneOf`/`anyOf` (a model without fields), cookie and form parameters, an operation
  with several tags (generated once per tag). A multipart body fails the build; remove it in the overrides.

What comes out, for `packageName = P` and `clientName = C`:

| Item | Shape |
| - | - |
| `P.C` | `new C(RestInvoker)`; one accessor per tag (`products()`, `adminOrders()`) |
| `P.api.<Tag>Api` | Per operation `Mono<T> <operationId>(<OperationId>Request)` and `Mono<RestResponse<T>> <operationId>WithResponse(..)`; `create-a-product` → `createAProduct`; `Void` operations complete empty |
| Request | Nested `<Tag>Api.<OperationId>Request` with a builder: one field per path, query and header parameter, and `body`. Only a missing path parameter fails `build()` |
| `P.model.*` | Final classes with `@JsonProperty`, getters, builder; every field optional; unknown fields ignored and nulls not written by annotation. String enums get `UNKNOWN_TO_SDK`. `string`/`format: number` → `BigDecimal` written as a JSON string |
| Not generated | Paging (page parameters are plain request fields; read a `link` header with `…WithResponse(..)` and `response.header("Link")`), error handling (a failure is the `CommerceException` of the pipeline), authentication |

A call: `cafe24.admin(store).products().getProducts(GetProductsRequest.builder().limit(50).build())`. The
interface between generated code and the core, as it is now (`GeneratedClientOnCoreTest` holds it in place):

```java
RestCall.builder("GET", "/products/{product_id}.json")       // the path as the specification writes it
        .operation("get-a-product").replaySafety(ReplaySafety.SAFE)
        .pathParam("product_id", id)                         // encoded by the invoker
        .queryParam("ids", 1).queryParam("ids", 2)           // null adds nothing; a name may repeat
        .header("X-Any", value).body(object).build();
RestInvoker.create(executor, mapper, store, baseUrl)         // the invoker of one store; RestInvoker is an interface
        .invoke(call, new TypeReference<T>() {});            // Mono<RestResponse<T>>; no body is read for Void
```

A hand-written REST client (Shopify's generic one) uses the same two types. `RestInvoker` being an interface, a
platform may wrap it (for example to add Cafe24's `shop_no`); `RestCall` is a record and can be copied.

## 4. Writing an adapter (`-AD`)

### 4.1 Shape

A package-private class implements `CommerceClient` for one store over the native client. Every operation, in
this order (`contract/fake/FakeCommerceClient.java` shows all 29; `core/src/test/…/contract/mock/SampleRestClient.java`
is the smallest one over HTTP):

1. **Capability**: unsupported → `Mono.error`/`Flux.error` of `UnsupportedCapabilityException(platform,
   capability, note)`, nothing sent. The check comes before validation.
2. **Extensions and validation**, before any request: `select` your extension, report foreign ones; a missing
   required extension field or a common field the platform cannot take → `ValidationException`; a filter the
   platform cannot apply on its server → `UnsupportedCapabilityException` naming the filter. Never filter on the client.
3. **Request** through the native client.
4. **Answer**: `get` of a missing resource completes empty (map kind `NOT_FOUND` to empty); every other operation
   passes `NOT_FOUND` on. Entities carry `store`, the platform's own IDs and extensions of your platform only. A
   product always shows at least one variant. On an update, an unset (null) field stays unchanged.
5. `unwrap(Class)` returns the native client or throws `IllegalArgumentException` naming the types it has.

### 4.2 Extensions, scope and the capability table

```java
BiConsumer<Platform, Class<?>> ignored = CommerceListener.extensionIgnored(runtime.listeners());
Optional<Cafe24Product> ext = request.extensions().select(Platform.CAFE24, Cafe24Product.class, ignored);
request.scope().select(Platform.CAFE24, Cafe24Shop.class, ignored);
// no extension class for this entity on your platform: request.extensions().reportIgnored(platform, ignored);
```

- One extension class per platform and entity interface, named `<Prefix><Entity>` (`Cafe24Product`), a record
  that the SDK mapper can write and read; `platform()` is not a JSON property.
- List them in `META-INF/services/io.github.astroryan.commerce.extension.ExtensionTypes` (`platform()`, `types()`).
- The capability table is `Capabilities.builder()`: `supported(..)`, `limited(c, note)`,
  `requires(c, ExtensionClass, note)`, `unsupported(c, note)`. `build()` fails when one of the 29 has no row.

### 4.3 The contract kit with the shared mock-server backend

`testImplementation testFixtures(project(':core'))` is already in each platform `build.gradle`. You write one
backend, one subclass per contract class, and fixtures. You do not write a fixture player.

```java
final class Cafe24MockBackend extends MockContractBackend {
    static final StoreRef STORE = StoreRef.of(Platform.CAFE24, "acmemall");
    private CommerceRuntime runtime;
    @Override protected CommerceClient createClient(String baseUrl, CommerceListener listener) {
        runtime = CommerceRuntime.builder().listener(listener).build();     // the listener collects ignored extensions
        runtime.tokenStore().save(STORE, StoreToken.nonExpiring("contract-token")).block();
        return Cafe24.create(APP, runtime, baseUrl).adapter().client(STORE);
    }
    @Override public void close() { super.close(); if (runtime != null) runtime.close(); }
    @Override public <T> T sample(Class<T> type) { … }      // valid requests, titles and codes start with sdk-contract-
    @Override public String seedId(Seed seed) { … }         // the IDs your fixtures use
    @Override public String missingId(Seed kind) { … }
}
class Cafe24ProductContractTest extends ProductContract {
    private final ContractBackend backend = new Cafe24MockBackend();
    @Override protected ContractBackend backend() { return backend; }
}
```

Fixtures: `src/test/resources/contract/<scenario>/01-request.json`, `01-response.json`, `02-…`, and `source.txt`
(`docs <URL> <date>` or `live <date>` per response; the backend refuses a scenario without it). The scenario
names are in the contract classes (`product-create-get-delete`, `order-list-status`, …). The Nth request gets
the Nth response; `verifyRecordedRequests` then compares, and a request beyond the last pair is answered with 400.

```json
{"method": "GET", "path": "/api/v2/admin/products", "query": {"limit": "2", "embed": ["variants", "options"]},
 "headers": {"X-Cafe24-Api-Version": "2026-09-01"}, "body": {"…": "…"}}
{"status": 200, "headers": {"Link": "<{{baseUrl}}/next>; rel=\"next\""}, "body": {"…": "…"}}
```

Comparison (the Javadoc of `MockContractBackend` is the reference): `method` and the encoded `path` are equal;
`query` is the whole query, and without the key the request must have none; only the `headers` named are
compared; `body` equals the sent JSON, or a GraphQL adapter writes `variables`, and without either the request
must have no body. A response body is JSON (a JSON string is sent as plain text); `{{baseUrl}}` becomes the
server's URL. A scenario that ends in a refusal sends nothing and needs no directory. The contract classes stop
the mock server after every scenario. `core/src/test/resources/contract/` has complete examples.

Do not skip, weaken or copy a scenario. An unsupported operation is handled by the scenario from your
capability table; `aMissingRequiredExtensionFailsBeforeAnyRequest` reports "skipped" for an operation of your
platform that requires no extension, which is correct.

## 5. Rules for every platform Task

1. **Retry.** Throttled (429, or the platform's throttle code in a 200): sent again for reads and writes, at
   most 3 more times, after `Retry-After` or 1, 2, 4 s. HTTP 5xx: sent again only when the call is `SAFE`. 401:
   once, after a refresh. Connection failure, timeout, anything else: never. Do not add a retry anywhere else.
2. **Replay safety** is decided in one place per call kind. Generated REST: by the normaliser (`GET`/`HEAD`
   `SAFE`, else `UNSAFE`); mark a `POST` that only reads with `"x-commerce-replay-safety": "SAFE"` in the rules
   or overrides. Hand-written REST: the `RestCall` default is the same. GraphQL: set it on the `GraphQlCall`;
   only Shopify has idempotency keys, so SHOPLINE global's raw client uses `isMutation(..)` → `UNSAFE`, never
   `GraphQlOperationInspector.replaySafety(..)`. No write of SHOPLINE or Cafe24 is ever replayed after a 5xx.
3. **Generated code is never edited** and holds no HTTP logic, credentials or store. Repairs go into
   `NormaliserRules` or the overrides. Specs are committed under `<module>/spec/` with `PROVENANCE.md` and the
   rebuild script; a build never uses the network.
4. **Response headers** are read with `RestResponse.header(name)` or `HttpResult.header(name)` (any case), never
   with `headers().get(name)`.
5. **JSON**: `runtime.mapper()` only; do not configure it. Unknown enum value: `UNKNOWN_TO_SDK` in generated
   models, `UNKNOWN` in the unified model. Money is `BigDecimal`, never `double`.
6. **Extensions**: section 4.2. Field errors name an extension field as `Extensions.fieldName(Class, field)`.
7. **Capabilities**: a static table, answered without a request; a missing OAuth scope is a `PERMISSION` error
   of the call, not a capability.
8. **Naming**: packages `…commerce.shopify`, `.shoplineglobal`, `.shoplineasia`, `.cafe24`; class prefixes
   `Shopify`, `ShoplineGlobal`, `ShoplineAsia`, `Cafe24` (never `Shopline` alone); configuration keys
   `commerce.<platform key>.*`; versioned packages `admin.v2026_09_01`. Adapter and mapper classes are
   package-private. A platform module depends on `core` only.
9. **Tests**: never skip, disable or weaken one. Mock-server tests run in `test`; tests tagged `integration`
   in `integrationTest`; tests tagged `live` only in `liveTest`.
10. **Shared files**: do not edit `settings.gradle`, the root `build.gradle`, `gradle.properties`,
    `build-logic/**` (except `graphql/**` for `SH-GEN`) or `core/**`. A gap in the core is reported, not patched.
    Legacy Shopify code (`service`, `model`, `client`) is deleted only by `SH-AD`: copy from it, do not depend on it.

## 6. What the integration changed, and why

| Disagreement between the three parts | Settled how |
| - | - |
| `RestCall`: the core had `builder(store, method, path)`, `query(..)`, `header(String, String)` and a ready path; generated code calls `builder(method, pathTemplate)`, `pathParam`, `queryParam`, `header(name, Object)` | **Core changed.** With the core's shape generated code would have to know the store and percent-encode path values, which the design forbids ("generated code holds no HTTP logic"), and a null header failed. Templates unchanged |
| `RestInvoker`: a final class for all stores in the core; an interface for generated code | **Core changed**: an interface, `RestInvoker.create(executor, mapper, store, baseUrl)` per store. The entry class is the one place that knows the store; an interface can be wrapped by a platform |
| A `Void` operation whose response has a body | **Core changed**: no body is read for `TypeReference<Void>` |
| Exceptions: the stand-ins took a `StoreRef` and public constructors; the core has `CommerceException.builder` and `Platform` | **Kit changed** (`FakeErrors`, `FakeWebhookVerifier`). `UnsupportedCapabilityException.store()` is null; `platform()` and `capability()` are set and now asserted by the kit |
| `Extensions.select` takes one callback; the runtime has a list of listeners | **Core added** `CommerceListener.extensionIgnored(listeners)` |
| No mock backend in the kit; MockWebServer missing on the fixtures classpath | **Added** `MockContractBackend`; `AbstractContract` closes an `AutoCloseable` backend after each scenario |
| `:build-logic:test` not in `./gradlew build`; the plugin never applied in the root build | **Added**: root `check` depends on it; the module `openapi-client-test` applies the plugin through `includeBuild` |

Left as they are: the fixture project of `build-logic` keeps four stand-in types (it builds without the core;
`openapi-client-test` compiles the same output against the real ones); `CommerceClient` is in `api`; generated
sources are in `main`; the legacy Shopify REST client marks every call `UNSAFE`.

## 7. Evidence

`./gradlew clean build integrationTest --rerun-tasks`: BUILD SUCCESSFUL, 64 tasks executed, no failed test.

| Module, task | Before (`84caa41`) | After | Skipped |
| - | - | - | - |
| `core` `test` | 224 | 252 | 2 |
| `shopify` `test` / `integrationTest` | 117 / 125 | 117 / 125 | 0 |
| `spring-boot-starter` `test` | 18 | 18 | 0 |
| `build-logic` `test` (was not in the build) | 29, run by hand | 29, in `check` | 0 |
| `openapi-client-test` `test` (new) | — | 7 | 0 |

- The 28 new core tests: `CommerceTest` 3, `RestInvokerTest` +3, `MockContractBackendTest` 22 (12 scenarios of
  `StoreContract`, `ErrorContract`, `PagingContract`, `CapabilityContract` on the fixture player, 10 on the
  comparison itself).
- The 2 skipped: `aMissingRequiredExtensionFailsBeforeAnyRequest` of `ProductContract` and `FulfillmentContract`
  in `FakeAdapterContractTest`, on the `FULL` fake profile. A JUnit assumption on the adapter's own capability
  table skips them (`requiredExtension()` is empty, so there is nothing to refuse); both run and pass on the
  `RESTRICTED` profile. The assumption is correct.
- `GeneratedClientOnCoreTest` (7): typed body and headers through the real pipeline; encoded path, date and
  array query values; the body written by the core's mapper; a read answered with 502 is sent again; an unsafe
  write answered with 502 is sent once, and answered with 429 again; `Void` operations.

## 8. Still open

- Nothing was verified against a platform; reports `24` (section 4), `25` (8) and `26` (10) list what needs a
  live store or the real specification files.
- The kit ran over HTTP with a sample platform of seven operations only; `ProductContract` and the other
  writing classes ran only on the in-memory fake.
- `create(app, runtime, baseUrl)` (section 2) is a convention of this guide; no entry class exists yet.
- Request scope (`Cafe24Shop`) cannot be given to operations that take only IDs (`get`, `delete`, `locations`,
  `webhooks`, `storeInfo`): open for the owner (report `25`, deviation 2). A cancelled shipment is
  `FulfillmentStatus.UNKNOWN` (deviation 6).
- By Jackson's default the mapper reads an `OffsetDateTime` of a generated model as the same instant in UTC, so
  the platform's offset is not kept (read from the settings of `CommerceJson`, not tested here). Not changed;
  report it if a platform needs the offset back.
- Smaller gaps: the transport has no size limit on a response body; `jacocoTestCoverageVerification` (80 %) is
  not part of `check` and would fail with generated classes in `main`; no test has two clients in one module
  (Cafe24 needs three); the mock backend compares a GraphQL document only when the fixture writes the whole
  `body`; the rules of the synthetic specification exist twice (the fixture's and `openapi-client-test`'s
  `build.gradle`); `./gradlew javadoc`, the publish tasks and a build on a JDK 17 were not run.
