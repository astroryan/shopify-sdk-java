# 30 — Shopify native layer (Task SH-A: `SH-GEN` and `SH-RT`)

Written on 2026-12-09 in the worktree `mc-shopify`, on top of `8e31f2a`. Phase A only: the adapter (`SH-AD`) is
not started, and the legacy services, models and their tests are untouched.

**Nothing here was checked against a real store.** All HTTP tests run against MockWebServer; the schema files
come from shopify.dev, not from a store.

## 1. What the native client covers

| | Shopify documents (schema 2026-10) | Generated | Share |
| - | - | - | - |
| Admin queries | 298 | 298 (`AdminQueries`) | 100 % |
| Admin mutations | 537 | 537 (`AdminMutations`) | 100 % |
| Admin types (objects, inputs, enums, interfaces, unions) | 3,687 without the two root types | 3,281 classes; the other 406 are 203 connection and 203 edge types, read as `Connection<T>` | every type reachable |
| Storefront queries | 34 | 34 (`StorefrontQueries`) | 100 % |
| Storefront mutations | 41 | 41 (`StorefrontMutations`) | 100 % |
| Storefront types | 406 without the two root types | 360 classes; 23 connection and 23 edge types as `Connection<T>` | every type reachable |
| REST Admin API | no schema exists | generic untyped client | by path |

Every operation and every selection method is validated against the stored schema by a test (section 6).

Missing from the typed client, reachable through `raw(document, variables)`:

| Missing | Why |
| - | - |
| The field `Job.query` (the only field that returns the query root; none in Storefront) | The root types have no class. Poll a job with `AdminQueries.job(id)`, then send the next query |
| `edges { cursor }` of the 203 + 23 plain connections; `last` and `before` on nested plain connections | A plain connection is read forwards through `nodes` and `pageInfo`. Root operations keep `last` and `before` as optional arguments |
| The same field twice in one selection (aliases), named fragments, `@include`, `@skip`, `@defer` | Not needed by the design's operations; a field selected twice is sent as selected last |
| Storefront `@inContext(country:, language:, …)` | It is a directive on the operation; the generator knows field arguments only. Raw documents can carry it |
| Explicit `null` inside an input object | Inputs are written without unset fields (design 3.8). An argument itself can be set to null |
| Descriptions as Javadoc | Left out to keep the sources small (8.6 MB for Admin without them); the descriptions are in the stored schema, so adding them later needs no fetch. Deprecation reasons are generated |
| Online access tokens through token exchange | Per user, not per store; the legacy session classes still cover them |
| Customer Account, Partner and Payments Apps APIs | Not in 2.0 (design 4.3); the plugin takes any introspection file |
| The header string of all 234 webhook topics | No code needs it: the verifier maps the 13 strings of design 5.9 and keeps the raw topic for the rest. The enum `WebhookSubscriptionTopic` is generated and has all 13 constants |

## 2. A native call

```java
CommerceRuntime runtime = CommerceRuntime.builder().build();
Shopify shopify = Shopify.create(ShopifyApp.builder().clientId("…").clientSecret("…")
        .scopes("read_products").redirectUri(URI.create("https://app.example/callback")).build(), runtime);
StoreRef store = StoreRef.of(Platform.SHOPIFY, "acme.myshopify.com");

// the token: one of the grants (each saves it in runtime.tokenStore()), or a token the app already has
shopify.auth().exchangeSessionToken(store, sessionTokenFromAppBridge).block();

ShopifyAdminClient admin = shopify.admin(store);

Mono<Product> product = admin.execute(AdminQueries.product(id)            // without select: the scalar fields
        .select(p -> p.title().status().variants(10, v -> v.sku().price())));

Mono<ProductCreatePayload> created = admin.execute(AdminMutations.productCreate()
        .product(ProductCreateInput.builder().title("Linen shirt").build())
        .select(r -> r.product(p -> p.id().handle())));                    // user errors are selected and thrown

Flux<Order> open = admin.paginate(AdminQueries.orders().query("status:open").select(o -> o.id().name()), 50);

admin.execute(AdminMutations.inventoryAdjustQuantities(input).idempotent(UUID.randomUUID().toString()));

Mono<JsonNode> raw  = admin.raw("query { shop { name } }", Map.of());
Mono<JsonNode> rest = shopify.rest(store).get("/orders/450789469.json", JsonNode.class);
Mono<Shop> shop     = shopify.storefront(store, ShopifyStorefrontAccess.publicToken("…")).execute(StorefrontQueries.shop());
```

