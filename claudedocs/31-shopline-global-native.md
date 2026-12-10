# 31 — SHOPLINE global, phase A: the native client and the runtime

Written on 2026-12-09 on branch `astroryan/mc-shopline-global`, on top of `8e31f2a`. It covers the rows `SG-GEN`
(step 1) and `SG-RT` of design section 9.2. The Storefront GraphQL client (`SG-GEN` step 2) and the adapter
(`SG-AD`) are not part of it.

**Nothing here was checked against a real store.** Every HTTP test uses MockWebServer, and every platform fact
comes from the stored OpenAPI file or from the documentation pages listed in `shopline-global/spec/PROVENANCE.md`.
Section 9 lists what a live store must confirm.

## 1. What the native client covers

| | Documented by the platform | In the native client | Missing, and why |
| - | - | - | - |
| Admin REST `v20260901` | 446 operations in the published OpenAPI file (321 paths, 65 tags) | **446 generated**, typed: 65 API classes, 1,020 model classes, 1 client class | Nothing. Research report 11 counted 450 reference pages against 446 operations; the 4 other pages were not identified and are assumed to be overview pages |
| Admin GraphQL | 160 operations in the reference (68 queries, 92 mutations), no schema file | All of them, **untyped**: `ShoplineGlobalAdminGraphQl.raw(document, variables)` | Typed operations: there is no schema to generate from. `SG-LIVE` tries introspection (design 8.5, L6) |
| Storefront GraphQL | 61 queries and 52 mutations in the published introspection file | None. The file is stored (`spec/storefront-v20260901.json`) | Step 2 of `SG-GEN`; it needs the GraphQL generator of `SH-GEN` |
| Webhooks | 134 topic pages | Verification of any delivery; 13 unified topics mapped | No typed payload classes: SHOPLINE publishes no schema file for webhooks. `VerifiedWebhook.json()` and `payloadAs(Class)` read the body |
| App authorization | install request, authorization URL, callback, token create, token refresh | All five (`ShoplineGlobalAuth`) | A private app's token (3 years, renewed by hand in the admin) is stored by the application as `StoreToken.nonExpiring(..)`; the SDK does not renew it |

Not handled by the generated client, as for every platform (guide 27, section 3): paging is not interpreted (the
`link` header is read with `ShoplineGlobalLinkHeader`), and a reading `POST` is not marked replay-safe (deviation 6).

## 2. A native call

```java
CommerceRuntime runtime = CommerceRuntime.builder().build();
ShoplineGlobal shoplineGlobal = ShoplineGlobal.create(ShoplineGlobalApp.builder()
        .appKey("…").appSecret("…").scopes("read_products", "write_products")
        .redirectUri("https://app.example/callback").build(), runtime);
StoreRef store = StoreRef.of(Platform.SHOPLINE_GLOBAL, "acme");             // acme.myshopline.com

// Authorization, once per store: the token is saved in runtime.tokenStore() and refreshed by the pipeline
URI page = shoplineGlobal.auth().authorizationUrl(store, state);
shoplineGlobal.auth().complete(store, callbackQueryParameters, state).block();

ShoplineGlobalAdminApi api = shoplineGlobal.admin(store);
Mono<CreateAProductResponse> created = api.product().createAProduct(CreateAProductRequest.builder()
        .body(CreateAProductBody.builder().product(CreateAProductBodyProduct.builder().title("Shirt").build()).build())
        .build());                                                          // operationId "create-a-product"

// One page of a list and the cursor of the next one
Mono<Page<GetProductsResponseProductsItem>> page1 = api.product()
        .getProductsWithResponse(GetProductsRequest.builder().limit("50").status("active").build())
        .map(r -> new Page<>(r.body().getProducts(), ShoplineGlobalLinkHeader.nextPageInfo(r)));
// next page: GetProductsRequest.builder().limit("50").pageInfo(cursor).build()  (no other filter with page_info)

Mono<JsonNode> companies = shoplineGlobal.adminGraphQl(store)
        .raw("query { companies(first: 10) { nodes { id } } }", null);

VerifiedWebhook webhook = shoplineGlobal.webhookVerifier().verify(new WebhookRequest(bodyBytes, headers, query));
```

