# 33 — Cafe24 phase A: the native client and the runtime

Written on 2026-12-09 on branch `astroryan/mc-cafe24`, on top of `8e31f2a`. It covers the rows `C24-GEN` and
`C24-RT` of design section 9.2 (sections 4.6 and 4.2). The adapter (`C24-AD`) is phase B and is not started.

**Nothing here was checked against a real Cafe24 mall.** The specification is Cafe24's public reference as read
on 2026-12-09; every HTTP test uses MockWebServer. Section 9 lists what a mall must confirm.

## 1. What the native client covers

| API | Operations Cafe24 documents (sidebar, report 12) | Decoded | Generated methods | Missing |
| - | - | - | - | - |
| Admin | 533 | 533 | 533 (GET 253, POST 91, PUT 136, DELETE 53) in 115 API classes | 0 |
| Front | 18 | 18 | 18 in 8 API classes | 0 |
| Customer (OIDC) | 6 | 6 | 6 in 2 API classes | 0 |
| **Total** | **557** | **557** | **557** | **0** |

Not in the client, and why:

- `POST /admin/orders`, `GET /admin/items`, `GET /admin/items/count`: named only in Cafe24's changelog, no
  reference page, so no schema exists to generate from. They are added through an `overrides` file once a mall
  shows they can be called (design 4.6).
- The Analytics, D.Collection, PG and MCP APIs: other hosts and other app types, outside section 4.6.
- The OIDC flow of the Customer API (PKCE, `id_token`): the six operations are generated; the caller brings the
  shopper's access token (section 7, deviation 6).

`Cafe24SpecExamplesTest` proves the coverage on the whole surface, not on a sample: for each of the 557
operations it finds the generated method and reads the documentation's own success example with the generated
response class, and each of the 230 request examples with the generated body class, with the SDK's mapper.

## 2. A native call

```java
CommerceRuntime runtime = CommerceRuntime.builder().build();
Cafe24 cafe24 = Cafe24.create(Cafe24App.builder()
        .clientId("…").clientSecret("…").scopes("read_order", "write_product")
        .redirectUri("https://app.example/callback").webhookKey("…").frontApiKey("…").build(), runtime);
StoreRef mall = StoreRef.of(Platform.CAFE24, "acmemall");          // the mall ID

// authorization, once per mall: send the merchant to the URL, then finish in the callback
URI url = cafe24.auth().authorizationUrl(mall, state);
cafe24.auth().complete(mall, callbackQuery, state).block();        // saves the token pair

// a read; shop 2 of the mall; date filters are text, as the documentation writes them
Mono<GetOrdersResponse> orders = cafe24.admin(mall).orderOrders().getOrders(GetOrdersRequest.builder()
        .shopNo(2).startDate("2026-12-01").endDate("2026-12-09").embed("items,receivers").limit(100).build());

// a write: the envelope {"shop_no": …, "request": {…}} is the generated body class
cafe24.admin(mall).productProducts().postProducts(PostProductsRequest.builder().body(PostProductsBody.builder()
        .request(PostProductsBodyRequest.builder().productName("Shirt").supplyPrice(new BigDecimal("9000.00")).build())
        .build()).build());

cafe24.front(mall).productProducts().getProducts(…);               // Front API, Basic with the front key
cafe24.customer(mall, shopperAccessToken).customerOrderCustomers().getCustomersOrders(…);
cafe24.webhookVerifier().verify(new WebhookRequest(bodyBytes, headers, query));
```