Rules a caller meets:

- Required arguments are parameters of the factory method; optional ones are methods of the operation. An
  argument that was set is sent, also when it is null.
- A selection lists fields by method. An object field takes a lambda for its own selection; `s -> s.scalars()`
  selects all its scalar fields. A plain connection takes `first` and a lambda for its nodes. A field with
  optional arguments has a second method with a lambda for them: `p.media(10, a -> a.sortKey(…), m -> m.id())`.
  On an interface or union, `onProduct(…)` selects fields of one member; `__typename` is always sent.
- `execute` completes empty when Shopify answers with `null` for the root field. A mutation with user errors
  fails with `ValidationException` (field path joined with dots, message, code).
- `execute` on a connection needs `first(..)`; `paginate` sets `first` and `after` itself.
- A request whose estimated cost is above 1,000 points fails with `ValidationException` before it is sent.
- Enums have `UNKNOWN_TO_SDK`; an interface or union member the SDK does not know is read as `<Type>.Unknown`
  with `typename()` and `raw()`. Field names Java has taken end in an underscore (`return_`, `default_`, `notify_`).

## 3. Hand-written parts

All in `shopify/src/main/java/io/github/astroryan/commerce/shopify/`, plain Java, no Spring, no Lombok.

| Class | What it does | Source of the rule |
| - | - | - |
| `Shopify` | Entry class: `create(app, runtime)`, `create(app, runtime, baseUrl)`, `admin(store)`, `storefront(store, access)`, `rest(store)`, `auth()`, `webhookVerifier()`. One pipeline for Admin GraphQL and one for REST; header `X-Shopify-Access-Token` | Foundation guide section 2; <https://shopify.dev/docs/api/admin-graphql> |
| `ShopifyApp` | Client ID, client secret, scopes, redirect URI, whether the app uses client credentials | Design 3.1 |
| `http.ShopifyUrls` | The store ID must match `^[a-zA-Z0-9][a-zA-Z0-9\-]*\.myshopify\.com$`; URLs of Admin GraphQL, REST, Storefront and OAuth; `API_VERSION = "2026-10"` | Authorization code grant page (shop validation); API reference pages |
| `auth.ShopifyAuth` | `OAuthFlow` (authorize URL; callback `hmac`, `state` and `shop` checked; code exchanged with `expiring=1`), `exchangeSessionToken` (token exchange, offline, `expiring=1`), `clientCredentials`, and `TokenRefresher` (refresh token grant with rotation; client credentials asked again; otherwise `REAUTHORIZATION_REQUIRED`). 400, 401 and 403 of the token endpoint mean "refused"; anything else leaves the stored token | <https://shopify.dev/docs/apps/build/authentication-authorization/access-tokens/> token-exchange, client-credentials-grant, offline-access-tokens, authorization-code-grant, read 2026-12-09 |
| `http.ShopifyErrorDecoder` | HTTP status with `errors`/`error` as string, list or object (field errors); GraphQL `errors[0].extensions.code`: `THROTTLED` → `RATE_LIMITED` with the wait `(requested − available) / restoreRate`, `ACCESS_DENIED` → `PERMISSION`, `SHOP_INACTIVE` → `STORE_UNAVAILABLE`, `INTERNAL_SERVER_ERROR` → `SERVER`, others → `VALIDATION`; 403 "Non-expiring access tokens are no longer accepted" → `REAUTHORIZATION_REQUIRED`; `X-Request-Id` | Design 3.4 and 3.6; <https://shopify.dev/docs/api/usage/response-codes> |
| `http.ShopifyCostThrottle` | Cost bucket per store, size and restore rate from `extensions.cost.throttleStatus` of each response; `reserve(cost)` waits until the bucket holds the estimate | <https://shopify.dev/docs/apps/build/apis/graphql-admin/rate-limits> |
| `http.ShopifyRestThrottle` | Leaky bucket 40, 2/s, corrected from `X-Shopify-Shop-Api-Call-Limit` | <https://shopify.dev/docs/api/admin-rest/usage/rate-limits> |
| `http.ShopifyGraphQl` | Shared by both clients: operation → `GraphQlCall` with its `ReplaySafety`, user errors → `ValidationException`, result read with the SDK's mapper | Design 3.3, 3.6 |
| `admin.ShopifyAdminClient` | `execute`, `paginate`, `raw`; refuses a cost above the limit; reserves the cost | Design 4.3 |
| `admin.ShopifyQueryCost` | The estimate: scalar 0, object 1, fragments the largest, connection `2 + size × (1 + node)`, mutation 10; `LIMIT = 1000` | Rate limits page |
| `storefront.ShopifyStorefrontClient`, `ShopifyStorefrontAccess` | `execute`, `paginate`, `raw`, `withBuyerIp`; public token `X-Shopify-Storefront-Access-Token`, private token `Shopify-Storefront-Private-Token`, `Shopify-Storefront-Buyer-IP`, or tokenless | <https://shopify.dev/docs/api/storefront> |
| `rest.ShopifyRestClient` | `get`, `post`, `put`, `delete`, `exchange`, `pages` (follows `Link` with `page_info` and `limit` only), `nextPageInfo` | Research 10 section 3.3 |
| `webhook.ShopifyWebhookVerifier` | Base64 HMAC-SHA256 of the received bytes with the client secret, constant-time comparison, nothing parsed before it; store from `X-Shopify-Shop-Domain`, delivery ID from `X-Shopify-Webhook-Id`, 13 unified topics | <https://shopify.dev/docs/apps/build/webhooks/verify-deliveries>; review finding 2; design 5.9 |
| `bulk.BulkJsonlReader` | The JSONL result line by line: `id`, `parentId` (`__parentId`), `typeName`, `value()` as the generated record its ID names, `as(Class)` | Bulk operations page (research 10 section 5.6) |

