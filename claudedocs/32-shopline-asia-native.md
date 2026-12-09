# 32 — SHOPLINE Asia, phase A: the native client and the runtime

Written on 2026-12-09 on branch `astroryan/mc-shopline-asia`, on top of `8e31f2a`. It covers the rows `SA-GEN`
and `SA-RT` of design section 9.2 (sections 4.5 and 4.2). The adapter (`SA-AD`) is phase B and was not started.

**Nothing here was checked against a real store.** Every HTTP test uses MockWebServer, and every body in a
test follows an example of the documentation. Section 9 lists what a live store must confirm.

SHOPLINE Asia is the platform of `*.shoplineapp.com` (API `open.shopline.io/v1`). It is not SHOPLINE global.
Names used everywhere: prefix `ShoplineAsia`, package `io.github.astroryan.commerce.shoplineasia`.

## 1. What the native client covers

| API | Documented | Generated | Class | Missing |
| - | - | - | - | - |
| Open API (`https://open.shopline.io/v1`) | 319 operations | **318** | `openapi.ShoplineAsiaOpenApi`: 55 API classes (one per tag), 714 models | 1: `POST /media` (Create image) |
| Storefront API (`https://{handle}.shoplineapp.com/storefront-api/v1`) | 7 operations | **7** | `storefront.ShoplineAsiaStorefrontApi`: 3 API classes, 90 models | — |
| Storefront tokens and storefront OAuth applications (on the Open API host) | 8 operations | **8** | `storefront.admin.ShoplineAsiaStorefrontAdminApi`: 2 API classes, 13 models | — |
| Total | 334 | **333** | | |

- **Missing, and why:** `POST /media` takes a `multipart/form-data` upload of a binary file. The generated
  client sends JSON only, and the pipeline fails on a body without a JSON media type, so the operation is left
  out by name in `shopline-asia/build.gradle` (`['POST /media']`). The JSON alternatives are generated:
  `POST /staged_uploads` and `POST /media/bulk` (create media from URLs). A hand-written upload would need a
  multipart body on `ApiCallExecutor.execute`; it was not asked for.
- **Not in the documentation's reference at all** (report 13, section 3): Get Agents, Get and Update Order
  Delivery, Metafield Definitions, Purchase Order detail, and the resources `pages`, `themes`, `analytics/*`.
  They have no fragment, so nothing is generated for them.
- The index now lists 335 reference pages, not 334: the Storefront section has one overview page (`carts-1`)
  without a definition. The operation counts are as report 13 says: 319 and 15.
- Tag counts differ from report 13 in two places because the fragments' own tags were used, not the index
  headings: `Products` has 27 operations (25 + two warehouse-stock calls), `Warehouses` 1.

## 2. A native call

```java
CommerceRuntime runtime = CommerceRuntime.builder().build();
ShoplineAsia shoplineAsia = ShoplineAsia.create(ShoplineAsiaApp.builder("my-handle").build(), runtime);
StoreRef store = StoreRef.of(Platform.SHOPLINE_ASIA, "5e840cae77cb07003243f7c7");            // the merchant ID
runtime.tokenStore().save(store, StoreToken.nonExpiring(staffToken)).block();               // or OAuth, section 3

String handle = shoplineAsia.merchantHandle(store).block();                                  // start-up check
ShoplineAsiaOpenApi api = shoplineAsia.openApi(store);
Order order = api.orders().getOrder(GetOrderRequest.builder().id(orderId).build()).block();
BigDecimal total = order.getTotal().getDollars();

Flux<Order> all = ShoplineAsiaPaging.all(50,                                                 // previous_id paging
    (previousId, perPage) -> api.orders()
        .getOrders(GetOrdersRequest.builder().previousId(previousId).perPage(perPage).build())
        .map(GetOrdersResponse::getItems),
    Order::getId);

Webhook hook = api.webhooks().createWebhook(CreateWebhookRequest.builder().body(CreateWebhookBody.builder()
    .address("https://app.example.com/webhooks/shopline-asia").topics(List.of(WebhookTopicsItem.ORDER_CREATE)).build())
    .build()).block();
```

Conventions of the generated code are those of `27-foundation-guide.md`, section 3. Specific to this platform:

- Method names come from `spec/operation-ids.json` (`getOrder`, `updateProductVariationQuantity`,
  `bulkCreateCustomerAppMetafields`), not from method and path.
- Named schemas of the pages are shared classes: `Order`, `Product`, `Money`, `Translatable`, `Customer` (179
  named in the pages; 714 classes with the inline ones).
- Times are `String` (the pages give no `date-time` format); integers in models are `Long`; `Money.dollars` is
  `BigDecimal`; a value the pages describe with alternatives (`oneOf`) is `Object`.
- Array parameters are sent the way the pages name them: `include_fields[]=a&include_fields[]=b`.
- Three deletes answer `OK` as text; their methods return `Mono<Void>`.
- `POST /products/search` and `POST /products/locked_inventory_count` only read and are marked `SAFE`, so they
  are sent again after a 5xx. No other write is.

## 3. The hand-written runtime

| Class | What it does | Source of the rule |
| - | - | - |
| `ShoplineAsia` | Entry class. `create(app, runtime)` and `create(app, runtime, baseUrl)`; `openApi(store)`, `storefrontAdmin(store)`, `storefront(store, handle, storefrontToken, customerToken)`, `auth()`, `webhookVerifier()`, `merchantHandle(store)`. One `ApiCallExecutor` per API, so one throttle per store. Refuses a store ID ending in `myshopline.com` and names the module `shopline-global` | design 3.1, 4.5; guide 27 section 2 |
| `ShoplineAsiaApp` | Credentials: `userAgent` (always), `clientId`, `clientSecret`, `scopes`, `redirectUri`, `applicationId` (for the webhook handshake), `unsignedWebhookMerchantId` (staff-token webhooks) | design 3.1; docs `webhook-verification` |
| `auth.ShoplineAsiaAuth` | `OAuthFlow` and `TokenRefresher`. Authorization URL at `developers.shoplineapp.com/oauth/authorize` (scopes separated by spaces, `merchant_id`, `state`); code exchange by `POST /oauth/token` with a JSON body; refresh by `POST /oauth/token?grant_type=refresh_token&…` (query parameters, as documented), 7 days before expiry; HTTP 400/401 on a refresh → `REAUTHORIZATION_REQUIRED`, anything else keeps the token; a token without refresh token (staff, installation) → `REAUTHORIZATION_REQUIRED` without a request. `complete(params, state)` names the store from `resource_owner_id` when the merchant was not known. `acceptInstallationToken(webhook)` saves and deletes installation tokens | readme.io `authorization-server-uri-params`, `after-user-has-authorized`, `refresh-token`, `oauth-error-code`, `app-installation-token` |
| `http.ShoplineAsiaAuthorizer` | `Authorization: Bearer` and the mandatory `User-Agent` | docs `openapi-request-example` |
| `http.ShoplineAsiaThrottle` | At most 20 sends in any one second per store (a sliding window; waiting calls queue second by second; more than a minute of queue fails with `RATE_LIMITED`) | docs `openapi-request-example` ("20 requests per second … until the next time window starts") |
| `http.ShoplineAsiaErrorDecoder` | Kind from the status; message from `error` (string or array) or `message`; `code` kept as sent. A 429 has no wait, so the retry policy waits 1, 2, 4 s | the `responses` of the reference pages; report 13 section 6 |
| `http.ShoplineAsiaPaging` | `page(previousId, perPage, fetch, idOf)` and `all(perPage, fetch, idOf)`: the cursor is the ID of the last row; a page shorter than asked for ends the list. Never uses `page`. Also fits `next_cursor_id` of `GET /user_coupons/list` | docs `coming-soon`, entry of 2026-07-03 (effective 2027-04-01) |
| `http.ShoplineAsiaPagingLimits` | `DEFAULT_PER_PAGE = 24`, `MAX_PER_PAGE = 50` | `per_page` descriptions of Search Orders and Search Products ("at most 50") |
| `webhook.ShoplineAsiaCanonicalJson` | The signed text: keys sorted at every level, no whitespace, numbers copied as written, strings written as `JSON.stringify` writes them. A tokenizer of its own; no mapper; nesting limited to 100 | readme.io `webhook-signature` |
| `webhook.ShoplineAsiaWebhookVerifier` | `sign` query parameter = hex HMAC-SHA256(app secret, timestamp header + ":" + canonical JSON), compared in constant time; unsigned deliveries refused unless configured for one merchant; the `webhook/verification` handshake answered with base64 of the application ID (or of the merchant ID for a staff-token integration); store from `merchant_id`, delivery ID from `trace_id`; the topic map of design 5.9 | readme.io `webhook-signature`; docs `webhook-verification`, `webhook-topic-and-payload-examples` |
| `storefront.ShoplineAsiaStorefrontInvoker` | Wraps the `RestInvoker`: adds `X-Storefront-Token` and, for a customer, `X-Customer-Token` | readme.io `introduction_storefront_api`; the security schemes of the fragments |