Conventions of the generated code (those of report 26, with Cafe24's names):

- Accessor = category and resource group of the reference sidebar: `orderOrders()`, `productProducts()`,
  `storeProducts()`, `privacyCustomersprivacy()`. The group alone is not unique (`products` exists under
  product, store, privacy and personal).
- Method = Cafe24's own `operationId`: `getOrders`, `getOrdersByOrderId`, `postOrdersByOrderIdShipments`,
  `putProductsByProductNoVariantsByVariantCodeInventories`. Each has the title of its reference page as Javadoc.
- Models are named after operation and property: `GetOrdersResponse`, `GetOrdersResponseOrdersItem`,
  `PostProductsBodyRequest`. Structurally identical schemas are one class (the error body of every operation is
  `GetAppsResponse400Error`).
- A bulk call that succeeds in part answers 207: the response class of such an operation has `getErrors()`, and
  `…WithResponse(..)` gives the status.

## 3. The hand-written runtime

Package `io.github.astroryan.commerce.cafe24`. All on the core's SPI types; no class holds a retry of its own.

| Class | What it does | Source of the rule |
| - | - | - |
| `Cafe24` | Entry class: `create(app, runtime)`, `create(app, runtime, baseUrl)`; one `ApiCallExecutor` per API (Admin, Front, Customer) with the throttle of every mall; `admin(store)`, `front(store)`, `customer(store, shopperToken)`, `auth()`, `tokens()`, `webhookVerifier()` | guide 27 section 2; design 4.6 |
| `Cafe24App` | Client ID, client secret, scopes, redirect URI, webhook key, optional Front API key; `toString` prints no secret | design 3.1 |
| `http.Cafe24Urls` | `https://{mall_id}.cafe24api.com` + `/api/v2/admin`, `/api/v2`, `/api/v2/oauth/…`; or the base URL of a mock server. Refuses a store of another platform and a mall ID that is not a host label | report 12, 1.1; the `servers` of the decoded operations |
| `http.Cafe24Authorizer` | `X-Cafe24-Api-Version: 2026-09-01` and `Content-Type: application/json` on every request; Admin `Bearer`; Front Basic `client_id:front_api_key`, or `X-Cafe24-Client-Id` without a key; Customer: fixed headers only | report 12, 1.3, 4.2, 5.4 |
| `http.Cafe24Throttle` | One per mall and API. Leaky bucket 40, 2/s, corrected from `X-Api-Call-Limit: used/limit`. `X-Cafe24-Call-Remain` / `-Time-Remain` pause every call of the mall, unless the matching `-Usage` header is below 100. A 429 pauses for `Retry-After`. A pause over one minute fails at once with `RateLimitedException` naming the wait | report 12, 5.1; design 3.4 |
| `http.Cafe24ErrorDecoder` | `{"error": {code, message, more_info}}` and `{"errors": [...]}`; kind by HTTP status; a 403 whose message says "uninstalled app" → `REAUTHORIZATION_REQUIRED`; `(parameter.x)` at the end of a message → field error `x`; `X-Trace-ID` → request ID; 207 is no failure | report 12, 5.5; design 3.6 |
| `http.Cafe24PagingLimits` | `limit` and `offset` maxima of a list (`ADMIN_ORDERS` 1000/15000, `ADMIN_PRODUCTS` 100/5000, `ADMIN_CUSTOMERS_PRIVACY` 1000/8000, `FRONT_PRODUCTS` 100/5000); `limit(wanted)`, `allows(offset)`, `readAll(pageSize, (limit, offset) -> rows)`, which stops on a short page and fails with `VALIDATION` when rows may exist beyond the cap | the `maximum` of the parameters in the committed spec (a test compares) |
| `auth.Cafe24Auth` | `OAuthFlow` and `TokenRefresher`. Authorization URL on the mall's host with `mall.` scopes; `complete` checks `state`, exchanges the code, saves the pair; `refresh` uses the refresh token once; `verifyAppLaunch(query)` checks the HMAC and names the mall | report 12, 4.1, 4.4 |
| `auth.Cafe24TokenEndpoint` (package-private) | `POST /api/v2/oauth/token`, Basic client authentication, form body. `invalid_grant` and `invalid_token` → `REAUTHORIZATION_REQUIRED`; everything else by status. Lifetimes = `expires_at − issued_at` on the local clock | OAuth guide, token response and error section |
| `auth.Cafe24AppLaunch` (package-private) | The signature: parameters without `hmac`, sorted, URL-encoded, HMAC-SHA256 with the client secret, Base64 | report 12, 4.4 and "not verified" 7 |
| `webhook.Cafe24WebhookVerifier` | `X-API-Key` against the app's webhook key with `MessageDigest.isEqual`; only then the body is parsed; store from `resource.mall_id`, topic = event number, delivery ID = `X-Trace-ID`; the 13 event numbers of design 5.9 map to unified topics | report 12, 6; design 3.7, 5.9 |

Rotation: the refresh runs only inside `TokenStore.refreshExclusively` (core), which saves the new pair before it
returns it. A refresh that fails leaves the stored pair; only `invalid_grant` / `invalid_token` ask for a new
authorization. A response lost after Cafe24 rotated cannot be repaired by any client: the next refresh is
rejected and the merchant authorizes again (Javadoc of `Cafe24Auth`).

The request envelope and `shop_no` need no hand-written code: section 7, deviation 3.

## 4. The schema files

| File | Size | Operations |
| - | - | - |
| `cafe24/spec/admin-2026-09-01.json` | 6.7 MB | 533 |
| `cafe24/spec/front-2026-09-01.json` | 0.25 MB | 18 |
| `cafe24/spec/customer-2026-09-01.json` | 0.12 MB | 6 |
| `cafe24/spec/PROVENANCE.md` | | source URLs, date, method, what is left out, rebuild |
| `cafe24/spec/extract-report.md` | | written by the script: counts, SHA-256, failures |
| `cafe24/spec/tools/extract.py` | | the rebuild script (Python 3 standard library only) |

Source: `https://apidocs.cafe24.com/en/docs/{admin,front,oidc}/…`, read once on 2026-12-09 with 551 sequential
requests and a pause of 0.5 s; no request failed. Rebuild:
`python3 -I cafe24/spec/tools/extract.py --cache <directory>`; with the same cache a rerun fetches nothing and
writes the same bytes (done once here, to add the page titles). A build never runs it.

One finding changed the method of report 12: the static HTML of a page does not name the page's chunk (the
research saw it through a rendering browser). The script reads the site's two bundles instead and maps route →
chunk name → content hash. This also halves the requests.