In `build-logic/**/graphql/**`, generic (no Shopify name in it): `GraphQlClientPlugin` (`commerce.graphql-client`),
`GraphQlClientsExtension`, `GraphQlClientSpec`, the two tasks, `Schema`, `ClientGenerator`, and the four shared
classes `Selection`, `Arguments`, `Operation`, `Connection` under `src/main/resources/graphql/runtime/`.

```groovy
plugins { id 'commerce.graphql-client' }
graphQlClients {
    runtimePackage = 'io.github.astroryan.commerce.shoplineglobal.graphql'   // the four shared classes, once per module
    clients {
        storefront {
            schema = file('spec/storefront-v20260901.json')                  // an introspection result
            packageName = 'io.github.astroryan.commerce.shoplineglobal.storefront.v20260901'
            clientName = 'Storefront'                                        // StorefrontQueries, StorefrontMutations
            scalars = ['Decimal': 'java.math.BigDecimal']                    // optional; default String
            userErrorInterface = 'DisplayableError'                          // optional
            // idempotencyDirective, idempotencyKeyArgument: optional; without them every mutation is not replay-safe
        }
    }
}
```

Tasks `generateGraphQl<Name>` and `generateGraphQlRuntime`; the output is a source directory of `main`. The
generated code depends on Jackson only. `shopify/spec/tools/fetch_schema.py` has the introspection query to copy.

## 4. Schema files

| File | Types | Bytes | Source |
| - | - | - | - |
| `shopify/spec/admin-2026-10.json` | 3,708, 7 directives | 7,515,341 | `POST https://shopify.dev/admin-graphql-direct-proxy/2026-10` |
| `shopify/spec/storefront-2026-10.json` | 421, 8 directives | 825,077 | `POST https://shopify.dev/storefront-graphql-direct-proxy/2026-10` |

Fetched on 2026-12-09, two requests. They now have what the earlier files lacked: the directive list
(`@idempotent` in Admin, `@inContext` in Storefront), deprecation of input fields (80 in Admin, 2 in Storefront)
and of arguments (60 and 2), `isOneOf` (37 and 2 input types), and descriptions. `shopify/spec/PROVENANCE.md`
has the checksums. Rebuild: `python3 -I shopify/spec/tools/fetch_schema.py [--version 2026-10] [--cache DIR]`.

## 5. Size and time

Measured in the full build of section 6 on the worker's machine (JDK 23, target 17).