**The 2027-01-01 notice** (announced 2026-10-30) was read in full before anything was named. It changes no
parameter name and nothing in the runtime: (1) Get and Update Customer Store Credits stop returning
`credit_balance` (use `Customer.credit_balance`); (2) Update Product rejects `allow_gift: true` on a product
with `subscription_enabled: true`; (3) Create Gift from such a product is rejected. The generated models keep
`credit_balance` as an optional field, which is then simply absent. The 2027-04-01 notice is the `page` removal
for Get Orders, Search Orders, Get Customers, Get Return Orders, Get Product Subscriptions, Get Affiliate
Campaigns, and the replacement of Get User Coupons by `GET /user_coupons/list`.

## 4. Schema files, provenance, rebuild

All under `shopline-asia/spec/`; details in `PROVENANCE.md` there.

| File | Content |
| - | - |
| `openapi.json` (1.7 MB) | 319 operations, 179 named schemas, documentation build `2.353.5`. SHA-256 in `assemble-report.md` |
| `storefront.json` | 15 operations on two servers; each operation not on the document's server has its own `servers` |
| `assemble-report.md` | The script's report (below) |
| `operation-ids.json`, `storefront-operation-ids.json` | Hand-written operation names, 319 + 15. The build fails when a name is missing or stale |
| `overrides.json` | Merge patch: the two reading `POST`s marked `SAFE`; the tag of `DELETE /orders/{order_id}/app_metafields/{metafield_id}` corrected; `OrderDelivery.total` typed `Money` (the page says `Translatable`) |
| `tools/collect.py` | The only script with network access: index + 335 pages, sequential, 0.7 s pause, cached, stops at the first non-200 |
| `tools/assemble.py` | Offline: joins the fragments, writes the two files and the report, prints the differences to the files that were there |
| `../build.gradle`, `ShoplineAsiaRules` | The corrections applied at generation (section 4.2) |

Rebuild: `python3 -I shopline-asia/spec/tools/collect.py <empty dir>`, then
`python3 -I shopline-asia/spec/tools/assemble.py <dir>`, review `git diff shopline-asia/spec`, name new
operations, `./gradlew :shopline-asia:build`. Collected once on 2026-12-09: 336 requests, all HTTP 200.

### 4.1 The assemble script's report

| | Open API | Storefront section |
| - | - | - |
| Reference pages in the index | 319 | 16 |
| Fragments read and parsed | 319 | 15 |
| Not usable | 0 | 1 (`carts-1`: an overview page, no definition) |
| Conflicts between fragments | **0** | **0** |
| Operations | 319 (GET 134, POST 70, PUT 66, DELETE 37, PATCH 12) | 15 (GET 6, POST 5, DELETE 3, PATCH 1) |
| Form | all `openapi 3.0.0`, one operation each, **no `operationId` anywhere**, 5 operations with two tags | 7 with server `{handle}.shoplineapp.com/storefront-api/v1`, 8 with `open.shopline.io/v1` |

- "Establish first" of design 4.5: **all 334 fragments have the form of the 9 that were read**, and every
  schema name that appears in several pages (`Order`, `Money`, `Product` …; 184 names) has one identical
  definition in all of them.
- A second run on the unchanged cache: "no difference to the file that was there" for both files, and
  `git status` clean.

### 4.2 Defects of the real file and how the rules repair them

Found by generating; none of them needed a change of the committed file.