The script's report:

```
admin-2026-09-01.json     pages 534, decoded 533 of 533 (DELETE 53, GET 253, POST 91, PUT 136), failed: none
front-2026-09-01.json     pages 19,  decoded 18 of 18 (GET 17, POST 1), failed: none
customer-2026-09-01.json  pages 7,   decoded 6 of 6 (GET 4, POST 2), failed: none
pages without an operation: the three introductions
```

### 4.1 The rules (`Cafe24Rules` in `cafe24/build.gradle`)

The files are the documentation unchanged. Report 12 found three systematic defects in five operations; in 557
the declared type and the documentation's own example disagree in about 1,300 places, of more kinds (counted by a comparison script, not by the build). One rule
covers them: **where the example and the declared type disagree, the example decides.**

| Defect | Count | Repair | Shown on (`Cafe24SpecDefectsTest`) |
| - | - | - | - |
| A list typed as the object of one element | 208 responses, 73 requests | array of that object | `getOrders`: `orders` |
| Money typed `number`, written as a string | 277 responses, 65 requests | `string` / `format: number` → `BigDecimal`, written as a string | `getProductsByProductNo`: `price` |
| Front operations declare OAuth scopes | 18 | `security: frontKey` (HTTP Basic) | Front `getProducts` |
| `X-Cafe24-Api-Version` as a parameter | 557 | removed (the pipeline sends it) | `getOrders` |
| "Array of strings" that is a list of objects, one object, or a text; integer or boolean that is text; `count` typed object | about 450 | the type of the example; an object without a schema becomes `Map<String, Object>` | read by `Cafe24SpecExamplesTest` |
| An "array of strings" the example does not show: the reference's type for sub-resources returned by `embed` | 195 responses | a value of any type (`Object`) | `getOrders`: `items`, `buyer` |
| `date-time` / `date` whose example is something else (`"2023-05-14 11:20:37"`, `"2018-06-20"`, `"null"`): 15 % of the examples | 53 fields contradicted | the format stays only where an example confirms it; query filters lose it (they accept `2026-12-01`) | `getOrders`: `start_date`; `getProductsByProductNo`: `created_date` stays a date |
| A 207 response has `errors`, the 200/201 type has not | 38 operations | `errors` added to the returned type | `putShipments` |
| `format: uri` with placeholders (`https://{domain}/…`), an integer beyond 32 bits, `servers` naming an undeclared variable | few | format removed; `int64`; `servers` removed | read by `Cafe24SpecExamplesTest` |

Need no rule: flags stay `String` (`"T"`, `"F"`, `"M"`); enums that live in descriptions stay `String`;
`oneOf` appears only in 422 and 404 error schemas, which nothing reads (the error decoder is hand-written).
No `overrides` file exists yet.

## 5. Time and size