The accessor is the tag in camel case (`product()`, `orderManagement()`, `shippingAndFulfillment()`, `webhook()`),
the method is the `operationId` in camel case, and the request class is nested in the API class
(`ProductApi.GetProductsRequest`). Packages: `…shoplineglobal.admin.v20260901` (client), `.api`, `.model`.

## 3. The hand-written runtime

All in `shopline-global/src/main/java/io/github/astroryan/commerce/shoplineglobal/`.

| Class | What it does | Source of the rule |
| - | - | - |
| `ShoplineGlobal` | Entry class. `create(app, runtime)` and `create(app, runtime, baseUrl)`; `admin(store)`, `adminGraphQl(store)`, `auth()`, `webhookVerifier()`. Holds one `ApiCallExecutor` for Admin REST (with the throttle) and one for Admin GraphQL (without), on one `AccessTokenProvider`. Refuses a store ID that ends in `shoplineapp.com` with a message naming `shopline-asia` and `ShoplineAsia`, another platform's store, and a store ID that is not a handle. Constant `API_VERSION` | Design 3.1 (guards), guide 27 section 2 |
| `ShoplineGlobalApp` | App key, app secret, scopes, redirect URI; `toString` never prints the secret | Design 3.1; "App authorization", prerequisites |
| `auth.ShoplineGlobalSigner` | HMAC-SHA256 with the app secret, lower-case hex. GET: parameters without `sign`, sorted by name, joined `k=v&k=v`. POST: body followed by the timestamp. Constant-time comparison | "Generate and verify signatures" and its Go sample |
| `auth.ShoplineGlobalAuth` | `OAuthFlow` and `TokenRefresher`. `verifyInstallRequest(query)`; `authorizationUrl` (`appKey`, `responseType=code`, `scope` with commas, `redirectUri`, `customField` for the state); `complete` checks `sign`, the 10-minute timestamp window, the app key, the handle and `customField`, then `POST /admin/oauth/token/create` with `{"code":…}` and the headers `appkey`, `timestamp`, `sign`, and saves the token; `refresh` is `POST /admin/oauth/token/refresh` without body, signed over the timestamp alone. Refresh starts 30 minutes before expiry | "App authorization", steps 1 to 7 |
| `http.ShoplineGlobalAuthorizer` | `Authorization: Bearer <token>`; data calls are not signed | "GraphQL Admin API reference", the OpenAPI file's security scheme |
| `http.ShoplineGlobalThrottle` | `LeakyBucketThrottle` of 40 with 4 per second, one per store, never corrected (no header exists) | "Rate limiting" |
| `http.ShoplineGlobalErrorDecoder` | `rest(mapper)`: status of 400 or more, message from `{"errors": text}`, `traceId` header as request ID; 402, 423, 433 to 436 are `STORE_UNAVAILABLE`, 405 and 501 `UNSUPPORTED`. `graphQl(mapper)`: also a 200 response with `errors[]`, kind from `extensions.code` (`TOO_MANY_REQUESTS` and `REQUEST_LIMIT_EXCEEDED` are `RATE_LIMITED` and sent again). `tokenFailure(..)`: the envelope `{code, i18nCode, message, traceId}` of the token endpoints | "HTTP status codes", "GraphQL Admin API reference", "App authorization" error tables; design 3.4, 3.6 |
| `webhook.ShoplineGlobalWebhookVerifier` | `X-Shopline-Hmac-Sha256` against the HMAC-SHA256 of the raw body, accepted as base64 **or** hex; store from `X-Shopline-Shop-Domain`, topic from `X-Shopline-Topic`, delivery ID from `X-Shopline-Webhook-Id`. Nothing is parsed before the signature matched | "Webhooks overview"; design 3.7 |
| `webhook.ShoplineGlobalWebhookTopics` | The 13 unified topics and their SHOPLINE names, both directions (`platformTopic`, `unified`) | "Event Identification" of 13 topic pages |
| `admin.ShoplineGlobalLinkHeader` | `nextPageInfo(response)`, `previousPageInfo(response)` from the `link` header | "Paging mechanism" |
| `graphql.ShoplineGlobalAdminGraphQl` | Raw client: `raw(document, variables)` returns `data` as `JsonNode`, `raw(.., Class<T>)` as a class of the caller. A mutation is `UNSAFE`, a query `SAFE` (`GraphQlOperationInspector.isMutation`) | Design 4.4; guide 27 rule 2 |