| Defect (count in `openapi.json`) | Rule in `ShoplineAsiaRules` |
| - | - |
| No `operationId` (319) | Names from `operation-ids.json` |
| References into the middle of a component, `#/components/schemas/AddonProduct/properties/sku`, `#/components/requestBodies/X/content/application~1json/schema` (several hundred). The generator turns them into a type `Schema` that does not exist | Replaced by a copy of their target |
| `allOf: [{$ref}, {description}]` to describe a reference (255). Each would become its own class | The schema becomes the reference |
| `oneOf` / `anyOf` (29). The generated class has no fields and cannot read a string | Removed: the value is `Object` |
| Enums on integers and booleans (13), an enum with `{"not": "male"}` entries, one with `null`, one written as one string with spaces | Plain type; `null` dropped; the string split |
| `required: ["product.price", …]` (1) | Moved into `product` |
| `components.requestBodies` named `…Body` (33) → class `…BodyBody` | Key shortened |
| 2xx answers in `text/plain` (3) | Content dropped: `Mono<Void>` |
| Two tags on the 5 Multipass operations (`private`) | First tag kept |
| `integer` without size; `Money.cents` up to 99999999900 | `int64` for fields (parameters stay `Integer`) |
| A property named `{promotion_id}` | `additionalProperties` |
| `id` and `_id` in one object (staff list) | `_id` dropped |
| Arrays without `items` (11) | `items: {}` |
| Multipart body (1) | Operation left out (section 1) |

Known and left: schemas that are identical are merged under the shortest name, so some types carry the name of
another operation (`updateProductQuantity` returns `UpdateGiftQuantityResponse`, `searchOrders` returns
`GetOrdersResponse`). The fields are right; the names are not pretty.

## 5. Time and size

Measured once on this machine (Apple silicon, JDK 23, warm daemon).

| | Open API | Storefront | Storefront admin |
| - | - | - | - |
| Operations | 318 | 7 | 8 |
| Generated `.java` files | 770 (55 API, 714 models, 1 client), 4.19 MB | 94, 0.49 MB | 16, 0.06 MB |

- Normalise about 1 s, generate about 2 to 3 s (Open API); generate and compile the module together 6 s.
- `commerce-sdk-shopline-asia-2.0.0.jar`: **3.14 MB, 2,477 class files** (891 top-level classes; 880 generated,
  11 hand-written). Sources jar 1.32 MB.

## 6. Evidence

| Evidence (design 9.2 and the Task) | Result |
| - | - |
| The script's report: fragments read, parsed, every conflict | Section 4.1: 335 pages read, 334 parsed, 0 conflicts |
| 319 operations generated and compiled | **318 generated and compiled**; `POST /media` cannot be (section 1). Plus 15 Storefront operations |
| A second assemble run on unchanged pages gives no diff | Yes (section 4.1) |
| The documented signature test vector passes | `ShoplineAsiaWebhookVerifierTest.acceptsTheDocumentedTestVector`: the secret, timestamp `1618994178` and payload of the documentation give `ae8b68f6…ebf4b`. Report 13 had copied the vector without computing it; it is now computed |
| Numbers and escapes survive canonicalisation (`10`, `10.0`, `<`, `&`, nested objects) | `ShoplineAsiaCanonicalJsonTest` (9 tests) and `numbersAreSignedAsWritten`, `escapedHtmlCharactersAreSignedLiterally` |
| The handshake answers base64 of the app ID | `answersTheHandshakeWithTheApplicationId`: `6139d3970c0972001cf52180` → `NjEzOWQzOTcwYzA5NzIwMDFjZjUyMTgw`, the token shown in the documentation |
| Refresh on MockWebServer | `ShoplineAsiaAuthTest` (8 tests); `ShoplineAsiaTest.refreshesAfterA401`, `refreshesAheadOfExpiry` |
| `previous_id` paging ends on a short page | `ShoplineAsiaPagingTest` (5 tests); `ShoplineAsiaTest.pagesAGeneratedList` on the generated client |
| One call per verb through the pipeline | `ShoplineAsiaTest`: GET, POST, PUT, PATCH, DELETE; 502 on a read resent, on a write not; 429 on a write resent |
| `WebhookReceiveContract` of the contract kit | `ShoplineAsiaWebhookReceiveContractTest`, 3 passed |
| `./gradlew clean build integrationTest --rerun-tasks` | BUILD SUCCESSFUL, 74 tasks executed, no failed test |