One measurement each, warm Gradle daemon, Apple silicon, JDK 23.

| | Admin | Front | Customer | Together |
| - | - | - | - | - |
| Generated `.java` files | 1,550 (115 API, 1,434 model, 1 client) | 51 | 32 | 1,633 |
| Generated source | 10.4 MB | 0.4 MB | 0.2 MB | 11.0 MB |
| Normalise (three tasks, one invocation) | | | | 3 s |
| Normalise and generate (six tasks) | | | | 5 s |
| Generate and compile, first time | | | | 17 s |
| Class files in the jar | | | | 4,761 (4,747 generated) |
| `commerce-sdk-cafe24-2.0.0.jar` | | | | 6.4 MB (sources jar 2.6 MB) |

## 6. Evidence

`./gradlew clean build integrationTest --rerun-tasks`: **BUILD SUCCESSFUL in 1m 35s**, 74 tasks, 69 executed, no
failed test.

| Module, task | Base | Now | Skipped |
| - | - | - | - |
| `core` `test` | 252 | 252 | 2 |
| `shopify` `test` / `integrationTest` | 117 / 125 | 117 / 125 | 0 |
| `spring-boot-starter` `test` | 18 | 18 | 0 |
| `build-logic` `test` | 29 | 29 | 0 |
| `openapi-client-test` `test` | 7 | 7 | 0 |
| `cafe24` `test` | 0 | **57** | 0 |