| | Admin | Storefront | Shared | Module `shopify` (with the legacy code) |
| - | - | - | - | - |
| Generated `.java` files | 3,283 | 362 | 4 | 3,649, 9.8 MB |
| Generation task | 1.5 s | 0.1 s | under 0.01 s | — |
| `compileJava` | — | — | — | 20.7 s (the legacy code with its 535 model files and Lombok included) |
| `.class` files | 7,322 (trial, alone) | — | — | 9,137 |
| Jar | 8.1 MB (trial, alone) | — | — | 11.9 MB; sources jar 3.9 MB |

The trial (`21-graphql-generator-trial.md`) compiled the Admin client alone in 7.2 s.

## 6. Evidence

`./gradlew clean build integrationTest --rerun-tasks`: BUILD SUCCESSFUL in 1m 28s, 67 tasks executed, no
failed test (third run; see the note on the first run below).

| Module, task | Base | Now | Skipped | Failed |
| - | - | - | - | - |
| `core` `test` | 252 | 252 | 2 | 0 |
| `shopify` `test` | 117 | 172 (117 legacy + 55 new) | 0 | 0 |
| `shopify` `integrationTest` | 125 | 125 | 0 | 0 |
| `spring-boot-starter` `test` | 18 | 18 | 0 | 0 |
| `build-logic` `test` | 29 | 34 (29 + 5 new) | 0 | 0 |
| `openapi-client-test` `test` | 7 | 7 | 0 | 0 |

The 55 new tests of `shopify` (`test`): `GeneratedClientValidationTest` 4, `FixtureDeserialisationTest` 2,
`ShopifyAdminClientTest` 10, `ShopifyAuthTest` 8, `ShopifyRestClientTest` 6, `ShopifyStorefrontClientTest` 4,
`ShopifyWebhookReceiveContractTest` 6, `ShopifyQueryCostTest` 5, `ShopifyErrorDecoderTest` 4,
`ShopifyThrottleTest` 4, `BulkJsonlReaderTest` 2. The 5 new tests of `build-logic`:
`GraphQlClientPluginFunctionalTest`, which runs the plugin on a synthetic schema in a real Gradle build; the
fixture project's own 12 tests run inside it.

| Evidence cell (design 9.2) | Where |
| - | - |
| The trial table | `claudedocs/21-graphql-generator-trial.md` |
| All 298 + 537 Admin and 34 + 41 Storefront operations exist and validate against the committed schema | `GeneratedClientValidationTest`: each factory method is called with every optional argument set, the document validated with graphql-java against the stored file, and the counts asserted. Also every method of the 1,829 Admin and 245 Storefront selection classes, with all arguments, as the body of a probe field |
| Generated sources compile | `:shopify:compileJava` |
| The existing `fixtures/admin-graphql` and `storefront` files deserialise into generated types | `FixtureDeserialisationTest`: every root field of every fixture is read by the operation of that name; connections recorded as `edges { node }` are rewritten to `nodes` first |
| A selection over 1,000 points is refused before sending | `ShopifyAdminClientTest.aSelectionOverTheCostLimitIsRefusedBeforeAnythingIsSent` (no request reaches the server), `ShopifyQueryCostTest` |
| Moved tests of 7.3 pass | The legacy tests are untouched and pass (117 and 125) |
| MockWebServer tests for each grant, for refresh rotation, for a 401 followed by a refresh | `ShopifyAuthTest` (authorization code, token exchange, client credentials, refresh, refusals); `ShopifyAdminClientTest.a401IsAnsweredWithOneRefreshAndOneResend` and `.aTokenAboutToExpireIsRefreshedBeforeTheCall` |
| Review finding 1 on the new path | `ShopifyAdminClientTest.aMutationAnsweredWith502IsSentOnceAndWithAnIdempotencyKeyAgain`, `.aThrottledResponseIsSentAgain`; `ShopifyRestClientTest` (429 resent for a write, 502 not) |
| Review finding 2 on the new path | `ShopifyWebhookReceiveContractTest`: the core's `WebhookReceiveContract` plus bytes in two encodings, an altered byte, a spy mapper with no interaction before verification |