Test counts of the last full run:

| Module, task | Tests | Failed | Skipped | Expected for untouched modules |
| - | - | - | - | - |
| `core` `test` | 252 | 0 | 2 | 252, 2 skipped |
| `shopify` `test` / `integrationTest` | 117 / 125 | 0 | 0 | 117 / 125 |
| `spring-boot-starter` `test` | 18 | 0 | 0 | 18 |
| `build-logic` `test` | 29 | 0 | 0 | 29 |
| `openapi-client-test` `test` | 7 | 0 | 0 | 7 |
| `shopline-asia` `test` (new) | **62** | 0 | 0 | — |

The 62: canonical JSON 9, verifier 10, receive contract 3, auth 8, throttle 4, error decoder 7, paging 5,
entry class with the generated client 12, Storefront 4.

Commits: `6ab3aaa` (specification, rules, generated client), `e5eeaf0` (runtime), and the commit of this report
(Storefront clients, `OrderDelivery.total`, this file).

## 7. Deviations from the design

| # | Design | Done instead | Reason |
| - | - | - | - |
| 1 | The canonical form "copies number text and string escapes exactly as received" (3.7) | Number text is copied. Strings are decoded and written as `JSON.stringify` writes them | The documentation's own table says a body carrying `<`, `>`, `&` is signed over `<`, `>`, `&`, and its pseudo-code is `JSON.stringify`. Copying the escapes would fail exactly the case it warns about. One class decides it |
| 2 | 319 operations generated | 318 | `POST /media` is a multipart upload (section 1) |
| 3 | Operation names in `overrides.json` (Task text) | `operation-ids.json`, read by the rules | The overrides are applied after schemas are named from the operation ID, so names set there would leave classes called `PutProductsByProductIdVariationsByIdUpdatePriceBody`. The file is a declared input of the normalise task |
| 4 | "The common normaliser … fails on conflicting schema names" (4.5) | `assemble.py` checks, reports and refuses; the committed file is one document | The Task asks for one OpenAPI file with the conflicts in the script's report. There were none |
| 5 | "The assemble script also writes a diff against the committed file" | It prints the added, removed and changed operations and components before it replaces a file | A written diff file would differ between a first and a second run; `git diff` shows the rest |
| 6 | `spec/tools/assemble` | `tools/collect.py` (network) and `tools/assemble.py` (offline) | So that the step that must be repeatable never touches the network |
| 7 | Throttle "20 per second, counted by the client", `LeakyBucketThrottle` for the bucket platforms | A small sliding window of its own | The platform describes a fixed window. A bucket of 20 refilled at 20/s lets 40 requests into one second after an idle moment |
| 8 | Storefront: one client "with their own authorizer" | Two clients from `storefront.json` (7 on the storefront host, 8 on the Open API host with the bearer token); the storefront tokens are added by a wrapping `RestInvoker` | A generated client has one base URL. The token store is keyed by `StoreRef` and already holds the Open API token; a customer token is per customer, not per store |
| 9 | `ShoplineAsiaApp`: client ID, secret, scopes, redirect URI, `User-Agent` | Plus `applicationId` and `unsignedWebhookMerchantId` | The handshake answers with the application ID, which is not the client ID; the handshake request names no merchant. "Unsigned staff-token webhooks" is bound to one merchant ID instead of a flag, so an unsigned delivery for any other merchant is still refused |
| 10 | "A startup check `GET /token/info`" | `merchantHandle(store)`, called by the application | The SDK does nothing at start-up by itself; a call needs a store and a token |
| 11 | `OAuthFlow` with a store | Also `authorizationUrl(state)` and `complete(parameters, state)` without one | On a first installation the merchant ID is only known from the token answer |
| 12 | `refreshExpiresAt` | Set to the access token's expiry | The documentation says the refresh token "will expire within one day after the access token has expired": only validity until then is certain |
| 13 | `VerifiedWebhook.store()` | `null` for the handshake of an app | The handshake request does not say which merchant subscribes |

## 8. Needs a foundation change

None blocks phase A; each was worked around inside the module.