| Evidence cell | Test | Result |
| - | - | - |
| `C24-GEN`: 557 decoded or the list of failures | `extract-report.md` | 557 of 557, none failed |
| The defect corrections, each on a named operation | `Cafe24SpecDefectsTest` (7) | pass; each asserts the defect in the committed file first |
| Generated sources compile | `:cafe24:compileJava` | 4,747 classes, Java 17 target |
| A list deserialises as a list, a price as `BigDecimal`, from the documentation examples | `Cafe24SpecDefectsTest`; `Cafe24SpecExamplesTest` (3: one per API) | 557 response and 230 request examples read |
| `C24-RT`: the new refresh token is stored before the access token is used | `Cafe24TokenRotationTest.theNewRefreshTokenIsStoredBeforeTheNewAccessTokenIsUsed` | the mock mall reads the token store when the data request arrives: it holds `refresh-new` |
| A failed refresh leaves the old pair | same class, two tests (503; `invalid_grant` → `ReauthorizationRequiredException`) | stored token equal to the one before; no data request sent |
| Two concurrent callers, one refresh | `twoConcurrentCallersCauseOneRefresh` (three callers, a slow token endpoint) | one token request; three data requests with the new token |
| 401 → one refresh → one resend | `aRejectedAccessTokenIsRefreshedOnceAndTheCallIsSentAgain` | pass |
| Throttle reacts to each of the five headers | `Cafe24ThrottleTest` (8) | bucket header; call usage and remain; time usage and remain; also `Retry-After` |
| Webhook key compared in constant time | `Cafe24WebhookReceiveContractTest` (the core's 3 + 4) | `MessageDigest.isEqual`; a shorter, longer or different key is refused; the body is not parsed first |
| 403 "uninstalled" → `REAUTHORIZATION_REQUIRED` | `Cafe24ErrorDecoderTest` (7); `Cafe24Test` through the pipeline | pass; another 403 stays `PERMISSION` |
| Base URL per mall, version header, envelope, `shop_no`, Front and Customer credentials, no resend of a write after 500 | `Cafe24Test` (8) | pass |
| Authorization flow, app launch | `Cafe24AuthTest` (5) | pass |
| Offset paging with caps; the constants equal the spec's maxima | `Cafe24PagingLimitsTest` (5) | pass |

## 7. Deviations from the design

| # | Design | Done instead | Reason |
| - | - | - | - |
| 1 | `cafe24/spec/tools/extract`; "sitemap, page, script chunk" | `spec/tools/extract.py`; sitemap, the two bundles, one chunk per page | A static page does not name its chunk (section 4) |
| 2 | "The Cafe24 hooks correct the three systematic defects" | One example-driven rule and four smaller ones (4.1) | The three do not make the documented examples readable: after them the remaining kinds (an object under a declared string, text under a declared integer or date) still failed in `Cafe24SpecExamplesTest` |
| 3 | Hand-written write envelope `{"shop_no", "request"}` | None. The embedded request schemas contain `request` / `requests` and `shop_no`, and reads declare `shop_no` as a query parameter, so the generated classes carry both | The design's own condition in 4.6 ("if they do … the hand-written envelope code is not needed"). 40 bodies and 63 reads have no `shop_no`; a wrapper that added it everywhere would send an undeclared parameter |
| 4 | `api.orders().getOrders(…)`; `getOrderReceivers` | `api.orderOrders().getOrders(…)`; `getOrdersByOrderIdReceivers` | Cafe24's tags and operation IDs, unchanged; resource groups repeat across categories |
| 5 | `OrdersResponse`; typed embedded sub-resources | `GetOrdersResponse`; `items`, `buyer`, `receivers`, `variants`, `options` of a parent are `Object` | The reference types them "array of strings" without example; any fixed type risks an unreadable order list. The adapter converts them to the classes of the sub-resource operations (section 10) |
| 6 | Customer client like the others | `customer(store, shopperAccessToken)`; no OIDC flow, no refresh | A shopper's token is not the mall's; the token store is keyed by store. Section 4.6 lists no OIDC flow |
| 7 | `TokenRefresher` and `OAuthFlow` as two implementations | `Cafe24Auth` implements both | They share the token endpoint; the entry class gives one object |
| 8 | Token expiry fields have no offset: zone to be confirmed | Lifetime = `expires_at − issued_at`, added to the local clock; the zone constant (`Asia/Seoul`) is used only without `issued_at` | Removes the dependency on the unknown zone |
| 9 | Throttle: five headers | Also `Retry-After` of a 429, and a pause over one minute fails instead of waiting | Cafe24: a call while blocked lengthens the block; the documented example is 3600 s; the core's retry would send again after 30 s (section 8, item 1) |
| 10 | `Cafe24PagingLimits` "one class per adapter"; the adapter moves the window at the cap | The class is in `http` and has `readAll`, which fails at the cap | The native layer needs the caps too; moving a window needs the query's meaning, which is the adapter's |
| 11 | `Cafe24App`: four fields and the front key | Plus `redirectUri` | The token request requires it |
| 12 | `Cafe24.adapter()`; starter auto-configuration | Not written | Phase B (`C24-AD` owns both) |

## 8. Needs a foundation change

None blocks phase B.

| # | Where | Observed | Wanted |
| - | - | - | - |
| 1 | `core` `RetryPolicy.STANDARD` | A 429 with `Retry-After` longer than 30 s is sent again after 30 s (the wait is capped, the retry is kept). On Cafe24 that request arrives while the mall is blocked and lengthens the block. Worked around: `Cafe24Throttle` remembers the `Retry-After` and fails the resend before it is sent | No retry when the platform's wait exceeds `MAX_RETRY_DELAY`: return empty instead of the capped delay |
| 2 | `build-logic` `api.mustache` | An operation whose parameters are all optional still needs a request object: `getStore(null)` throws `NullPointerException` in generated code | Treat a null request as an empty one, or add an overload without arguments |
| 3 | `build-logic` generate task | The generator's own warnings go to the build output (two "issues with the specification" lines for Admin, one "reserved word" rename `Case` → `ModelCase`) | Nothing needed; noted so that nobody reads them as failures |

The guide's open point "no test has two clients in one module" is settled: this module has three.

## 9. Confirm with a live store

From report 12 section 9 (its number first) and from this Task. Each is isolated where the last column says.

| # | Question | Class or constant |
| - | - | - |
| 12-1 | Everything: no request of this module has reached a mall | — |
| 12-7 | Key of the app-launch HMAC (client secret assumed), encoding of a space, whether `timestamp` must be fresh | `Cafe24AppLaunch` |
| 12-8, 12-9 | What the bucket is counted per (one `Cafe24Throttle` per mall, app and API here); the Front limit without a key | `Cafe24.executor`, `Cafe24Throttle.BUCKET_CAPACITY`, `DRAIN_PER_SECOND` |
| 12-10 | The caps. The spec says Admin products 100 / 5000 (report 12 guessed 8000), customersprivacy 1000 / 8000 | `Cafe24PagingLimits` constants |
| 12-12 | Order search: "cannot exceed 3 months per call" (spec); the default without dates | phase B; `Cafe24PagingLimits.ADMIN_ORDERS` Javadoc |
| 12-13 | Text of the 429 headers; whether `Retry-After` is always sent; format of the usage values (`85` or `85%`, both read) | `Cafe24Throttle.update` |
| 12-14 | Zone of `expires_at` (used only without `issued_at`) | `Cafe24TokenEndpoint.EXPIRY_ZONE` |
| 12-16 | Whether `POST /admin/orders`, `GET /admin/items` can be called | a future `spec/admin-overrides.json` |
| 12-19 | Secret in the Basic header (done) or in the form body; error body shape | `Cafe24TokenEndpoint.request`, `Cafe24ErrorDecoder` |
| A1 | The 403 text for an uninstalled app, in Korean and Japanese malls too (only the English text is documented) | `Cafe24ErrorDecoder.UNINSTALLED_MARKERS` |
| A2 | The refresh errors that mean "grant lost" (`invalid_grant`, `invalid_token` assumed) | `Cafe24TokenEndpoint.GRANT_LOST` |
| A3 | Scope separator in the authorization URL (space, as the guide's example `a+b`) and the `mall.` prefix | `Cafe24Auth.authorizationUrl` |
| A4 | Whether API responses carry `X-Trace-ID` (documented for webhooks only) | `Cafe24ErrorDecoder`, `Cafe24TokenEndpoint` |
| A5 | 33 Admin operations declare `x-rate-limit` 10, 30 or 1 instead of 40: a bucket per operation? | `Cafe24Throttle` |
| A6 | The shape of `embed` results (`items` a list, `buyer` one object?) and of the 195 undescribed arrays | `Cafe24Rules.shapeAsExample`; the adapter's conversion |
| A7 | Whether Cafe24 accepts money as a JSON string in a request (written as the request examples write it) | `Cafe24Rules` (money rule) |
| A8 | Dates: every confirmed `date-time` really has an offset; the fields without a confirming example are `String` | `Cafe24Rules.DATE_FORMATS` |
| A9 | Webhook: header names, `resource.mall_id`, `event_no` as a number; retries and the expected answer (12-6) | `Cafe24WebhookVerifier` |
| A10 | Mall ID characters (letters, digits, hyphen assumed) | `Cafe24Urls.MALL_ID` |
| A11 | Customer API: base `/api/v2`, a shopper token as `Bearer`, its 401 | `Cafe24.customer` |
| A12 | `{"error": …}` inside a 200, if it exists (none documented) | `Cafe24ErrorDecoder` |

Report 12 items 2 (all operations decode alike) and 11 (order status codes) are settled by the spec; 3, 4, 5,
15, 17, 18, 20 and 21 touch no code of this module.

## 10. For the adapter (phase B)

Operations (Admin, `cafe24.admin(store)`):

| Unified | Operation | Notes |
| - | - | - |
| product get / list / create / update / delete | `productProducts()`: `getProductsByProductNo`, `getProducts`, `postProducts`, `putProductsByProductNo`, `deleteProductsByProductNo` | `embed=variants,options` on get and list; create requires `product_name`, `supply_price` |
| variant list / get / update / delete | same class: `getProductsByProductNoVariants`, `…VariantsByVariantCode` (GET, PUT, DELETE) | no POST exists |
| inventory get / set / adjust | `get/putProductsByProductNoVariantsByVariantCodeInventories` | body has `quantity` and `quantity_delta` |
| order get / list | `orderOrders()`: `getOrdersByOrderId`, `getOrders` | `embed=items,receivers,buyer`; `start_date` and `end_date` together, at most 3 months |
| order cancel | `postOrdersByOrderIdCancellation` (requires `status`) | |
| fulfillment list / create / update tracking | `getOrdersByOrderIdShipments`, `postOrdersByOrderIdShipments` (requires `tracking_no`, `shipping_company_code`, `status`), `putOrdersByOrderIdShipmentsByShippingCode` (`tracking_no`, `shipping_company_code`, `status`) | |
| customer get / list / delete | `privacyCustomersprivacy()`: `getCustomersprivacyByMemberId`, `getCustomersprivacy`; `customerCustomers()`: `getCustomers` (needs `member_id` or `cellphone`), `deleteCustomersByMemberId` | |
| store | `storeStore().getStore`, `storeShops().getShops`, `storeCurrency().getCurrency` | |
| webhooks | `applicationWebhooks()`: `get/putWebhooksSetting`, `getWebhooksLogs` | no subscribe |

The "?" cells of the Cafe24 column of design section 5:

| Cell | Result from the spec |
| - | - |
| 5.4 `tags` = `product_tag` ? | **Settled**: `product_tag`, an array of strings, on the product (read) and in the create and update bodies |
| 5.6 `total` = `actual_order_amount.payment_amount` ? | **Exists** (`"16000.00"`), next to `order_price_amount`, `shipping_fee`, `tax`, `total_amount_due`; the order also has a top-level `payment_amount`. Which one is "the total" for a partly refunded order stays for `C24-LIVE` |
| 5.10 `VARIANT_CREATE`, `VARIANT_DELETE` N ? | **Create N** (no POST on `/products/{no}/variants`). **Delete exists** (`deleteProductsByProductNoVariantsByVariantCode`): the cell can become Y |
| 5.10 `FULFILLMENT_LIST` Y ? | **Y**: `getOrdersByOrderIdShipments` |
| 5.10 `FULFILLMENT_UPDATE_TRACKING` Y ? | **Y**: `putOrdersByOrderIdShipmentsByShippingCode` takes `tracking_no` with `shipping_company_code` |

Also settled, against report 12: the product has `updated_date` and `created_date`; the order has no update
date; Admin products page to offset 5000 and have `since_product_no` ("cannot be used with `offset`, `sort`,
`order`, `product_no`"); customersprivacy has `since_member_id`.

The complete order status codes (the first step of `C24-AD`), from the `order_status` filter of `getOrders`:
N00 awaiting payment, N01 exchange accepted (exchanged items), N02 awaiting credit card payment, N03 exchange
accepted awaiting card payment, N10 in progress, N20 preparing, N21 awaiting shipment, N22 shipment on hold,
N30 in transit, N40 delivered, N50 purchase confirmed; C00, C10, C11, C34, C35, C36, C40, C41, C42, C43, C47,
C48, C49 (cancellation); R00, R10, R11, R12, R13, R20, R30, R31, R34, R35, R36, R40, R41, R42, R43 (return);
E00, E10, E11, E12, E13, E20, E30, E31, E32, E33, E34, E35, E36, E40 (exchange). `payment_status` filter:
F, M, T, A, P. The item's own `order_status` field is a plain `String`.

What the adapter must know about the generated types:

1. **Embedded sub-resources are `Object`** (`getItems()`, `getBuyer()`, `getReceivers()` of an order;
   `getVariants()`, `getOptions()` of a product). Convert in one place:
   `mapper.convertValue(order.getItems(), new TypeReference<List<GetOrdersByOrderIdItemsResponseItemsItem>>() {})`,
   and expect either a list or one object for `buyer`.
2. **Flags are `String`** (`"T"`, `"F"`, `"M"`); **money is `BigDecimal`** where the reference types a number,
   but amounts the reference types as string stay `String` (`actual_order_amount.*`); dates are
   `OffsetDateTime` only where an example confirmed the format, otherwise `String`. Parse leniently.
3. **`shop_no`** is `shopNo(..)` on the request builder of a read and on the body builder of a write. Put the
   `Cafe24Shop` scope there; 40 bodies and 63 reads have none (their operation is not per shop).
4. **Paging**: `Cafe24PagingLimits` gives the clamp and the cap; the cursor (`OffsetCursor`) and the window move
   are the adapter's. Orders: split the date range; products: `since_product_no`; customers: `since_member_id`.
5. **Errors**: `NOT_FOUND` is the 404; an unchanged `PUT` is `CONFLICT` (409), which the adapter treats as
   success; a missing scope is `PERMISSION`.
6. **No write is replayed**; a 207 is a success whose body has `errors`.
7. `Cafe24.adapter()`, the extension classes, `Cafe24Shop`, the contract tests and the starter's
   auto-configuration are all still to write. The mock backend uses `Cafe24.create(app, runtime, baseUrl)`;
   fixture paths are `/api/v2/admin/…`, and every request carries `X-Cafe24-Api-Version: 2026-09-01`.
8. A list call needs a request object even without filters: `GetStoreRequest.builder().build()` (section 8, item 2).