**The first full run failed once, in a legacy test.** `GraphQLClientTest` "Should wait as long as Retry-After
says after a 429" ended with a `ReadTimeoutException` of the legacy client against its own mock server; the
other 171 tests of that run passed. At that time the new mock-server tests addressed the mock server as
`localhost`, which cost about ten seconds of name resolution per connection on this machine and made
`:shopify:test` run for five minutes. `MockShopify` now uses `127.0.0.1` (`:shopify:test` takes 32 s). The
second and third full runs passed. The failure was not reproduced and its cause is not proven: the slow run
explains load on the machine, not a five-second silence of a local mock server. The test is unchanged.

## 7. Deviations from the design

| # | Design | Done | Why |
| - | - | - | - |
| 1 | Generated sources in a source set `generated` | In `main`, like the OpenAPI plugin | One convention for both generators (foundation guide section 6) |
| 2 | "A generated GraphQL operation builds a `GraphQlCall`" and carries `ReplaySafety` | It gives `request()` (document, variables) and `replaySafe()`; `ShopifyGraphQl` builds the call | Generated code then needs Jackson only and names no store; the plugin's test project needs no stand-ins of core types |
| 3 | `AdminQueries.product(id).select(p -> p.variants(10, v -> …))`, `AdminMutations.productCreate(input)` | As in section 2: required arguments are parameters, optional ones are methods. `productCreate` has no required argument in 2026-10 (`product`, `media`, deprecated `input`), so it is `productCreate().product(input)` | Mechanical from the schema |
| 4 | Sealed interfaces "for unions and interfaces", with a fallback | Done; the fallback is the nested record `Unknown`, and each record carries `@JsonTypeInfo(use = NONE)` so that a field of a concrete type is not read through its interfaces' type information | Jackson inherits type information from interfaces |
| 5 | `ShopifyApp` holds optional Storefront tokens | `shopify.storefront(store, ShopifyStorefrontAccess.publicToken(…))` | A Storefront token belongs to one store, not to the app |
| 6 | `Throttle.acquire` of the cost throttle waits for the query's cost | `ShopifyAdminClient` reserves the cost before the pipeline; `acquire(HttpCall)` does nothing | The pipeline's throttle sees only the HTTP call (see section 8) |
| 7 | "Bulk operation polling with a JSONL reader" | The reader only. Starting and polling are the generated `bulkOperationRunQuery` and `bulkOperation(id)`; downloading the file is the caller's | The task names the reader; the core transport reads a whole body into memory, which a bulk file must not be |
| 8 | Webhook topic strings derived by rule and compared with the 227 known ones | Not built | No single rule maps the enum to the header (`INVENTORY_LEVELS_UPDATE` → `inventory_levels/update`, `ORDERS_PARTIALLY_FULFILLED` → `orders/partially_fulfilled`), and nothing needs the full table |
| 9 | Storefront: nothing said about cost | No cost check and no client throttle on Storefront | Shopify publishes a complexity limit only for tokenless access, and no rule to compute it |
| 10 | Session token validation, online sessions | Unchanged legacy classes (`JwtTokenValidator`, `session/*`), still Spring beans | Phase A deletes nothing; they move or go in phase B |
| 11 | Starter | Not touched | The Shopify auto-configuration on the new types is `SH-AD`'s |

## 8. Needs a foundation change

None blocks phase B.

| # | Where | Change wanted | Worked around by |
| - | - | - | - |
| 1 | `core.http.Throttle` / `GraphQlCall` | A way to tell the throttle what a call costs: for example `GraphQlCall.cost` (an `Integer`, null for unknown) that `GraphQlInvoker` passes on, and `Throttle.acquire(HttpCall call, int cost)`. A resend inside the pipeline would then reserve again | `ShopifyAdminClient` calls `ShopifyCostThrottle.reserve(cost)` before the pipeline. A request that the pipeline sends again after `THROTTLED` is not reserved a second time; it waits the time the decoder computed |
| 2 | Core | The four classes `Selection`, `Arguments`, `Operation`, `Connection` belong in the core (`…commerce.graphql`) as hand-written code; the plugin now writes a copy into each module's `runtimePackage`. Moving them is: add the package to the core, delete `GenerateGraphQlRuntimeTask` and the `runtimePackage` property | The copy per module. SHOPLINE global gets its own copy |
| 3 | `core.http.HttpTransport` | A streaming read (`Flux<ByteBuffer>` or an `InputStream`) for large downloads such as a bulk result | `BulkJsonlReader` takes an `InputStream` the caller opens |
| 4 | `ApiCallExecutor` | Every response is parsed three times for a GraphQL call: by the throttle (streaming, stops at `extensions`), by the error decoder and by `GraphQlInvoker`. Passing the parsed tree to `ErrorDecoder` would save one | Accepted |
| 5 | Root `build.gradle` / convention | `jacocoTestCoverageVerification` (not part of `check`) would now count about 9,000 generated classes in `shopify` | Nothing; noted in the foundation guide already |

