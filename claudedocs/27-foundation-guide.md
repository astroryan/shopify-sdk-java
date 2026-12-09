# 27 — Foundation guide for the platform Tasks

Written on 2026-12-09 on branch `feature/multi-commerce-sdk`, after Task `T1-INT` joined `T1a` (core runtime),
`T1b` (unified API, contract kit) and `T2` (OpenAPI pipeline). It is for the workers of the four platform Tasks
(Shopify, SHOPLINE global, SHOPLINE Asia, Cafe24; each with a runtime, a generation and an adapter part). You do
not need the reports `24`, `25` and `26` to start; where they and this guide differ, this guide and the code win.
The design is `20-design-multi-commerce.md`, the owner's decisions are `22-owner-decisions.md`.

**Revised on 2026-12-09 by Task `F2`, for the four adapter Tasks.** Phase A of all four platforms (generated
native client, runtime) is merged, and the changes their reports asked for are made or declined
(`34-foundation-changes.md` has the table and, per platform, what its adapter Task must know). What `F2`
changed is section 9; sections 1 to 5 are corrected in place, and section 4 is the adapter's.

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
| `graphql` | `Operation`, `Selection`, `Arguments`, `Connection` | What generated GraphQL clients are built on (section 3.1); JDK and Jackson only |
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
| Error decoding | `http.ErrorDecoder`: `decode(store, result)` | Called for **every** response; return null for a success. Start from `ErrorDecoder.fromStatus(store, result)` (kind by status, body, `Retry-After`) and add `message(..)` (the platform's text; without it the message is `HTTP <status>`), `platformCode`, `requestId`, `fieldErrors`. The kind is fixed when the builder is made: a decoder that chooses another kind than the status gives builds its own builder. A throttle signal in a 200 response: kind `RATE_LIMITED` with `retryAfter(..)` and the HTTP status. |
| Retry | `http.RetryPolicy` | Normally not implemented: `RetryPolicy.STANDARD` is the rule of section 5.1, and the wait comes from your decoder. A wait of more than 30 s is never cut short: the call is not sent again and fails with `RateLimitedException` and `retryAfter()`. |
| Webhook verification | `webhook.WebhookVerifier`: `verify(WebhookRequest)` | Verify on `request.body()` as it arrived, before any parsing. Throw `new WebhookVerificationException(platform, message)`. `VerifiedWebhook.unifiedTopic()` is `WebhookTopic.UNKNOWN` for a topic without a unified counterpart; `deliveryId()` may be null. `store()` is null only for a subscription handshake, which has a `replyBody()`: the endpoint answers with those bytes as `text/plain` and gives the delivery to no handler. Run `WebhookReceiveContract` (three deliveries, no backend). |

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
- The overrides patch the normalised document, so they come after the first pass of the common rules. Whatever
  that pass refuses is repaired **in the rules**: a body without a JSON media type (multipart; remove the
  operation), two operations with one ID, and a schema reference that is not `#/components/schemas/<Name>` (a
  pointer into the middle of a component; replace it by a copy of its target, as `ShoplineAsiaRules` does).
- Not handled, silently: `oneOf`/`anyOf` (a model without fields that cannot read a scalar; remove them in the
  rules and the value is `Object`), an enum on an integer or a boolean, cookie and form parameters, an operation
  with several tags (generated once per tag).
- Identical inline schemas are merged and the shortest name stays, also across operations
  (`UpdateGiftQuantityResponse` returned by `updateProductQuantity`). A schema your rules declare in
  `components.schemas` keeps its name (`ErrorResponse` in `ShoplineGlobalRules`); that is how to name one.
  A `components.requestBodies` entry `X` gives the class `XBody`, and `XBody` stays `XBody`.

What comes out, for `packageName = P` and `clientName = C`:

| Item | Shape |
| - | - |
| `P.C` | `new C(RestInvoker)`; one accessor per tag (`products()`, `adminOrders()`) |
| `P.api.<Tag>Api` | Per operation `Mono<T> <operationId>(<OperationId>Request)` and `Mono<RestResponse<T>> <operationId>WithResponse(..)`; `create-a-product` → `createAProduct`; `Void` operations complete empty |
| Request | Nested `<Tag>Api.<OperationId>Request` with a builder: one field per path, query and header parameter, and `body`. Only a missing path parameter fails `build()`. An operation without a path parameter takes `null` for an empty request: `storeStore().getStore(null)` |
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
platform may wrap it (SHOPLINE Asia's storefront tokens: `ShoplineAsiaStorefrontInvoker`); `RestCall` is a
record and can be copied. The base URL given to `RestInvoker.create` is what the specification's paths start
after: the host when a path is what the platform documents after its host (SHOPLINE global, Cafe24).

### 3.1 The GraphQL plugin and the generated client

The plugin `commerce.graphql-client` (built by the Shopify Task; `build-logic/**/graphql/**`) stands beside the
OpenAPI one. It names no platform: a schema file, a package and four optional conventions are its inputs, and
`GraphQlClientPluginFunctionalTest` runs it on a synthetic schema. `shopify/build.gradle` applies it twice.

```groovy
plugins { id 'commerce.publish'; id 'commerce.live-test'; id 'commerce.openapi-client'; id 'commerce.graphql-client' }
graphQlClients {
    clients {
        storefront {
            schema = file('spec/storefront-v20260901.json')     // an introspection result: {"data": {"__schema": …}} or {"__schema": …}
            packageName = 'io.github.astroryan.commerce.shoplineglobal.storefront.v20260901'
            clientName = 'Storefront'                           // StorefrontQueries, StorefrontMutations
            scalars = ['Decimal': 'java.math.BigDecimal']       // optional; a custom scalar without an entry is a String
            // userErrorInterface = '…'                         // optional: the interface of the error objects in mutation payloads
            // idempotencyDirective, idempotencyKeyArgument: optional; without them every mutation is not replay-safe
        }
    }
}
```

- Task `generateGraphQl<Name>`; the output is a source directory of `main`, nothing is committed.
- **The four classes every generated client is built on are in the core now**: `Operation`, `Selection`,
  `Arguments`, `Connection` in `io.github.astroryan.commerce.graphql`. The plugin no longer writes a copy per
  module, and `graphQlClients.runtimePackage` is gone. A module that applies the plugin needs `api
  project(':core')`, which every platform module has. The two modules with GraphQL clients (`shopify`,
  `shopline-global`) therefore share one `Operation` and one `Connection` type and do not depend on each other.
- What comes out, for `packageName = P` and `clientName = C`: `P.CQueries` and `P.CMutations` with one static
  factory per root field (required arguments are parameters, optional ones are methods, `select(..)` takes a
  lambda); a record per object type, a sealed interface per interface and union (unknown member: `<Type>.Unknown`),
  an enum per enum (with `UNKNOWN_TO_SDK`), a record with a builder per input type. A connection type with
  exactly `edges`, `nodes` and `pageInfo` gets no class and is read as `Connection<Node>`. Report
  `30-shopify-native.md`, sections 1 and 2, has the rules a caller meets and what is not generated.
- Generated code holds no HTTP logic and names no store. The module's hand-written client turns an operation
  into a call; `shopify/…/http/ShopifyGraphQl.java` is the model (40 lines):

```java
Operation.Request request = operation.request();                 // or request(first, after) for one page of a pageable() connection
ReplaySafety safety = operation.replaySafe() ? ReplaySafety.SAFE : ReplaySafety.UNSAFE;
invoker.invoke(new GraphQlCall(store, operation.operationName(), request.document(), request.variables(), null, safety))
       .flatMap(result -> Mono.justOrEmpty(operation.read(result.data(), mapper)));   // GraphQlInvoker of the core
```

**For the SHOPLINE global adapter Task** (the Storefront client that phase A postponed; `F2` did not generate
it): add the plugin ID and the block above to `shopline-global/build.gradle`. The schema file is already
committed (`shopline-global/spec/storefront-v20260901.json`, 61 queries and 52 mutations). Read the schema
for its scalars and for an error interface before setting `scalars` and `userErrorInterface` (it has no
`DisplayableError`). Set neither idempotency option: SHOPLINE has no idempotency keys, so `replaySafe()` is
true for a query and false for every mutation, which is rule 2 of section 5. Then write the client class
(`ShoplineGlobalStorefront`, beside `ShoplineGlobalAdminGraphQl`), an executor for the Storefront endpoint with
its own authorizer in `ShoplineGlobal`, and the validation test: copy `GeneratedClientValidationTest` of the
Shopify module, which checks every generated operation and selection against the stored schema with
graphql-java (`testImplementation "com.graphql-java:graphql-java:${graphqlJavaVersion}"`). The unified API does
not use the Storefront API; this client is native only and is no part of the adapter's contract tests.

## 4. Writing the adapter (`-AD`)

What phase A left for every adapter Task is the same on all four platforms. In the order of work: reach the
native client (4.4), write the client class (4.1) with its extensions and capability table (4.2), register it
(4.5), and prove it with the contract kit (4.3). The rules are 4.6; what the four native layers have in common
when one maps them is 4.7.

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
   passes `NOT_FOUND` on, also a read below a missing parent such as `inventory().get` of a missing variant
   (decision 10 of 2026-12-09). An unset `refund` or `notifyCustomer` is sent as "no" where the platform has a
   switch (decisions 1 and 7), and a price in another currency than the store's is refused (decision 5). Entities carry `store`, the platform's own IDs and extensions of your platform only. A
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

The backend hands out `http://127.0.0.1:<port>`, never `localhost`: on the workers' machine a Reactor Netty
connection to `localhost` waits 10 s (measured again by `F2`). In a test of your own with a `MockWebServer`,
build the URL the same way, not with `server.url("/")`.

Fixture paths are the platform's real paths, because the backend's URL goes to `create(app, runtime, baseUrl)`:

| Platform | A fixture path | Headers worth comparing |
| - | - | - |
| Shopify | `/admin/api/2026-10/graphql.json`; the fixture writes `variables` (names are the argument names: `$id`, `$first`, `$after`, `$query`, `$input`; a second use gets a number, `$first2`; the key is `$idempotencyKey`) or the whole `body` (documents are deterministic) | `X-Shopify-Access-Token` |
| SHOPLINE global | `/admin/openapi/v20260901/products/products.json` | `Authorization` |
| SHOPLINE Asia | `/v1/orders` | `Authorization`, `User-Agent` |
| Cafe24 | `/api/v2/admin/products` | `X-Cafe24-Api-Version: 2026-09-01` |

### 4.4 Reaching the native client through the entry class

All four entry classes exist with `create(app, runtime)` and `create(app, runtime, baseUrl)`; none has
`adapter()` yet. The adapter Task adds it to the entry class and nothing else changes there:

```java
/** The adapter of this platform for {@code Commerce.of(..)}. */
public CommerceAdapter adapter() {
    return new Cafe24Adapter(this, runtime);          // package-private, in the module's root package
}
final class Cafe24Adapter implements CommerceAdapter {
    public Platform platform() { return Platform.CAFE24; }
    public CommerceClient client(StoreRef store) {    // cheap: no request, no state but the store
        return new Cafe24CommerceClient(store, cafe24.admin(store), runtime);
    }
}
```

| Platform | Native client the adapter works on, and `unwrap` returns | Also on the entry class |
| - | - | - |
| Shopify | `shopify.admin(store)`: `ShopifyAdminClient` (`execute`, `paginate`, `raw`) with `AdminQueries`, `AdminMutations` | `rest(store)`, `storefront(store, access)`, `auth()`, `webhookVerifier()` |
| SHOPLINE global | `shoplineGlobal.admin(store)`: `ShoplineGlobalAdminApi` (446 operations) | `adminGraphQl(store)` (raw), `auth()`, `webhookVerifier()`; the Storefront client of section 3.1 |
| SHOPLINE Asia | `shoplineAsia.openApi(store)`: `ShoplineAsiaOpenApi` (318 operations) | `storefrontAdmin(store)`, `storefront(..)`, `merchantHandle(store)`, `auth()`, `webhookVerifier()` |
| Cafe24 | `cafe24.admin(store)`: `Cafe24AdminApi` (533 operations) | `front(store)`, `customer(store, shopperToken)`, `auth()`, `tokens()`, `webhookVerifier()` |

- `client(store)` is called per use (`Commerce.client(store)` does not cache): build nothing expensive in it and
  keep per-store state that must survive (the shop currency, the default locale, read once per store) in the
  adapter object, in a map by `StoreRef`.
- The executor, and with it every store's throttle, lives in the entry class. Never build a second
  `ApiCallExecutor` or `RestInvoker` in the adapter: its calls would not share the store's throttle.
- `unwrap(Class)` returns the native client above for its type, and may return the other native clients of the
  store that need no further argument; otherwise `IllegalArgumentException` naming the types it has.
- Each phase A report has, in its section 10, the operation per unified capability and the cells of design
  section 5 it settled or left open. Start there: `30` (Shopify), `31` (SHOPLINE global), `32` (SHOPLINE Asia),
  `33` (Cafe24).

### 4.5 Registering with `Commerce`, the SPI and the starter

- `Commerce.of(shopify.adapter(), cafe24.adapter())` takes the adapters; nothing discovers them. Two adapters
  of one platform are refused. `commerce.client(store)` picks by `store.platform()`.
- The one `ServiceLoader` file is the extensions': `META-INF/services/io.github.astroryan.commerce.extension.ExtensionTypes`
  in your module, naming a class with `platform()` and `types()` (section 4.2). Without it an entity of your
  platform is read back from JSON with `OpaqueExtension`.
- The starter has an empty `<Platform>AutoConfiguration` per platform, already listed in the imports file and
  conditional on your entry class. Your Task fills **its own class only**: properties under
  `commerce.<platform key>.*` for what your `…App` takes, the entry class as a bean on a shared
  `CommerceRuntime`, its `adapter()` as a `CommerceAdapter` bean. `spring-boot-starter/build.gradle` and the
  imports file are shared by the four Tasks: do not edit them. `starter/webhook/WebhookController` is still
  Shopify's legacy endpoint (it calls `WebhookProcessor`), so it and `starter/shopify/**` belong to `SH-AD`
  alone. The other three Tasks write no webhook endpoint: a unified endpoint is the starter Task's, and what it
  must do for your platform (answer `replyBody()` as `text/plain`, section 2) goes into your report.

### 4.6 The rules of an adapter

1. **Retry and replay safety are the pipeline's.** The adapter adds no retry, no delay and no second attempt,
   and passes failures on unchanged (only `get` maps `NOT_FOUND` to empty). A throttled call is sent again up to
   three times when the platform's wait is at most 30 s; a longer wait arrives as `RateLimitedException` with
   `retryAfter()`. A write is not sent again after a 5xx on any platform but Shopify with an idempotency key,
   so the Javadoc of each writing operation says how the caller finds out whether it was processed (list by
   handle, `ref_order_id`, order name).
2. **An operation made of several native calls** (create a product, then its variants; read a variant, then its
   inventory level) is not atomic. Say so in the Javadoc, say what is left behind when the second call fails,
   and never compensate by deleting. A read that needs two calls is allowed; say it.
3. **No hidden second request for a response extension** (design 6.3). An extension holds only fields the same
   response already contains: fields of the REST resource, Cafe24's `embed` on the same request, fields added to
   Shopify's selection (scalars, enums and single objects of fixed cost only). A value that needs another
   request (a brand name, a metafield list, a Cafe24 sub-resource that is not embedded) is not an extension
   field; the caller reads it through `unwrap`. The extension is always present on an entity of your platform.
4. **Unsupported operations.** The capability table is static and answered without a request. An operation the
   platform lacks fails with `UnsupportedCapabilityException(platform, capability, note)` before validation and
   before any request; so does a filter the server cannot apply, naming the filter. Never filter, sort or page
   on the client, never ignore a filter. `limited(..)` is for an operation that works with a restriction the
   note states (SHOPLINE Asia's fulfillment of the whole order only). **Since the owner's decision 4 of
   2026-12-09** the restricted case is a value of the request and fails with a `ValidationException` that names
   the field (`lines`), not as unsupported: `UnsupportedCapabilityException` is for a whole operation or a
   filter only, and each backend lists its refused values for the kit (`ContractBackend.refusedValues`).
   A missing OAuth scope is a `PERMISSION` error of the call, not a capability.
5. **Unknown values** read as `UNKNOWN` in the unified enums and stay raw in your extension; an adapter never
   fails on an enum value. The mapping tables (order, payment and fulfillment status) are written once, in one
   class per platform, with the platform values the committed specification lists.
6. **Only the SDK mapper**: convert between generated classes with `runtime.mapper().convertValue(..)`, never
   with a mapper of your own.

### 4.7 What the four native layers have in common, for the mapping

| Topic | What to expect | Platform notes |
| - | - | - |
| One resource, several generated classes | The specifications declare a resource inline per operation, so get, list, create and update return different classes, and identical ones were merged under the shortest name. Write one mapper per resource on the widest class and convert the others to it with `convertValue` (models ignore unknown fields) | SHOPLINE global: `GetProductsResponseProductsItem`. Cafe24: embedded sub-resources (`items`, `buyer`, `receivers`, `variants`, `options`) are `Object`; convert to the sub-resource operation's class, and expect a list or one object. SHOPLINE Asia: named schemas (`Order`, `Product`, `Money`) are shared |
| Scalars | IDs are strings and stay the platform's own. Money is `BigDecimal` or a string to parse, never `double`; times are often `String`: parse with `OffsetDateTime.parse(..).toInstant()` | SHOPLINE global: everything scalar is a `String`, also query parameters. SHOPLINE Asia: `Money.getDollars()`, `Translatable` text. Cafe24: flags are `"T"`/`"F"`, some amounts are `String` |
| Paging | Generated code does not page. The unified cursor is the platform's own continuation value; the page size is reduced to the platform's maximum, never raised | Shopify: `paginate` / `request(first, after)`, a page-size cap per list from `ShopifyQueryCost`. SHOPLINE global: `…WithResponse` and `ShoplineGlobalLinkHeader.nextPageInfo`; with a cursor send only `page_info` and `limit`. SHOPLINE Asia: `ShoplineAsiaPaging` (`previous_id`; products by page number with `OffsetCursor`). Cafe24: `Cafe24PagingLimits` and `OffsetCursor`; beyond the offset cap move the window (`since_product_no`, `since_member_id`, the date range) |
| Empty request | An operation without a path parameter takes `null` | — |
| Not found | `get` → empty from kind `NOT_FOUND` | Shopify: `execute` completes empty on `null`. SHOPLINE global has no "get one order": list by `ids`, an empty list is not found |
| Webhook subscription | `subscribe`/`unsubscribe` use the native webhook operations with the platform topic from your verifier's topic table | Cafe24 has no subscribe API: unsupported. SHOPLINE Asia needs the receiving endpoint live first (handshake) |
| Request scope | The scope extension (`Cafe24Shop`) reaches only operations that take a request or a query; `get`, `delete`, `locations`, `webhooks`, `storeInfo` take IDs only (section 8) | Cafe24: `shopNo(..)` on the request builder of a read and the body builder of a write |

## 5. Rules for every platform Task

1. **Retry.** Throttled (429, or the platform's throttle code in a 200): sent again for reads and writes, at
   most 3 more times, after `Retry-After` or 1, 2, 4 s; when the platform asks for more than 30 s, not at all
   (the call fails with `RateLimitedException` and that wait). HTTP 5xx: sent again only when the call is
   `SAFE`. 401: once, after a refresh. A dropped connection (reset, or closed before the response): sent again
   only when the call is `SAFE`, since Task `X3`, because Reactor Netty's own retry is switched off and the
   policy is the only place that sends a request twice. A timeout, a refused connection, a 3xx (no redirect is
   followed; the call fails with kind `TRANSPORT`), anything else: never. Do not add a retry anywhere else.
   **`TRANSPORT` after a write is no proof that the write did not arrive** (re-review of 2026-12-10): a
   connection can close after the platform processed the request and before the answer was read. The SDK sends
   no write again, and a caller looks the resource up by its ID or by its own reference (handle, order name,
   client reference) before sending it again. The Javadoc of `ErrorKind.TRANSPORT` and `RetryPolicy` says so.
2. **Replay safety** is decided in one place per call kind. Generated REST: by the normaliser (`GET`/`HEAD`
   `SAFE`, else `UNSAFE`); mark a `POST` that only reads with `"x-commerce-replay-safety": "SAFE"` in the rules
   or overrides. Hand-written REST: the `RestCall` default is the same. GraphQL: set it on the `GraphQlCall`;
   only Shopify has idempotency keys, so SHOPLINE global's raw client uses `isMutation(..)` → `UNSAFE`, never
   `GraphQlOperationInspector.replaySafety(..)`. No write of SHOPLINE or Cafe24 is ever replayed after a 5xx.
   Since the re-review of 2026-12-10 a raw document (`GraphQlCall.raw`) is judged by the body the invoker wrote,
   with the grammar of the GraphQL specification, and a mutation is safe only for the root fields a
   `GraphQlIdempotency` names: `new GraphQlInvoker(executor, mapper, endpoint)` names none, Shopify passes the
   lists its generated `AdminMutations` and `StorefrontMutations` hold from the schema.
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
    `build-logic/**` or `core/**`, nor, in the starter, anything but your own `<Platform>AutoConfiguration` and
    files you add beside it (section 4.5; `SH-AD` also owns `starter/webhook/**`). The four adapter Tasks run in parallel in separate worktrees: a gap
    in the core is reported under "Needs a foundation change", not patched.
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

This is the evidence of `T1-INT`, kept as it was written. The counts after phase A and after `F2` are in
`34-foundation-changes.md`, section 4.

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
- `create(app, runtime, baseUrl)` (section 2) exists on all four entry classes since phase A; `adapter()` on none.
- Request scope (`Cafe24Shop`) cannot be given to operations that take only IDs (`get`, `delete`, `locations`,
  `webhooks`, `storeInfo`): open for the owner (report `25`, deviation 2). A cancelled shipment is
  `FulfillmentStatus.UNKNOWN` (deviation 6).
- By Jackson's default the mapper reads an `OffsetDateTime` of a generated model as the same instant in UTC, so
  the platform's offset is not kept (read from the settings of `CommerceJson`, not tested here). Not changed;
  report it if a platform needs the offset back.
- Smaller gaps: the transport has no size limit on a response body and reads it whole (no streaming, no
  multipart or raw request body: declined by `F2`, report `34`); `jacocoTestCoverageVerification` (80 %) is
  not part of `check` and would fail with generated classes in `main`; the mock backend compares a GraphQL
  document only when the fixture writes the whole `body`; the rules of the synthetic specification exist twice
  (the fixture's and `openapi-client-test`'s `build.gradle`); `./gradlew javadoc`, the publish tasks and a
  build on a JDK 17 were not run. Settled since: three clients in one module (Cafe24, SHOPLINE Asia).

## 9. What Task `F2` changed after phase A

`34-foundation-changes.md` has every request of the four phase A reports with its decision. What a platform
Task meets in the code:

| Change | Where | For you |
| - | - | - |
| A throttled call whose wait is over 30 s is not sent again (it was sent after 30 s) | `RetryPolicy.STANDARD` | Rule 1 of section 5. `Cafe24Throttle` still pauses the mall and is unchanged |
| `CommerceException.Builder.message(String)` | core `error` | `ErrorDecoder.fromStatus(store, result).message(text)…`; the four decoders still build their own builder and may stay so |
| `Operation`, `Selection`, `Arguments`, `Connection` are in the core | `io.github.astroryan.commerce.graphql` | Section 3.1. Shopify's imports changed from `…shopify.graphql.*`; `graphQlClients.runtimePackage` and `generateGraphQlRuntime` are gone |
| A generated operation without a path parameter takes `null` | `api.mustache` | `getStore(null)` instead of `GetStoreRequest.builder().build()`; both work |
| `components.requestBodies` named `…Body` keep their name | `SchemaHoister` | `ShoplineAsiaRules.shortenRequestBodyNames` is now without effect and may be removed by `SA-AD` |
| A schema reference into the middle of a component fails the normaliser | `CommonRules.refuseUnresolvableReferences` | Repair in the rules (section 3) |
| The first-pass failures name the rules, not `overrides.json` | `CommonRules` | Section 3 |
| Javadoc: base URL of `RestInvoker.create`; `VerifiedWebhook.store()` and `replyBody()` for a handshake | core | Section 2, webhook row |

## 10. What Task `X4` changed (the re-review, report `63`)

| Change | Where | For you |
| - | - | - |
| A raw GraphQL document is read with the grammar of the specification; a mutation is safe only for root fields a `GraphQlIdempotency` names, judged on the body as it is sent | `GraphQlOperationInspector`, `GraphQlInvoker(executor, mapper, endpoint, idempotency)` | Section 5, rule 2. A platform without keys keeps the three-argument constructor: no raw mutation is sent again. The generated `<Client>Mutations` has the lists (`IDEMPOTENCY_DIRECTIVE_FIELDS`, `IDEMPOTENCY_KEY_ARGUMENT_FIELDS`) |
| `VerifiedWebhook.signedAt()`: the time of an event when the signature covers it; empty by default | core `webhook` | Override it only when the platform signs the time (SHOPLINE Asia does). A time from an unsigned header proves nothing |
| `TokenStore.updateAtomically(store, update)` and `CredentialState` (token, `lastEventAt`, `revokedTokenDigest`): the event mark that outlives the token | core `auth` | For credential events that arrive out of order. `45-starter-configuration.md`, section 7, has the contract of a shared store |
| One refresh per (store, token seen) is one shared operation inside `AccessTokenProvider` | core `auth` | Nothing to do; a `TokenRefresher` is called once however many callers wait |
| Every record of `model` prints itself with `DiagnosticText.of(this)`: no query, fragment or user information of an address | core `model`, `extension.Extensions` | An extension record that holds an address does the same (`ShopifyProduct`). `SecretsInDiagnosticsTest` fails for a model record that does not |
| A generated model has `requireRequiredMembers()`; the raw text of an enum member counts in `equals` and `hashCode` | `commercePojo.mustache` | A body that is made with `mapper.convertValue` and not with its builder: call it before sending, as `Cafe24CommerceClient.body` does |
| `LeakyBucketThrottle.updateFromHeaders` restores from the moment of the header | core `http` | Nothing to do |
| `TRANSPORT` after a write is no proof that it did not arrive | Javadoc of `ErrorKind.TRANSPORT`, `RetryPolicy` | Section 5, rule 1 |