Retry is the core's `RetryPolicy.STANDARD`, unchanged: SHOPLINE sends no `Retry-After`, so a 429 waits 1, 2, 4 s.

## 4. Schema files

| File | Bytes | Content |
| - | - | - |
| `shopline-global/spec/openapi-v20260901.json` | 4,813,887 | Admin REST, as published |
| `shopline-global/spec/storefront-v20260901.json` | 363,933 | Storefront introspection result, as published; not used by the build yet |
| `shopline-global/spec/sources.json` | | URL, registry tag (MD5 of the gzip file) and SHA-256 per file, written by the script |
| `shopline-global/spec/PROVENANCE.md` | | Source URLs, date, checksums, how the files were found, the defects and their repairs, the pages read |
| `shopline-global/spec/tools/fetch_specs.py` | | The rebuild script |

Rebuild: `python3 -I shopline-global/spec/tools/fetch_specs.py <cache-directory> [version]`. It reads SHOPLINE's
registry, downloads the two files of the version (three sequential requests with a pause, cached), checks each
against the registry's MD5 tag and writes the files. On 2026-12-09 both tags matched. A build never runs it.

There is no `overrides.json`: every repair is structural and is in `ShoplineGlobalRules` in
`shopline-global/build.gradle` (the per-operation servers, three misnamed path parameters, a parameter without
schema, `type: map`, the formats `float64` and `float32`, the name `ErrorResponse`, and two kinds of parser noise).

## 5. Generation time, classes, size

One `./gradlew clean build integrationTest --rerun-tasks --profile` on this machine (Apple silicon, JDK 23):

| | |
| - | - |
| `normaliseOpenApiAdmin` | 0.4 s |
| `generateOpenApiAdmin` | 4.2 s |
| `compileJava` of the module | 6.5 s |
| Generated `.java` files | 1,086 (65 API, 1,020 models, 1 client), 7.3 MB |
| Class files of the module | 3,397, 10.3 MB (11 hand-written source files among them) |
| `commerce-sdk-shopline-global-2.0.0.jar` | 4.44 MB |
| `…-sources.jar` | 1.85 MB |
| `jacocoTestReport` of the module | 4.7 s |

## 6. Evidence