## 9. Confirm with a live store

Each item is one constant or one small class.

| # | Taken from documentation | Affects |
| - | - | - |
| 1 | The schema files come from shopify.dev's proxy, not from a store: that a store's `2026-10` endpoint serves the same schema | `shopify/spec/*.json` |
| 2 | Cost formula of a connection (`2 + first × (1 + node)`), mutation 10, the limit 1,000, and manual field costs; compare with `Shopify-GraphQL-Cost-Debug=1` | `ShopifyQueryCost` (`OBJECT`, `MUTATION`, `CONNECTION`, `LIMIT`) |
| 3 | A throttled response carries `extensions.cost`; fields `requestedQueryCost`, `throttleStatus.{maximumAvailable, currentlyAvailable, restoreRate}` | `ShopifyErrorDecoder.throttleWait`, `ShopifyCostThrottle.update` |
| 4 | `extensions.code` values and their kinds; HTTP 430; that a 200 `INTERNAL_SERVER_ERROR` should not be retried (it is not: the retry rule needs a 5xx status) | `ShopifyErrorDecoder.GRAPHQL_CODES` |
| 5 | Token endpoint: form encoding accepted for all grants; `expiring=1`; response fields `expires_in`, `refresh_token`, `refresh_token_expires_in`; 401 `invalid_request` for a dead refresh token; which other statuses mean "refused" | `ShopifyAuth` (`REFUSED_STATUSES`, `OFFLINE_ACCESS_TOKEN`, `TOKEN_EXCHANGE`, `ID_TOKEN`) |
| 6 | Callback `hmac`: hex digest of the sorted `key=value&…` parameters (the page does not state the encoding; taken from the legacy code) | `ShopifyAuth.validHmac` |
| 7 | The 403 body text for a non-expiring token after 2027-04-01 | `ShopifyErrorDecoder.NON_EXPIRING_REJECTED` |
| 8 | Client credentials: 24 h lifetime, only for stores of the app's organisation (`shop_not_permitted` otherwise) | `ShopifyAuth.clientCredentials`, `ShopifyApp.clientCredentials` |
| 9 | Refresh ahead of expiry by 5 minutes is enough; the old refresh token stays usable until the new one is used | `ShopifyAuth.REFRESH_AHEAD` |
| 10 | REST: bucket 40 and 2/s, header format `32/40`, `Retry-After` as a decimal; Plus stores have 400 and 20/s, which the throttle does not use | `ShopifyRestThrottle` |
| 11 | REST `Link` paging accepts only `limit` and `page_info` on following pages | `ShopifyRestClient.pages` |
| 12 | Storefront header names; whether the buyer IP header is refused with a public token | `ShopifyStorefrontAccess` |
| 13 | Webhook header names and base64 HMAC on a real delivery | `ShopifyWebhookVerifier` |
| 14 | Decimal and Money inputs are accepted as JSON strings | `Selection.Variables.plain` (template), `@JsonFormat` on generated inputs |
| 15 | Bulk JSONL: `__parentId`, and that the type name in a GID is the GraphQL type name | `BulkJsonlReader` |
| 16 | `@idempotent` is accepted exactly on the 16 mutations whose description names it | Generator rule (`idempotencyDirective`) |

## 10. For the adapter (phase B)

**Wiring.** `Shopify.create(app, runtime, baseUrl)` exists; `adapter()` does not. The adapter gets
`shopify.admin(store)` and returns it from `unwrap(ShopifyAdminClient.class)`. `get` → empty comes for free:
`execute` completes empty on `null`. User errors arrive as `ValidationException` with `fieldErrors`.
`MockShopify` in the tests shows a runtime, a mock server and a stored token in a few lines.