| # | Where | Problem | Change wanted |
| - | - | - | - |
| F1 | `build-logic`, `SpecNormaliser`; guide 27 section 3 | The guide says "a multipart body fails the build; remove it in the overrides". The JSON-bodies rule runs before the overrides are applied, so the build fails first | Either apply the overrides' deletions before the common rules, or correct the guide: "remove it in the rules" |
| F2 | `build-logic`, common rules | A `$ref` that is not `#/components/schemas/<Name>` (a JSON pointer into a component) passes the normaliser and the generator silently emits the type `Schema`; the error appears only at compile time | A common rule that copies the target (as `ShoplineAsiaRules.copyPartialReferences`), or a failure that lists them |
| F3 | `build-logic`, `SchemaHoister` | A `components.requestBodies` entry named `CreateProductBody` becomes the class `CreateProductBodyBody` | Do not append `Body` to a name that ends with it |
| F4 | `build-logic`, common rules / templates | `oneOf` and `anyOf` give a class without fields that cannot read a scalar; integer and boolean enums and `integer` without format are platform-independent too | Make "alternatives → untyped" and "enum only on strings" common rules |
| F5 | `build-logic`, `SchemaHoister.mergeIdentical` | The shortest name wins across operations (`UpdateGiftQuantityResponse` returned by `updateProductQuantity`) | Prefer not to merge `<Operation>Response` / `<Operation>Body` of different operations, or let the rules mark names to keep |
| F6 | `core`, `CommerceException.Builder` | The message is fixed at `builder(kind, message)`, so a decoder cannot "start from `ErrorDecoder.fromStatus`" and add the platform's text. `ShoplineAsiaErrorDecoder` repeats the five lines of `fromStatus` | `Builder.message(String)`, or `fromStatus(store, result, message)` |
| F7 | `core`, `VerifiedWebhook` Javadoc; `ST` (the starter's webhook endpoint) | `store()` can be null for a subscription handshake, and such a delivery must be answered with `replyBody()` as `text/plain` and not handed to handlers | Say so in the Javadoc; the endpoint returns the reply body |
| F8 | `core`, `RestCall` / `RestInvoker` | No multipart or raw body, so `POST /media` cannot be generated or hand-written on the invoker | Only if the upload is wanted in 2.0 |

## 9. Confirm with a live store

Each item is isolated in the class or constant named.

| # | Fact taken from documentation | Where to correct it |
| - | - | - |
| L1 | The signature on a real delivery: string escaping (deviation 1), number text, key order by UTF-16 code unit, the secret used as UTF-8 text | `ShoplineAsiaCanonicalJson` |
| L2 | Webhooks of a staff-token subscription are unsigned; app webhooks and app-token subscriptions are signed with the app secret; the timestamp header name | `ShoplineAsiaWebhookVerifier` (`SIGNATURE_PARAMETER`, `TIMESTAMP_HEADER`) |
| L3 | The handshake: body exactly `{"topic":"webhook/verification"}`, unsigned, answered with base64 of the application ID as plain text | `ShoplineAsiaWebhookVerifier.handshake` |
| L4 | What the 20 per second is counted per (token, merchant, IP); whether the window is fixed; the unpublished limit of app tokens; whether the Storefront API is limited (no throttle there) | `ShoplineAsiaThrottle.REQUESTS_PER_WINDOW`, `WINDOW`; `ShoplineAsia` (storefront executor) |
| L5 | Maximum `per_page` (50 is used; pages say 999 for some searches, 100 for promotions and blog posts); that a list never returns fewer rows than asked for before its end | `ShoplineAsiaPagingLimits.MAX_PER_PAGE` |
| L6 | `previous_id` on Get Products, Search Products, Get Categories, Get Gifts, Addon Products, Warehouses and Product Review Comments is "beta, open to some stores only" | the adapter's choice of cursor (section 10) |
| L7 | Behaviour without `User-Agent`; whether the Storefront API wants it | `ShoplineAsiaAuthorizer`; `ShoplineAsia` (storefront executor) |
| L8 | Whether the OAuth server returns `state`; whether the authorize endpoint accepts it at all | `ShoplineAsiaAuth.authorizationUrl`, `exchange` |
| L9 | Refresh: parameters in the query string only (as documented) or also a body; status and body of a rejected refresh (400/401 assumed, RFC 6749 codes); real lifetime of the refresh token; `created_at` in the refresh answer | `ShoplineAsiaAuth.refresh`, `send`, `REFRESH_AHEAD` |
| L10 | Error bodies, above all 401 and 403; whether 401 always means "token rejected" (it triggers one refresh) | `ShoplineAsiaErrorDecoder` |
| L11 | `GET /token/info`: `merchant._id` and `merchant.handle` (the page types `merchant` as an object without fields and shows them in an example) | `ShoplineAsia.merchantHandle` |
| L12 | Installation-token webhook: `resource.token`, `resource.scopes`, topic names | `ShoplineAsiaAuth.acceptInstallationToken`, `INSTALLATION_TOKEN_CREATE`, `_REVOKE` |
| L13 | Quantity updates: the reference declares a JSON body (`quantity`, `replace`), the request-example guide shows `multipart/form-data` for Update Product Quantity | `spec/overrides.json` or the rules, if JSON is refused |
| L14 | `OrderDelivery.total` is Money (the page types it `Translatable`; overridden) | `spec/overrides.json` |
| L15 | Array parameters as `name[]=a&name[]=b`; the three deletes answering text; that times parse as written (`2019-09-26T09:56:16.803+00:00`; they are `String` now) | `ShoplineAsiaRules` |
| L16 | Storefront: the two header names, the host `{handle}.shoplineapp.com/storefront-api/v1`, that the 8 token operations are Open API calls | `ShoplineAsiaStorefrontInvoker`, `ShoplineAsia.storefront` |
| L17 | Real enum values outside the documented lists (they read as `UNKNOWN_TO_SDK`), especially webhook topics: the `topics` enum of Create Webhook lists 57 | generated; `operation-ids.json` and the rules are not affected |

## 10. For the adapter (phase B)

**What exists for it**

- `shoplineAsia.openApi(store)` is the native client `unwrap` returns. `ShoplineAsia.create(app, runtime,
  baseUrl)` sends every request to `baseUrl` + `/v1/...` (and `/oauth/...`, `/storefront-api/v1/...`), so
  fixture paths are `/v1/orders`.
- `ShoplineAsia.adapter()` does not exist yet; `SA-AD` adds it. The starter's `ShoplineAsiaAutoConfiguration`
  is untouched (it already has `@ConditionalOnClass` on `ShoplineAsia`, which now exists: with the module on the
  classpath the empty configuration is considered).
- `ShoplineAsiaPaging.page(cursor, pageSize, fetch, idOf)` returns the core's `Page<T>` with the last ID as
  `nextCursor`; `ShoplineAsiaPagingLimits.perPage` reduces the size.
- Times are strings such as `2019-09-26T09:56:16.803+00:00`: parse with `OffsetDateTime.parse(..).toInstant()`.
  Query filters want UTC.
- Checking a write that may have been processed: `ref_order_id` and `tracking_number` are writable through
  `updateOrder`; `Customer.ref_user_id` exists.

**Cells of section 5 settled from the committed spec**

| Table, cell | Settled as |
| - | - |
| 5.4 Variant `price` | `ProductVariation.price_sale` and `price` are both `Money` (also `member_price`, `retail_price`, `cost`). The rule "`price_sale` when set, else `price`" is buildable; whether an unset `price_sale` is null or zero needs a store (still "?") |
| 5.4 `compareAtPrice` | `price` when `price_sale` is set: same open point |
| 5.4 `optionValues` | `variant_option_ids` on the variation, `variant_options[]` on the product, in the same response |
| 5.5 `set` | `PUT /products/{id}/update_quantity` and `…/variations/{id}/update_quantity` with `replace: true` (the default) |
| 5.5 `adjust`, capability `INVENTORY_ADJUST` | **Y**: the same calls with `replace: false`, `quantity` the difference (−9999999 to 9999999). Per warehouse: `PUT /products/{id}/stocks` with `warehouse_id`, `variation_id`, `is_replace` |
| 5.5 `locations` | `GET /warehouses` (`previous_id` is beta there; `page` stays) |
| 5.7 `create` | `PATCH /orders/{id}/order_delivery_status` with `status: shipped` and `mail_notify`; whole order only; no line selection. Carrier-integrated orders use `executeShipment` instead, which returns `tracking_number` (a platform extension, not the unified call) |
| 5.7 tracking, capability `FULFILLMENT_UPDATE_TRACKING` | **Y**: `PATCH /orders/{id}` with `tracking_number`, `tracking_url`, `delivery_provider_name` (a `Translatable`: the company name goes into the default locale) |
| 5.8 `email`, `fullName`, `createdAt` | `Customer.email`, `name`, `created_at` (and `updated_at`) |
| 5.8 `phone` | `mobile_phone` when the mobile phone is confirmed (then `phone`/`phones` are hidden), else `phone` / `phones[0]`; country code in `mobile_phone_country_calling_code` / `phone_country_code` |
| 5.8 `ShoplineAsiaCustomer` extension | The same response has `membership_tier`, `credit_balance`, `member_point_balance`, `tags`, `is_member`, `is_blacklisted`, `locale_code`, `ref_user_id` |
| 5.10 `CUSTOMER_GET`, `_LIST`, `_CREATE`, `_UPDATE`, `_DELETE` | **Y**: `getCustomer`, `getCustomers`, `createCustomer`, `updateCustomer`, `deleteCustomer` all exist |
| 5.10 `FULFILLMENT_CREATE` | **Y²** whole order only, as designed |
| 5.9 `INVENTORY_UPDATED` | `product/inventory_update` is a documented topic; mapped in the verifier |

**Still open ("?") after reading the spec**

- Product `tags` on write (string) against read (array): not looked at field by field.
- `CancelOrder.restock`: Cancel Order has `cancelled_reason {key, message}`, `refund_order` (**default true**),
  `mail_notify` (default true), `revert_credits`, `revert_member_points`, `operated_by`; nothing about stock. The
  adapter must send `refund_order` explicitly and decide what `restock` means here (probably: a value is rejected).
- `StoreInfo.timeZone`: `Merchant` has `name`, `handle`, `base_currency_code`, `default_language_code`,
  `base_country_code`, `custom_domain`, `brand_home_url`, but no time zone. Not found elsewhere yet.
- Whether a product without variations returns `variations: []` or no field.
- `OrderDelivery.total` (shipping total) relies on override L14.

**Things the adapter must do that the tables do not say**

- **Cursors per list.** Orders (`getOrders`, `searchOrders`) and customers (`getCustomers`): `previous_id`,
  never `page`. Products: `previous_id` is beta and `page` is not being removed there, so the product cursor
  should be a page number (`OffsetCursor`) until L6 is confirmed. Customers search (`searchCustomers`) and
  warehouses have `page` only.
- **Filters.** `getOrders` has `created_after/before`, `updated_after/before` but no status filter;
  `OrderQuery.status` needs `searchOrders` (`status`, `statuses[]`), which also has `previous_id`. `getProducts`
  has `updated_after/before` only (no `created_*`) and `status`; `getCustomers` has all four dates.
- **Default locale.** `getMerchant(merchant_id)` gives `default_language_code`; read once per store and cache.
  Text fields are `Translatable` (`getEn()`, `getZhHant()`, …): a locale outside its ten keys cannot be read from
  the typed class.
- **Money.** `Money.getDollars()` (`BigDecimal`) with `getCurrencyIso()`; `getCents()` is a `Long` and is not
  multiplied for TWD. Writes take a plain number.
- **Variants.** No list or get of a variation: read the product. `createProductVariation` requires
  `variant_options`; update and delete take product ID and variation ID.
- **Webhooks.** `createWebhook` takes many topics in one subscription and fails with 422 unless the address
  already answers the handshake; `subscribe(topic, address)` therefore needs the receiving endpoint to be live
  with `ShoplineAsiaApp.applicationId` set. Customer topics are `user/*` on merchant webhooks, `customer/*` on
  app webhooks; the verifier maps both, `subscribe` must choose `user/*`.
- **Fields on request.** `metafields` and some others come only with `include_fields[]`.
- **Breaking-change dates** to keep out of the mapping: `credit_balance` of the store-credit calls (2027-01-01),
  `pagination.total_count` and `total_pages` (2027-04-01).