| Evidence (design 9.2 and the Task) | Where | Result |
| - | - | - |
| `./gradlew clean build integrationTest --rerun-tasks` | whole build | BUILD SUCCESSFUL, 70 tasks executed, no failed test |
| Test counts of untouched modules | test result files | core 252 (2 skipped), shopify 117 unit and 125 integration, starter 18, build-logic 29, openapi-client-test 7: all unchanged |
| Tests of this module | `:shopline-global:test` | 80, 0 failed, 0 skipped |
| 446 operations generated and compiled | `ShoplineGlobalAdminApiTest.allOperationsOfTheSpecificationAreGenerated` (reflection over the compiled client) | 65 API classes, 446 operations |
| Two runs give the same class names | `generateOpenApiAdmin --rerun-tasks` twice, SHA-256 over the file names and over the contents | 1,086 files both times; the digest of the names (`efd56acf…`) and of the contents (`23888417…`) are equal, and so is the normalised file |
| One call per verb against MockWebServer | `ShoplineGlobalAdminApiTest`: `get…`, `post…`, `put…`, `delete…` | path, query, bearer header, body without nulls, typed response, `link` cursor, `Void` |
| The repaired paths | same class | the misnamed path parameter fills `{customer_id}`; a Payments APP operation goes to `/payments_apps/openapi/v20260901/…` |
| Signature tests for GET and POST signing | `ShoplineGlobalSignerTest` (4) | RFC 4231 vector; GET and POST signatures equal values computed outside the SDK with Python's `hmac` |
| Token create and refresh on MockWebServer | `ShoplineGlobalAuthTest` (8) | paths, headers, signature over body + timestamp, token and expiry saved; forged, stale, foreign callbacks send nothing; `OAUTH_CODE_INVALID` and `STORE_NOT_INSTALL_APP` need reauthorization, `REQUEST_FREQUENTLY` does not |
| Refresh inside the pipeline | `ShoplineGlobalAdminApiTest` | a token 60 s from expiry is refreshed before the call; a 401 causes one refresh and one resend of a `POST` |
| The verifier accepts base64 and hex and rejects an altered body | `ShoplineGlobalWebhookVerifierTest` (9, 3 of them the kit's `WebhookReceiveContract`) | both encodings (hex in either case) accepted; an altered body refused in both; missing signature or foreign domain refused |
| Throttle test at 4 per second | `ShoplineGlobalThrottleTest` (2) | 40 permits at once, the next 8 take about 2 s; stores do not share a bucket |
| Error decoding | `ShoplineGlobalErrorDecoderTest` (37 with parameters) | 17 statuses, 8 GraphQL codes, 7 token codes, odd bodies |
| Retry rule on this platform | `ShoplineGlobalAdminApiTest`, `ShoplineGlobalAdminGraphQlTest` (4) | 429 and a GraphQL throttle code in a 200 are sent again; a `POST` and a mutation answered with 502 are sent once; a query answered with 502 is sent again |
| Paging helper | `ShoplineGlobalLinkHeaderTest` (4) | the documentation's header examples, both spacings, `prev` |

## 7. Deviations from the design

| # | Design | Done instead | Reason |
| - | - | - | - |
| 1 | `ShoplineGlobalApp`: app key, app secret, scopes (3.1) | Plus `redirectUri` | The authorization URL requires `redirectUri`; `OAuthFlow.authorizationUrl(store, state)` has no parameter for it |
| 2 | Base URL of the generated client `…/admin/openapi/v20260901`, paths such as `/products/products.json` (4.4, `RestInvoker` Javadoc) | Base URL is the host; generated paths are `/admin/openapi/v20260901/products/products.json` | Two operations live under `/payments_apps/openapi/v20260901`. With the server's path in each operation's path one invoker serves all 446, and a path is what the platform documents after its host, which is what `create(app, runtime, baseUrl)` promises |
| 3 | `CreateAProductRequest.builder().product(body)` (4.4) | `.body(CreateAProductBody…)`, accessor `product()` not `products()` | The pipeline's convention (report 26, deviation 3); the tag in the file is "Product" |
| 4 | Webhook topic `orders/update` (5.9) | `orders/updated`; `orders/update` is also read as `ORDER_UPDATED` | The topic's reference page says `orders/updated`; the overview page uses `orders/update` only as a header example |
| 5 | "app install-status topic ?" for `APP_UNINSTALLED` (5.9) | Topic `apps/installed_uninstalled`; unified `APP_UNINSTALLED` only when the body's `operate` is `UNINSTALL`, otherwise `UNKNOWN` | One topic carries installs and uninstalls |
| 6 | A `POST` that only reads may be marked `SAFE` (guide 27, rule 2) | None is marked | Candidates exist (`/locations/list.json`, `/customers/addresses/list.json`, `/customers/query_user_by_email.json`, `/transactions/query.json`, `/store/page/customize/list.json` and `count.json`), but "reads only" is not stated by the file. Unmarked is the safe side: not sent again after a 5xx |
| 7 | "Commit `openapi-v20260901.json` … `NormaliserRules` and overrides" | No `overrides.json` | Nothing needed a hand correction of a single operation |
| 8 | One `ErrorDecoder` (3.6) | One class, two instances (`rest`, `graphQl`) | The REST instance never parses a 200 body (lists can be 8 MB); only GraphQL reports errors with status 200 |
| 9 | Storefront file "goes through the GraphQL generator" (4.4) | Stored only | Step 2 |
| 10 | `ShoplineGlobal` rejects a store ID ending in `shoplineapp.com` | Also rejects any store ID that is not a handle (`acme.myshopline.com`, another platform) | Such an ID would build the host `acme.myshopline.com.myshopline.com` |

A private app (token from the store admin) can be used by saving `StoreToken.nonExpiring(token)`; `refresh` then
fails with `REAUTHORIZATION_REQUIRED` on a 401 instead of calling the token endpoint. `ShoplineGlobalApp` still needs
an app key and secret; whether a private app has a secret that signs its webhooks was not read.

## 8. Needs a foundation change

None blocks phase A or B. In order of use to the adapter:

1. **Names after merging identical schemas cross resources** (`SchemaHoister.mergeIdentical`: the shortest name
   wins). In this client the product image is `CreateAVariantBodyVariantImage`, every count response is
   `GetProductCountResponse` (also the webhook count), a money set is `CancelOrderResponseOrderTotalTaxSet`, money is
   `AddACustomProductBodyRequestPrice`. Names are stable and compile, but mislead. Wanted: when the merged schemas
   come from different operations, prefer a name built from the last property names they share (`Image`,
   `CountResponse`), or let a rule give a list of preferred names. Worked around for one schema by declaring
   `ErrorResponse` in the rules.
2. **`RestInvoker.create` Javadoc** gives `https://acme.myshopline.com/admin/openapi/v20260901` as the example
   base URL; this module passes the host (deviation 2). Wanted: change the example to `https://acme.myshopline.com`.
3. **The generator logs** `Failed to get the schema name: null` and `Ignoring complex example on request body`
   once per run for this file; harmless, the output is complete. Not traced to an operation.
4. **`jacocoTestCoverageVerification`** (80 %) would fail with 1,085 generated classes in `main`, as guide 27
   section 8 already says; it is not part of `check`.
5. **MockWebServer and `localhost`**: a test that passes `server.url("/")` (host `localhost`) to the Reactor
   Netty transport waits 10 s per new connection on this machine (the name is tried on IPv6 first). The core's
   tests use `127.0.0.1`. Worth one line in guide 27, section 4.3, if `MockContractBackend` hands out
   `localhost`; not checked here.

## 9. Confirm with a live store

| # | Fact taken from documentation | Class or constant it affects |
| - | - | - |
| 1 | Webhook signature encoding: base64 (header example) or hex (Go sample). Remove the other one | `ShoplineGlobalWebhookVerifier.signatureMatches` |
| 2 | `X-Shopline-Shop-Domain` is always `{handle}.myshopline.com`, also for a store with a custom domain | `ShoplineGlobalWebhookVerifier` (`DOMAIN_SUFFIX`) |
| 3 | Topic names, above all `orders/updated` against `orders/update`, and `operate` = `UNINSTALL` | `ShoplineGlobalWebhookTopics` |
| 4 | GET signature: computed over decoded parameter values (the Go sample) or URL-encoded ones (the page's text). Differs only for values with special characters (`customField`) | `ShoplineGlobalSigner.signQuery` |
| 5 | Refresh without body is signed over the timestamp alone; `Content-Type: application/json` is accepted without a body | `ShoplineGlobalAuth.tokenCall` |
| 6 | Token endpoints: whether a failure has HTTP status 500 or 200 with `code: 500`; the real `i18nCode` values; `expireTime` format | `ShoplineGlobalErrorDecoder.tokenFailure`, `TOKEN_CODES`; `ShoplineGlobalAuth.expiry` |
| 7 | An expired token can still be refreshed (the call needs no token); old token valid 5 minutes after refresh; how soon after creation a refresh is refused | `ShoplineGlobalAuth.REFRESH_AHEAD`, `TOKEN_LIFETIME` |
| 8 | Timestamp window of 10 minutes on callbacks; the callback's `appkey` and `handle` parameter names | `ShoplineGlobalAuth.TIMESTAMP_WINDOW`, `verifySigned` |
| 9 | Real error bodies, especially 401 and 403: `errors` a string, and `traceId` as a response header | `ShoplineGlobalErrorDecoder.decode` |
| 10 | 405 and 501 mean "not available" (`UNSUPPORTED`); 433 to 436 are not worth a resend | `ShoplineGlobalErrorDecoder.kindOf` |
| 11 | GraphQL: error codes in a 200 response, `TOO_MANY_REQUESTS` and `REQUEST_LIMIT_EXCEEDED` mean "not processed" | `ShoplineGlobalErrorDecoder.GRAPHQL_CODES` |
| 12 | 4 requests per second, burst 40, per app and store; no rate header; whether "unlimited" stores exist | `ShoplineGlobalThrottle.BURST`, `REQUESTS_PER_SECOND` |
| 13 | `link` header format and that `page_info` alone (with `limit`) continues a list | `ShoplineGlobalLinkHeader` |
| 14 | The two Payments APP operations are served under `/payments_apps/openapi/v20260901` on the store's host with the same bearer token | `ShoplineGlobalRules` in `build.gradle` |
| 15 | The three repaired path parameters (`DELETE /orders/{id}.json`, customer address get and delete) | `ShoplineGlobalRules` |
| 16 | `type: map` properties (`values_images`, `values_colors`, `receipt`) are JSON objects | `ShoplineGlobalRules` |
| 17 | Operations typed without a response body answer without one or with a body that may be ignored (30 operations) | generated `Void` operations |
| 18 | Admin GraphQL answers introspection (design L6); the endpoint path `/admin/graph/v20260901/graphql.json` | `ShoplineGlobal` (endpoint), `spec/` |
| 19 | Whether `v20261201` is stable (design L9) | `ShoplineGlobal.API_VERSION`, the spec file, the package name |
| 20 | The stored OpenAPI file against reality in general: IDs as strings, money as strings, dates as strings with offset | generated models |

## 10. For the adapter (phase B)

### 10.1 Things that cost time if not known

- **There is no "get one order" operation.** `/orders/{id}.json` has only `PUT` and `DELETE`. `orders().get(id)`
  is `orderManagement().getOrders(GetOrdersRequest.builder().ids(id).build())` and an empty list is "not found".
- **The same resource has several generated classes**, because the file's inline schemas differ per operation:
  the product is `GetAProductResponseProduct` (24 fields), `CreateAProductResponseProduct` (24),
  `UpdateAProductResponseProduct` (25) and `GetProductsResponseProductsItem` (30, a superset); the variant has
  four. Write one mapper per resource on the widest class and bring the others to it with
  `runtime.mapper().convertValue(other, GetProductsResponseProductsItem.class)` (all models are lenient).
  The customer is shared (`GetACustomerResponseCustomer` for get and list), and so are many nested types.
- **Everything scalar is a `String`**: IDs, money (`"100.00"`), dates (`2025-06-05T15:41:02+08:00`, parse with
  `OffsetDateTime.parse(..).toInstant()`), and also the query parameters `limit`, `ids`, `status`,
  `created_at_min`. Exceptions: `inventory_quantity`, `available`, `quantity` are `Integer`; the webhook
  subscription `id` and the store `id` are `Integer` in the file (overflow is possible if real IDs are long: live).
- **Paging**: `…WithResponse` plus `ShoplineGlobalLinkHeader.nextPageInfo`. With a cursor send only `page_info`
  and `limit`. The cursor of the unified API is the `page_info` string.
- **Inventory is addressed by `inventory_item_id`**, read from the variant: `get(productId, variantId)` is two
  requests (variant, then `GET /inventory_levels.json?inventory_item_ids=`). A level has `variant_id`.
- **Errors arrive decoded**: `NOT_FOUND` is HTTP 404; a GraphQL `DATA_NOT_EXIST` is `NOT_FOUND` too.
- **The mock backend** passes its URL to `ShoplineGlobal.create(APP, runtime, baseUrl)`; fixture paths are then
  `/admin/openapi/v20260901/products/products.json`. Use `127.0.0.1`, not `localhost` (section 8, item 5).
- **Webhook subscription**: `webhook().subscribeToAWebhook` with `topic` from
  `ShoplineGlobalWebhookTopics.platformTopic(topic)`, `address` and `api_version = ShoplineGlobal.API_VERSION`;
  get, update and delete use `/{id}/webhooks.json`. `APP_UNINSTALLED` subscribes to `apps/installed_uninstalled`,
  which also delivers installs (they arrive as `UNKNOWN`).
- **`ShoplineGlobal.adapter()`** does not exist yet; phase B adds it. The starter's
  `ShoplineGlobalAutoConfiguration` is untouched; its properties under `commerce.shopline-global.*` must supply
  what `ShoplineGlobalApp` takes (app key, app secret, scopes, redirect URI).
- No write is ever replayed after a 5xx; the adapter's Javadoc should say how to check (list by `title`/`handle`
  for products, `name` for orders).

### 10.2 Operations per unified capability (all exist in the generated client)

| Capability | Operation (`api.<tag>().<method>`) | Path after `/admin/openapi/v20260901` |
| - | - | - |
| `PRODUCT_GET` / `_LIST` | `product().getAProduct` / `getProducts` (filters: `ids`, `status`, `title`, `vendor`, `handle`, `collection_id`, `created_at_min/max`, `updated_at_min/max`) | `/products/{product_id}.json`, `/products/products.json` |
| `PRODUCT_CREATE` / `_UPDATE` / `_DELETE` | `product().createAProduct` / `updateAProduct` / `deleteAProduct` | same paths |
| `VARIANT_LIST` / `_GET` | `productVariant().getVariantsForAProduct` / `getAProductVariant` (no product ID in the path) | `/products/{product_id}/variants.json`, `/products/variants/{variant_id}.json` |
| `VARIANT_CREATE` / `_UPDATE` / `_DELETE` | `createAVariant` / `updateAVariant` / `deleteAVariant` | `/products/{product_id}/variants.json`, `/products/variants/{variant_id}.json`, `/products/{product_id}/variants/{variant_id}.json` |
| `INVENTORY_GET` / `_SET` / `_ADJUST` | `inventory().getInventoryQuantities` / `setTheInventoryQuantity` / `adjustTheInventoryQuantity` | `/inventory_levels.json`, `/inventory_levels/set.json`, `/inventory_levels/adjust.json` |
| `LOCATION_LIST` | `location().getLocations` | `/locations/list.json` |
| `ORDER_GET` / `_LIST` | `orderManagement().getOrders` (filters: `ids`, `status`, `financial_status`, `fulfillment_status`, `created_at_min/max`, `updated_at_min/max`, `name`, `email`) | `/orders.json` |
| `ORDER_CANCEL` | `orderManagement().cancelOrder` (`cancel_reason`, `restock`, `email` = notify, `refund_type`, `amount`) | `/orders/{id}/cancel.json` |
| `FULFILLMENT_LIST` / `_CREATE` | `shippingAndFulfillment().queryAllFulfillmentsForAnOrder` / `createAFulfillmentBasedOnAnOrder` | `/orders/{order_id}/fulfillments.json` |
| `FULFILLMENT_UPDATE_TRACKING` | `shippingAndFulfillment().updateTrackingNumber` (`tracking_info`: `company`, `number`, `url`) | `/orders/{order_id}/fulfillments/{fulfillment_id}/update_tracking.json` |
| `CUSTOMER_GET` / `_LIST` | `customerInformation().getACustomer` / `getCustomers` (`ids`, `created_at_min/max`, `updated_at_min/max`) | `/customers/v2/{id}.json`, `/v2/customers.json` |
| `CUSTOMER_CREATE` / `_UPDATE` / `_DELETE` | `createACustomer` / `updateACustomer` / `deleteCustomerInformation` | `/customers.json`, `/customers/{id}.json` |
| `WEBHOOK_LIST` / `_SUBSCRIBE` / `_UNSUBSCRIBE` | `webhook().getAListOfSubscribedWebhooks` / `subscribeToAWebhook` / `unsubscribeFromAWebhook` | `/webhooks.json`, `/{id}/webhooks.json` |
| `STORE_GET` | `store().queryStoreInformation` (`data`: `name`, `domain`, `currency`, `iana_timezone`, `language`) | `/merchants/shop.json` |

So every "?" of the SHOPLINE global column in design 5.10 (`ORDER_CANCEL`, `FULFILLMENT_UPDATE_TRACKING`) is **Y**
by the file. Fulfillment also exists per fulfillment order (`/fulfillments/fulfillments.json`); the order-based
operations above are the ones the design names.

### 10.3 The "?" cells of design section 5, SHOPLINE global column

Settled from the stored file (the field exists with this name in the response schema):

| Table | Cell | Result |
| - | - | - |
| 5.4 | `descriptionHtml` = `body_html` | Settled |
| 5.4 | `status` = `status` | Field settled, a `String`; **values open** (the file has no enum anywhere) |
| 5.4 | `inventoryQuantity` = `inventory_quantity` | Settled, `Integer`, read only (absent from the create and update bodies) |
| 5.4 | (no "?") `tags` | Confirmed: `String` on read, `List<String>` on write. `images` = `media[]` with `src`, `alt`, `content_type` |
| 5.4 | (no "?") variant | `inventory_tracker` (boolean) confirmed; shipping flag is `required_shipping`, but `require_shipping` in the variants of "get a product" |
| 5.5 | `set` = `inventory_levels/set` | Settled: body `inventory_item_id`, `location_id`, `available` |
| 5.5 | `adjust` = `inventory_levels/adjust` | Settled: `available_adjustment` |
| 5.6 | `number` = `name` | Settled |
| 5.6 | `subtotal` = `subtotal_price` | Settled (also `current_subtotal_price`) |
| 5.6 | `shippingTotal` = `total_shipping_price` | **Not in the file.** Only `total_shipping_price_set.shop_money` exists: use it |
| 5.6 | `taxTotal` = `total_tax` | Settled |
| 5.6 | `total` = `total_price` | **Not in the file.** `current_total_price` exists (and `total_outstanding`, `total_line_items_price`): use `current_total_price`; whether it is the order total after edits and refunds is **open** |
| 5.6 | `customerId` = `customer.id` | Settled |
| 5.6 | `email` = `email` | Settled |
| 5.6 | `shippingAddress` = `shipping_address` | Settled: `first_name`, `last_name`, `name`, `company`, `address1`, `address2`, `city`, `province`, `zip`, `country_code`, `phone` |
| 5.6 | `cancelledAt` = `cancelled_at` | Settled |
| 5.6 | order line `total` | **Not in the file.** A line has `price`, `quantity`, `discount_allocations[]`: compute price × quantity − discounts, or leave `null`; **open** for the owner |
| 5.7 | tracking = `tracking_number`, `tracking_company`, `tracking_url` | Settled on read and create; update takes `tracking_info {company, number, url}`. Create's line items are `{id, quantity}` with `id` typed `integer` in the file although line IDs are strings elsewhere: **open** (live) |
| 5.9 | `products/create`, `/update`, `/delete` | Settled from the topic pages |
| 5.9 | `customers/create`, `/update`, `/delete` | Settled |
| 5.9 | `inventory_levels/update` | Settled |
| 5.9 | app install-status topic | Settled: `apps/installed_uninstalled` with `operate` (deviation 5) |
| 5.9 | (no "?") `ORDER_UPDATED` | Corrected to `orders/updated` (deviation 4) |
| 5.10 | `ORDER_CANCEL`, `FULFILLMENT_UPDATE_TRACKING` | Y |

Still open after the file, for `SG-LIVE` (design L9, L12): the values of `status`, `financial_status` and
`fulfillment_status`; required fields on product creation (the file marks none); the per-endpoint `limit`
maximum; `current_total_price` as the total; the type of fulfillment line IDs; customer `gender` (a `String` on
read, an `Integer` on write).

Extension fields named by the design exist: product `subtitle`, `spu`, `product_category`,
`standard_category_id` (list and update only), `path` (get only); order `buyer_note`, `po_number`, `note`
(the design's `orderNote`: the file has `note`, not `order_note`), `company` (object; the design's
`companyLocationId` is inside it or absent: check), and **no `market_region_country_code`** in the order of
`get-orders`.