**Fixtures.** The mock backend compares `variables`; the generated variable names are the argument names
(`$id`, `$first`, `$after`, `$query`, `$input`, `$product`), a second use of a name gets a number (`$first2`),
and the idempotency key is `$idempotencyKey`. Documents are deterministic strings, so a fixture can also hold
the whole body.

**Cost.** `ShopifyQueryCost.estimate(operation, pageSize)` is what the evidence "each list query at maximum
page size costs at most 1,000" should assert. With the present formula a list of 250 nodes may select nothing
that costs: `2 + 250 × (1 + n) ≤ 1000` gives `n ≤ 2` nested objects per node. A product page with `variants`
must therefore be smaller: `2 + size × (1 + 2 + v × 1)` with 10 variants allows 76 products per page. The
adapter needs a page-size cap per list, and `pageSize` above it is reduced (design 3.5).

**Idempotency.** `inventoryAdjustQuantities` and `inventorySetQuantities` document `@idempotent` and get
`.idempotent(key)`; since 2026-04 the key is required, so the adapter must always pass one (a UUID per request
object). No key is generated by the SDK.

**The Shopify column of design section 5, checked against the stored schema.** It has no "?" cells; these are
the cells that differ from the schema or need a decision:

| Cell | Schema 2026-10 says | For the adapter |
| - | - | - |
| Product `images` ← `media` | `media: MediaConnection!` of the interface `Media`; an image is `MediaImage.image { url altText }` | Select `media(n, m -> m.onMediaImage(i -> i.image(…)))`; costs objects per image |
| Product `options` | `options: [ProductOption!]!` with `name`, `values`, `optionValues` | As designed |
| Variant `barcode` | `ProductVariant.barcode` is **deprecated**; the input `ProductVariantsBulkInput.barcode` is deprecated in favour of `barcodes: [BarcodeInput!]` | Still readable in 2026-10. Decide: read the deprecated field now, or the replacement that the deprecation reason names |
| Variant create, update, delete | `productVariantsBulkCreate(variants, productId)`, `…BulkUpdate`, `…BulkDelete(variantsIds, productId)` | Bulk mutations with one element; they need the product ID, which the unified API passes |
| Variant `price`, `compareAtPrice` | Scalar `Money` (a `BigDecimal`), no currency | Currency from `shop.currencyCode`, read once per store |
| Product create with variants | `ProductCreateInput` has `productOptions` but no variants | `productCreate`, then `productVariantsBulkCreate` (strategy `REMOVE_STANDALONE_VARIANT`), or `productSet`; a failed second step leaves a product (the legacy finding 5 pattern). Decide and record |
| Product delete | `productDelete(input: ProductDeleteInput!)` | — |
| Inventory level | `InventoryItem.inventoryLevels` / `inventoryLevel(locationId)`, `InventoryLevel.quantities(names: ["available"])`, `location { id }` | As designed |
| Inventory `set` | `inventorySetQuantities(input: {reason, name, quantities: [{inventoryItemId, locationId, quantity, changeFromQuantity}]})` with `@idempotent` | `reason` and `name` are required strings: `"correction"` and `"available"` are from the legacy service, to confirm |
| Inventory `adjust` | `inventoryAdjustQuantities(input: {reason, name, changes: [{delta, inventoryItemId, locationId, changeFromQuantity}]})` with `@idempotent` | Same |
| Order `status` | `cancelledAt`, `closed: Boolean!`, `closedAt` | As designed |
| Order `paymentStatus` | `displayFinancialStatus` has `EXPIRED` besides the seven unified values | Map `EXPIRED` → `VOIDED` or `UNKNOWN`; record it |
| Order `fulfillmentStatus` | `displayFulfillmentStatus` has 11 values (`RESTOCKED`, `PENDING_FULFILLMENT`, `OPEN`, `IN_PROGRESS`, `ON_HOLD`, `SCHEDULED`, `REQUEST_DECLINED`, `FULFILLMENT_NOT_REQUIRED` besides the three) | A mapping table is needed; the raw value goes to `ShopifyOrder` |
| Order money | `subtotalPriceSet`, `totalTaxSet` nullable; `totalShippingPriceSet`, `totalPriceSet` non-null; `MoneyBag.shopMoney { amount currencyCode }` | Each is 2 objects of cost |
| Order `shippingAddress` | `MailingAddress`: `zip` (not `postalCode`), `countryCodeV2`, `province` | — |
| Order filters | `orders(query:)` takes search syntax (`created_at:>…`, `updated_at:>…`, `status:`) | The filter strings are not in the schema: from the search syntax documentation, to confirm live |
| Order cancel | `orderCancel(orderId, restock: Boolean!, reason: OrderCancelReason!, notifyCustomer, refundMethod, staffNote)`; `refund` is deprecated; reasons `CUSTOMER, DECLINED, FRAUD, INVENTORY, STAFF, OTHER`. It returns a `job`, not the order | The unified `cancel` returns after the job is started; reading the order at once may show it not yet cancelled (legacy finding 11 pattern) |
| Line `productId`, `variantId` | `LineItem.product`, `.variant` are nullable objects | 2 objects of cost per line |
| Fulfillment create | `fulfillmentCreate(fulfillment: FulfillmentInput!)` with `lineItemsByFulfillmentOrder`, `trackingInfo`, `notifyCustomer`; `fulfillmentCreateV2` is deprecated | Read `order.fulfillmentOrders` first, as designed |
| Fulfillment tracking | `Fulfillment.trackingInfo: [FulfillmentTrackingInfo!]!` (`number`, `company`, `url`): a list | Take the first; update with `fulfillmentTrackingInfoUpdate(fulfillmentId, trackingInfoInput, notifyCustomer)` (the `V2` one is deprecated) |
| Fulfillment status | `FulfillmentStatus`: `SUCCESS`, `CANCELLED`, `ERROR`, `FAILURE`, deprecated `PENDING`, `OPEN` | Map to the unified enum; a cancelled one is `UNKNOWN` (foundation guide section 8) |
| Customer `email`, `phone` | `Customer.email` and `.phone` are **deprecated**; `defaultEmailAddress.emailAddress`, `defaultPhoneNumber.phoneNumber` | As designed (2 objects of cost); `CustomerInput` still writes `email`, `phone` |
| Customer extension | `numberOfOrders: UnsignedInt64!` is a `String` in Java; `amountSpent: MoneyV2!` | — |
| Customer delete | `customerDelete(input: CustomerDeleteInput!)` | — |
| Webhook subscribe | `webhookSubscriptionCreate(topic, webhookSubscription: {uri, format, …})`; `callbackUrl` is deprecated on input and output, `uri` replaces it | Use `uri`. All 13 topics of 5.9 exist as enum constants (`ORDERS_CREATE` … `APP_UNINSTALLED`) |
| Store | `shop { name myshopifyDomain primaryDomain { host } currencyCode ianaTimezone }`; the default locale is not on `Shop`: `shopLocales` returns `[ShopLocale!]!` with `primary` | A second root field in a second request, or a raw document with both |
| `ShopifyProduct.category` | `category: TaxonomyCategory` on read, `category: ID` on write | — |
| `ShopifyProduct.seoTitle`, `seoDescription` | `seo: SEO!` with `title`, `description` | 1 object of cost |
| `ShopifyOrder.presentmentCurrency` | `presentmentCurrencyCode` | — |
| Billing | `appSubscriptionCreate(name, lineItems, returnUrl, …)`, `appPurchaseOneTimeCreate(name, price, returnUrl, …)` exist | Native only |
| `productPublish` (design 5.11 example) | Deprecated: "Use `publishablePublish` instead" | Change the example in the design |

**Capabilities.** Nothing in the schema contradicts the all-"Y" Shopify column of 5.10.

**Starter.** `ShopifyAutoConfiguration` still builds the legacy beans. On the new types it needs `ShopifyApp`
from `commerce.shopify.*` (client ID, secret, scopes, redirect URI, client credentials flag), `Shopify` as a
bean, and its `webhookVerifier()` for the webhook endpoint.

**What phase B deletes** and its replacement here: `client/**` → the core pipeline and `ShopifyRestClient`;
`auth/ShopifyOAuth` → `ShopifyAuth`; `webhook/WebhookProcessor`, `WebhookEventType` → `ShopifyWebhookVerifier`
and the generated `WebhookSubscriptionTopic`; `model/**`, `service/**` → the generated clients. With them go
the Spring, Lombok, okhttp (main), graphql-java (main; the validation test needs it as `testImplementation`),
bcprov and commons-lang3 dependencies of `shopify/build.gradle`.
