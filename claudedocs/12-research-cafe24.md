# 12 — Research: the Cafe24 API surface for app developers

Research only, done on 2026-12-09 for branch `feature/multi-commerce-sdk`. No code was changed and nothing was
committed. **Nothing here was run against a real Cafe24 mall**: every fact comes from the pages named next to it,
read on 2026-12-09, or from the OpenAPI fragments embedded in those pages (section 2).

## Recommendation for the Cafe24 native layer

1. **Generate it.** Cafe24 publishes no spec file, but its new reference site (`apidocs.cafe24.com`, Docusaurus with
   the OpenAPI plugin) embeds one complete OpenAPI operation in every endpoint page. Extract the 557 operations of
   version 2026-09-01 (533 Admin, 18 Front, 6 Customer), assemble one OpenAPI document per API, commit it, and
   generate the Java client from the committed file. I decoded 5 operations this way; the method is in section 2.2.
2. **Do not generate blindly.** The embedded schemas are wrong in three systematic ways (list responses typed as
   `object`, money typed as `number` but sent as a string, `T`/`F` flags typed as plain `string`). Apply a fixed
   normalisation step before generation (section 2.3).
3. **Hand-write the thin parts the spec does not describe:** OAuth and token rotation, the `{"shop_no", "request"}`
   envelope, the two-layer rate limiter, webhook key check, app-launch HMAC, and offset paging with its hard caps.
4. **REST only.** There is no GraphQL API. "REST and GraphQL on every platform" cannot be met for Cafe24; the
   unified API has to hide the transport.
5. **Pin `X-Cafe24-Api-Version` on every request** and regenerate each quarter; a version lives one year.
6. **Ask Cafe24 for the source spec** (Developer Center > Dev Support) in parallel. The reference is generated from
   an internal file titled "Cafe24 Admin API", so it exists; the published pages leave some endpoints out (section 3.4).

## Comparison table (for the three-platform design Task)

| Topic | Cafe24 |
| - | - |
| API styles | REST/JSON only. No GraphQL. |
| Base URL | `https://{mall_id}.cafe24api.com/api/v2/admin/...` (Admin), `.../api/v2/...` (Front), `.../api/v2/customers/...` (Customer) |
| Version | Header `X-Cafe24-Api-Version: yyyy-mm-dd`. Quarterly. Lives 1 year. Latest today: `2026-09-01`. |
| Authentication | Admin: OAuth 2.0 authorization code, `Authorization: Bearer`. Front: `Authorization: Basic base64(client_id:front_api_key)` or header `X-Cafe24-Client-Id`. Customer: OIDC (OAuth + `openid`, PKCE, `id_token`). |
| Token lifetime | Access token 2 hours. Refresh token 2 weeks, **rotates on every refresh, old one revoked**. Authorization code 1 minute, single use. |
| Rate limit | Two layers. Leaky bucket: capacity 40, drains 2/s, header `X-Api-Call-Limit: used/40`. Quota: 3,000 calls and 600 s of processing time per 10 minutes, headers `X-Cafe24-Call-Usage`, `X-Cafe24-Time-Usage` (percent) and `...-Remain` (seconds). 429 with `Retry-After`. |
| Pagination | `limit` + `offset` only. No cursor. Per endpoint caps, e.g. Admin orders `limit` ≤ 1000, `offset` ≤ 15000; Front products `limit` ≤ 100, `offset` ≤ 5000. Keyset alternative on some lists (`since_product_no`, `since_log_id`). |
| Error model | `{"error": {"code": <http status int>, "message": "...", "more_info": {...}}}`; bulk calls return `{"errors": [...]}` and HTTP 207 for partial success. No machine-readable error code beyond the HTTP status. |
| Webhook verification | Static shared key in header `X-API-Key` (one per app). No body signature. Trace id in `X-Trace-ID`. |
| Webhook subscription | In the Developer Center UI only. The API can switch reception on or off per mall and read delivery logs. |
| Idempotency | None documented. No idempotency key header. An unchanged `PUT` returns 409. |
| Date and time | ISO 8601 with offset, `2018-01-18T11:19:27+09:00` (KST). Token expiry fields have no offset. |
| Money | Decimal string with two places, `"1100.00"`; currency is per shop, not per amount. |
| Machine-readable description | No download. OpenAPI operation embedded per page (extractable). A Postman collection exists behind a "Run in Postman" button. No official server SDK. |

## 1. APIs offered to apps

### 1.1 Overview

| API | Base URL | Who calls | Authentication | Source |
| - | - | - | - | - |
| Admin API | `https://{mall_id}.cafe24api.com/api/v2/admin` | App server, as the mall operator | OAuth 2.0 bearer token | [intro](https://apidocs.cafe24.com/en/docs/guide/intro), server URL in every decoded operation |
| Front API | `https://{mall_id}.cafe24api.com/api/v2` | Storefront script or app server, public data | Basic `client_id:front_api_key`, or `X-Cafe24-Client-Id` | [OAuth guide, "Authentication Methods by API"](https://apidocs.cafe24.com/en/docs/guide/oauth2-authentication#api-auth-methods) |
| Customer API | `https://{mall_id}.cafe24api.com/api/v2/customers/...` | App, as a logged-in shopper | OIDC bearer token | [Customer API guide](https://apidocs.cafe24.com/en/docs/guide/customer-api-authentication) |
| Cafe24 Analytics API | `https://ca-api.cafe24data.com/...` | App server | OAuth 2.0 bearer token, separate app type | [OAuth guide](https://apidocs.cafe24.com/en/docs/guide/oauth2-authentication#api-auth-methods), [Analytics guide](https://developers.cafe24.com/resources/front/cafe24dataapi) |
| D.Collection API (beta) | not read | App server | Basic auth; max 40 calls per minute per IP | [D.Collection guide](https://developers.cafe24.com/resources/front/dcollection/dcollectionapi), [quota guide](https://apidocs.cafe24.com/en/docs/guide/api-quota#api-differences) |
| PG app API | not read | Payment gateway partners | not read | [PG API reference index](https://developers.cafe24.com/app/front/pgapp/apppg/pgapireference) |
| Data Bridge | — | Webhook-only integration with its own OAuth | — | [Data Bridge guide](https://developers.cafe24.com/app/front/cafe24bridge) |
| MCP servers | `https://{mall_id}.cafe24api.com/api/mcp`, `https://mcp-catalog.cafe24.com/api/mcp` | AI agents, JSON-RPC 2.0 | not read | [MCP getting started](https://developers.cafe24.com/app/front/mcpserver/mcpstart) |
| Front JavaScript SDK | `CAFE24API.init({client_id, version})` in the browser | Storefront script | client id | [Using the Front API](https://developers.cafe24.com/app/front/app/develop/api/frontapi) |

- Protocol: HTTPS with TLS 1.2 or higher, JSON, UTF-8. ([intro](https://apidocs.cafe24.com/en/docs/guide/intro))
- App-store billing is part of the Admin API (`application/appstore`: create an app-store order, read payments), not a
  separate API. Payment gateway registration is also in the Admin API (`store/paymentgateway`, 8 endpoints). (section 3)
- The legacy reference `developers.cafe24.com/docs/en/api/` and `/docs/en/api/admin/` now redirect to
  `apidocs.cafe24.com/en/docs/guide/intro` (live fetch, 2026-12-09). Links to `developers.cafe24.com/docs/api/admin/#...`
  in the guides are dead anchors.

### 1.2 GraphQL

**There is none.** The reference site lists exactly three API groups (Admin, Front, Customer), all REST
([sidebar of the intro page](https://apidocs.cafe24.com/en/docs/guide/intro)); the operating policy states "The Cafe24
API is based on the REST architecture" ([operational policy](https://developers.cafe24.com/app/front/app/develop/api/operation));
the developer centre navigation has no GraphQL entry ([app guide](https://developers.cafe24.com/app/front/app)); and a web
search found no Cafe24 GraphQL endpoint. The coordinator's belief is confirmed, with one correction: there are three
REST APIs, not two (the Customer API is new in 2026-09-01; it is absent from the 2026-06-01 docs).

### 1.3 Versioning

All from [versioning (apidocs)](https://apidocs.cafe24.com/en/docs/guide/versioning) and
[versioning (developer centre)](https://developers.cafe24.com/app/front/app/develop/api/versioning):

- Version name is a date, chosen by request header `X-Cafe24-Api-Version`. The path stays `/api/v2`.
- Without the header, the request runs on the app's version set in Developer Center > Apps > App setup. An app cannot
  be set to a version older than the first version it ever called.
- A new version is cut only for breaking changes (endpoint removed or changed, parameter renamed, retyped or
  constrained). Additive changes ship weekly into all versions: the changelog shows releases on 2026-12-01 and
  2026-11-24 ([changelog](https://developers.cafe24.com/api/changelog/front/list), 259 entries).
- Lifetime: one year from release. After expiry the app runs on **the oldest version that has not expired**, silently.
- The response carries `X-Cafe24-Api-Version` with the version that was applied.
- The same header and policy apply to the Admin, Front and Analytics APIs.

| Version | Expires | Note |
| - | - | - |
| 2026-09-01 | 2027-09-01 | Latest. Labelled "Latest" on apidocs. |
| 2026-06-01 | 2027-06-01 | "No version changes" |
| 2026-03-01 | 2027-03-01 | |
| 2025-12-01 | 2026-12-01 | Expired eight days ago |

Cadence is quarterly (03-01, 06-01, 09-01, 12-01). **No 2026-12-01 version exists as of today**: the 2026-12-01
changelog entry is an "Improvements Release", and both the expiration table and apidocs stop at 2026-09-01.

## 2. Machine-readable description

### 2.1 What exists

| Candidate | Exists | Detail |
| - | - | - |
| OpenAPI or Swagger download | No | No link on the reference site; no `.json`/`.yaml` URL in the page HTML. |
| OpenAPI embedded in the reference | **Yes** | See 2.2. |
| Postman collection | Yes, not inspected | "Click [Run in Postman] button and import Cafe24 API Collection", plus an environment zip at `https://d2wxkjpieznxai.cloudfront.net/attFile/Cafe24%20API%20Environment.zip` ([Postman guide](https://developers.cafe24.com/app/front/app/develop/api/postman)). The button's target is not in the page text I could read. |
| Official server SDK | No | Only the browser Front JavaScript SDK. A search found one unofficial TypeScript client (`shepherd231/cafe24api-client`). |
| Structured docs source | Yes | Docusaurus 3.9.2 with `docusaurus-openapi-docs`; sitemap at `https://apidocs.cafe24.com/en/sitemap.xml` (1,169 URLs); the sidebar tree is a JSON literal in one JS chunk. |
| MCP `tools/list` | Yes, different surface | Describes agent tools (search, checkout URL), not the Admin API. |

### 2.2 How to extract the spec (verified on 5 operations)

1. Read `https://apidocs.cafe24.com/en/sitemap.xml`. Endpoint pages are `/en/docs/admin/{slug}`, `/en/docs/front/{slug}`,
   `/en/docs/oidc/{slug}`; the previous version is under `/en/docs/2026-06-01/...`. Korean is at `/docs/...`, Japanese at `/ja/docs/...`.
2. Fetch a page's HTML; the last `<script src>` is that page's chunk, e.g. `/en/assets/js/510e8887.21e4a4d6.js` for `get-orders`.
3. In the chunk, the front matter field `"api":"<base64>"` is a zlib-deflated JSON document: one OpenAPI operation with
   `operationId`, `tags`, `method`, `path`, `servers`, `security`, `parameters`, `requestBody`, `responses` (schemas and
   examples), `securitySchemes`, `info`, a Postman request, and Cafe24 extensions.
4. Assemble the operations into one OpenAPI 3 document per API.

Two requests per operation, about 1,100 requests for the whole surface. Chunk file names carry a content hash and
change with every docs deploy, so step 2 cannot be skipped.

Extensions seen on every operation: `x-scope` (`READ_ORDER`), `x-rate-limit` (40), `x-request-limit` (items per
bulk call: 1 or 100), `x-cache`, `x-channels` (`cafe24`, `youtube`), `x-authorization` (`PUBLIC` or `PRIVATE`),
`x-network`. On parameters: `x-multiple-search` (comma list, OR), `x-custom-validation` (`isRequiredRelation[end_date]`),
`x-alias`.

The scripts I used are in the session scratch directory (it can disappear; copy it if the design Task wants them):
`/private/tmp/claude-501/-Users-ryankim-Workspace-etc-ryanium-proj-ryan-shopify-connector-java/b15212ef-8479-4cf1-8365-2fb2cfd7d26e/scratchpad/tools/`
— `sitemap.py`, `sidebar.py` (inventory of section 3), `op.py` (decodes one operation), `fields.py`. Decoded samples are in `../ops/`.

### 2.3 Reliability of that source

Good: it is Cafe24's own generated reference, complete per operation, versioned, in three languages, with required
flags, enums, maxima and examples. Defects found in the 5 decoded operations, all of which a generator must correct:

| Defect | Example | Correction |
| - | - | - |
| List response typed as `object` | `GET /orders` → `orders: {type: object, properties}`; the example is an array | Treat a plural top-level key on a list operation as an array of that object |
| Money typed `number`, sent as string | `price: number`, example `"1100.00"`; order amounts are typed `string` | Map every price and amount to `BigDecimal` with a lenient deserialiser |
| Flags are untyped strings | `display: string`, description "T: Display F: Do not display" | Keep `String` in the native layer; map to boolean in the adapter |
| Enums live in descriptions | `order_status` on items has no `enum`; the list parameter has one | Hand-maintained enum tables for the adapter |
| Front security is wrong | Front operations declare `oauth2: [read_product]`; the site's own script rewrites samples to Basic auth | Override security per API |
| Request `required` is thin | `POST /products` requires only `product_name` and `supply_price`; a guide example marks four fields | Trust the operation, verify against a mall |
| Published set is filtered | The site code hides operations marked internal; the changelog names endpoints with no page (3.4) | Allow hand-added operations |

Also check the [API terms](https://developers.cafe24.com/terms) before crawling in CI; I did not read them.

## 3. Endpoint inventory, version 2026-09-01

Counted from the sidebar data of the reference site (`docsSidebars` in chunk `0abf49b1`). "Resources" is the number
of resource groups the sidebar shows under the category; a group is the first path segment (`orders`, `products`).
The totals match the sitemap (534 Admin pages = 533 endpoints + 1 introduction).

### 3.1 Admin API — 18 categories, 115 resource groups, 533 endpoints

| Category | Resources | Endpoints | GET | POST | PUT | DELETE |
| - | - | - | - | - | - | - |
| store | 41 | 111 | 61 | 6 | 40 | 4 |
| order | 19 | 115 | 40 | 31 | 35 | 9 |
| shipping | 4 | 19 | 8 | 3 | 5 | 3 |
| product | 5 | 85 | 32 | 19 | 20 | 14 |
| category | 3 | 18 | 7 | 3 | 5 | 3 |
| collection | 5 | 15 | 10 | 2 | 2 | 1 |
| customer | 3 | 25 | 14 | 3 | 4 | 4 |
| mileage | 2 | 8 | 5 | 2 | 0 | 1 |
| privacy | 2 | 6 | 5 | 0 | 1 | 0 |
| personal | 3 | 5 | 5 | 0 | 0 | 0 |
| community | 4 | 23 | 11 | 4 | 5 | 3 |
| design | 2 | 10 | 5 | 2 | 2 | 1 |
| promotion | 7 | 33 | 15 | 8 | 5 | 5 |
| supply | 2 | 15 | 8 | 2 | 3 | 2 |
| application | 6 | 19 | 11 | 3 | 3 | 2 |
| notification | 4 | 12 | 6 | 3 | 2 | 1 |
| salesreport | 2 | 5 | 5 | 0 | 0 | 0 |
| translation | 1 | 9 | 5 | 0 | 4 | 0 |
| **Total** | **115** | **533** | **253** | **91** | **136** | **53** |

There is no PATCH. Resource groups with their endpoint counts:

- **store** (41): activitylogs 2, automessages 3, benefits 2, boards 2, carts 2, categories 2, coupons 2, currency 2,
  customers 2, dashboard 1, financials 2, images 2, information 2, kakaoalimtalk 3, kakaopay 2, mains 2, menus 1,
  mobile 2, naverpay 3, orderform 2, orders 4, payment 3, paymentgateway 8, paymentmethods 3, paymentservices 1,
  points 2, policy 2, privacy 6, products 5, promotion 2, redirects 4, restocknotification 2, seo 2, shippingmanager 1,
  shops 2, sms 2, socials 7, store 7, subscription 4, taxmanager 1, users 2.
- **order** (19): orders 75, cancellation 3, cancellationrequests 2, cashreceipt 4, collectrequests 1, control 1,
  exchange 3, exchangerequests 2, fulfillments 1, labels 2, orderform 4, payments 1, refunds 2, reservations 1,
  return 3, returnrequests 2, shipments 2, subscription 5, unpaidorders 1.
- **shipping** (4): carriers 5, regionalsurcharges 6, shipping 3, shippingorigins 5.
- **product** (5): products 63, bundleproducts 5, categories 8 (products in a category), mains 8 (products on the main page), payment 1.
- **category** (3): categories 10, autodisplay 4, mains 4.
- **collection** (5): brands 5, classifications 2, manufacturers 5, origin 1, trends 2.
- **customer** (3): customers 16, customergroups 8, social 1.
- **mileage** (2): points 6, credits 2.
- **privacy** (2): customersprivacy 4, products 2 (wishlist customers).
- **personal** (3): carts 1, customers 2 (wishlist), products 2 (carts).
- **community** (4): boards 13, commenttemplates 5, financials 1, urgentinquiry 4.
- **design** (2): themes 8, icons 2.
- **promotion** (7): benefits 6, commonevents 4, coupons 7, customerevents 3, customers 3 (coupons), discountcodes 5, serialcoupons 5.
- **supply** (2): suppliers 12, shipping 3.
- **application** (6): apps 2, appstore 4, databridge 1, recipes 3, scripttags 6, webhooks 3.
- **notification** (4): automails 2, customers 1 (invitation), recipientgroups 5, sms 4.
- **salesreport** (2): financials 2, reports 3.
- **translation** (1): translations 9 (store, categories, products, themes).

The categories the Task named are all present. Extra ones do not exist; "analytics" is a separate API, and
"checkout" and "ec" exist only as scope names (`read_checkout`, `write_checkout`, `write_ec`) in the Admin security scheme
([Admin introduction](https://apidocs.cafe24.com/en/docs/admin/cafe-24-admin-api)).

### 3.2 Front API — 4 categories, 8 resource groups, 18 endpoints

| Category | Resources | Endpoints | GET | POST |
| - | - | - | - | - |
| product | 4 | 12 | 12 | 0 |
| personal | 2 | 2 | 1 | 1 |
| category | 1 | 3 | 3 | 0 |
| customer_identifier | 1 | 1 | 1 | 0 |
| **Total** | **8** | **18** | **17** | **1** |

Groups: products 8 (list, one, variants, one variant, options, discountprice, decorationimages, icons),
productsdetail 1, categories-products 2, mains-products 1, carts 1 (`POST /carts`), products-carts-count 1,
categories 3, customers-identifier 1. The 2026-06-01 docs had 21 Front endpoints (20 GET, 1 POST); three were dropped
or moved in 2026-09-01.

### 3.3 Customer API — 2 categories, 6 endpoints

`GET /customers/userinfo` (scope `openid`); `GET /customers/orders`, `GET /customers/orders/{order_id}`,
`GET /customers/orders/{order_id}/items` (`read_customer_order`); `POST /customers/cancellationrequests`,
`POST /customers/cancellation` (`write_customer_order`).
([Customer API guide](https://apidocs.cafe24.com/en/docs/guide/customer-api-authentication#overview))

### 3.4 Endpoints that exist but have no reference page

The developer-centre changelog names endpoints that the 2026-09-01 sidebar does not list: `POST /api/v2/admin/orders`
("Create an order API", changed in 2026-09-01), `GET /api/v2/admin/items` and `GET /api/v2/admin/items/count`
(2025-12-01) ([versioning, API changelog](https://developers.cafe24.com/app/front/app/develop/api/versioning)).
The reference site's own script checks each operation for `x-internal` and `x-network: INTRANET`, and
`POST /fulfillments` carries the note "available only to authorized clients". So the published reference is a
filtered view; 533 is a lower bound. What the Admin API **does not offer** in the published set: create an order,
create a customer, list all customers, create a webhook subscription.

## 4. Authentication

Sources: [OAuth 2.0 guide](https://apidocs.cafe24.com/en/docs/guide/oauth2-authentication),
[Customer API guide](https://apidocs.cafe24.com/en/docs/guide/customer-api-authentication).

### 4.1 Admin API: OAuth 2.0 authorization code

| Step | Request |
| - | - |
| Authorize (browser only) | `GET https://{mall_id}.cafe24api.com/api/v2/oauth/authorize?response_type=code&client_id=..&state=..&redirect_uri=..&scope=mall.read_product+mall.read_order` |
| Callback | `302 {redirect_uri}?code=..&state=..`; errors as `?error=..&error_description=..&state=..&trace_id=..` |
| Token | `POST /api/v2/oauth/token`, `Authorization: Basic base64(client_id:client_secret)`, form body `grant_type=authorization_code&code=..&redirect_uri=..` |
| Refresh | Same endpoint, `grant_type=refresh_token&refresh_token=..` |
| Revoke | `POST /api/v2/oauth/revoke`, Basic auth, `token=..&token_hint=access_token|refresh_token`; returns 200 with no body, also for an invalid token |

- Every endpoint is on the mall's own host. **The mall ID must be known before the flow starts**; there is no global
  authorization server.
- `state` is required. `prompt` is optional (`consent`, `login`, `none`).
- Token response: `access_token`, `expires_at`, `refresh_token`, `refresh_token_expires_at`, `client_id`, `mall_id`,
  `user_id`, `scopes[]`, `issued_at`, `shop_no`, `token_type: Bearer`. Expiry is an absolute timestamp without offset
  (`2021-03-01T14:00:00.000`), not `expires_in`.
- Lifetimes: authorization code 1 minute, single use; access token 2 hours; refresh token 2 weeks.
- **Rotation:** a refresh returns a new refresh token and "Previous Refresh Token is automatically revoked". A lost
  response means the merchant must re-authorize; a mall idle for 2 weeks also loses its grant. The SDK needs an atomic
  token store with a per-mall lock.
- Only `client_secret_basic` is supported at the token endpoint, per the OIDC discovery document. The "Getting Started"
  page shows the secret in the form body instead; treat that page as loose (section 9).
- Scopes: a `read_` and a `write_` scope per reference category (20 read, 18 write; `read_analytics`, `read_checkout`,
  `write_checkout` and `write_ec` have no category, `personal` and `salesreport` are read-only). In the authorize URL
  they carry the prefix `mall.` (`mall.read_product`); the operations list them without it (`read_product`).
  A token without the scope gets 403.
- Errors at the token endpoint follow RFC 6749: `{"error": "invalid_grant", "error_description": "..."}` with 400 or 401.

### 4.2 Front API

- No OAuth. Recommended: `Authorization: Basic base64(client_id:front_api_key)`; the `front_api_key` is issued in the
  Developer Center and must be kept like the secret, so it is a server-side call.
- Fallback: header `X-Cafe24-Client-Id: {client_id}`. This counts as unauthenticated and gets a "reduced limit"
  (number not published). If both headers are sent, `Authorization` wins.
- The older developer-centre page says the Front API must be called through the browser SDK
  (`CAFE24API.init`, `CAFE24API.get('/api/v2/products/10', cb)`)
  ([Using the Front API](https://developers.cafe24.com/app/front/app/develop/api/frontapi)).
- The Front API returns only what a visitor may see (displayed, selling products), for one `shop_no`.

### 4.3 Customer API (OIDC)

Same `/oauth/authorize` and `/oauth/token`, with `scope=openid read_customer_order`; the app must be configured for
OIDC, and the session must be a shopper's (an operator session drops `openid`). PKCE with `S256` is required for the
client profiles `android`, `ios`, `single-page-application`, `ai-agent`. The token response adds an RS256 `id_token`;
keys at `/api/v2/.well-known/jwks.json`, discovery at `/api/v2/.well-known/openid-configuration`. Customer scopes have
no `mall.` prefix and cannot be mixed with admin scopes.

### 4.4 App launch (not OAuth, but the adapter needs it)

When an operator opens the app from the mall admin, Cafe24 calls the app URL with `mall_id`, `shop_no`, `user_id`,
`user_name`, `user_type` (`P` head admin, `A` sub-admin, `S` supplier), `lang`, `nation`, `is_multi_shop`, `timestamp`,
optional `auth_config`, and `hmac` (Base64). The app sorts the other parameters alphabetically into a URL-encoded query
string and compares an HMAC-SHA256 of it with `hmac`
([Permission to run apps](https://developers.cafe24.com/app/front/app/develop/manage/runappauth)).
This is how the app learns the mall ID before OAuth. The page's wording of the key is unclear (section 9).

## 5. Rate limits, pagination, errors, idempotency, dates

### 5.1 Rate limits

Sources: [quota guide](https://apidocs.cafe24.com/en/docs/guide/api-quota),
[operational policy](https://developers.cafe24.com/app/front/app/develop/api/operation),
[status codes](https://apidocs.cafe24.com/en/docs/guide/status-codes).

| Layer | Limit | Signal |
| - | - | - |
| Burst (leaky bucket) | Capacity 40, drains 2 per second | `X-Api-Call-Limit: 8/40` on every response |
| Quota, calls | 3,000 per 10 minutes (default; a mall can have its own) | `X-Cafe24-Call-Usage` (percent), `X-Cafe24-Call-Remain` (seconds, only at ≥ 100 %) |
| Quota, processing time | 600 seconds per 10 minutes | `X-Cafe24-Time-Usage`, `X-Cafe24-Time-Remain` |
| Over either | HTTP 429, body `{"error": {"code": 429, ...}}` | `Retry-After` (seconds) and the limit header, per the decoded operations |

- Scope of the bucket: the operational policy says "per store (mall_id), per API"; the quota guide says the Admin API is
  "Measured per Access Token". The two pages disagree; assume the stricter reading (one bucket per mall and app).
- Calling while blocked pushes usage above 100 % and lengthens the block.
- Each operation carries `x-rate-limit: 40`; the policy says some APIs allow more.
- The 429 response of every decoded operation declares two headers: the bucket header and `Retry-After`
  (integer seconds, example 3600). Read header names case-insensitively.
- The Analytics API uses different headers: `X-RateLimit-Remaining`, `X-RateLimit-Requested-Tokens`,
  `X-RateLimit-Burst-Capacity`, `X-RateLimit-Replenish-Rate`.
- Recommended client behaviour from the guide: stay at or below 2 requests per second per mall, slow down above 80 % of
  the bucket, exponential backoff on 429, bulk writes sequential with 0.5 s gaps.

### 5.2 Pagination

Source: [GET guide](https://apidocs.cafe24.com/en/docs/guide/how-to-use-get-api) and decoded operations.

- `limit` and `offset` query parameters. No cursor, no `Link` header, no total in the list response.
- A separate `GET /{resource}/count` exists for many lists (orders, products, categories, brands, coupons, ...).
- Caps are per endpoint and **the offset has a hard maximum**:

| Endpoint | `limit` default / max | `offset` max |
| - | - | - |
| `GET /admin/orders` | 10 / 1000 | 15000 |
| `GET /products` (Front) | 10 / 100 | 5000 |
| `GET /admin/webhooks/logs` | — / 10000 | none; `since_log_id` |

- To read past the offset cap: narrow by date range (`start_date`+`end_date` on orders, `created_start_date`,
  `updated_start_date` on products; both ends are required together) or use the keyset parameter where one exists
  (`since_product_no` on product lists).
- Order search by cancellation, exchange or return dates is limited to orders placed within 3 months of the search
  start date since 2025-12-01 ([versioning changelog](https://developers.cafe24.com/app/front/app/develop/api/versioning)).
- Comma lists in filters are OR, at most 100 values (`product_no=11,12,13`).
- `GET /products/128` returns more fields than `GET /products?product_no=128`.

### 5.3 Field selection and embedding

- `fields=product_no,product_name` returns only those fields.
- `embed=variants,inventories` returns child resources in the same response. Allowed values are per endpoint:
  orders accept `items, receivers, buyer, return, cancellation, exchange`; a product accepts `variants, memos, hits, seo`
  and more; a variant list accepts `inventories`.

### 5.4 Request and response envelope

- Write body: `{"shop_no": 1, "request": {...}}`; bulk: `{"shop_no": 1, "requests": [{...}, ...]}`. A POST or PUT
  without `request` gets 400 "Please enter the Request parameter".
- Response body: one key named after the resource, singular for one object (`{"product": {...}}`), plural for a list
  (`{"orders": [...]}`). There is no common wrapper. The GET guide's examples with `"resource"` are illustrative only.
- `Content-Type: application/json` is required, on GET as well; otherwise 400.

### 5.5 Errors

Source: [error codes](https://developers.cafe24.com/app/front/app/develop/api/errors),
[status codes](https://apidocs.cafe24.com/en/docs/guide/status-codes).

| Shape | When |
| - | - |
| `{"error": {"code": 422, "message": "Product name is a required field. (parameter.product_name)"}}` | Validation |
| `{"error": {"code": 422, "message": "...", "more_info": {...submitted fields...}}}` | Execution failed |
| `{"errors": [{"code": "422", "message": "...", "more_info": {...}}, ...]}` with 422 | All items of a bulk call failed |
| `{"products": [...], "errors": [...]}` with **207** | Bulk call partly succeeded |

- `code` repeats the HTTP status (integer in single errors, string in bulk examples). The only way to tell causes
  apart is the message text, which is localised.
- Statuses: 200, 201, 202 (async accepted, poll), 204, 207, 400, 401, 403, 404, 409, 422, 429, 500, 503, 504.
- 403 has five meanings: missing scope, plain HTTP, mall not on the "new product management" version, **app deleted
  from the mall** ("Uninstalled app. Please re-acquire admin consent."), client blocked.
- 409 "Resource already up to date": a PUT that changes nothing.

### 5.6 Idempotency

Not supported. None of the seven guides, the operational policy, the error page or the five decoded operations
mentions an idempotency key or header. A POST that timed out must be checked by reading back (for shipments by
`tracking_no`, for products by `custom_product_code`), not replayed. The 409 on an unchanged PUT makes repeated PUTs
safe but noisy.

### 5.7 Date, time, time zone

- Responses: ISO 8601 with offset, `2018-01-18T11:19:27+09:00`. Korean malls answer in `+09:00`.
- Filters accept `YYYY-MM-DD` or the full form; the offset must be URL-encoded.
- Some fields are date only (`made_date: "2020-07-10"`, brand `created_date: "2018-01-01"`).
- OAuth timestamps have milliseconds and no offset.

## 6. Webhooks

Source: [Using webhooks](https://developers.cafe24.com/app/front/app/develop/webhook/manage); API side from the decoded
`GET /webhooks/logs` and `PUT /webhooks/setting`.

- **Subscription is configured in the Developer Center only** (Products > Apps > App setup > Webhook: pick event,
  URL, on/off; a TEST button sends sample data). It is per app, the same for every mall. Only events covered by the
  app's scopes can be picked, and a scope cannot be removed while a webhook depends on it.
- **By API** (scope `application`): `GET /admin/webhooks/setting` and `PUT /admin/webhooks/setting` with
  `{"request": {"reception_status": "T"|"F"}}` switch delivery for one mall; `GET /admin/webhooks/logs` lists
  deliveries (`event_no`, `requested_start_date`, `success=T|F`, `log_type=G sent|R resent|T test`, `since_log_id`,
  `limit` ≤ 10000) with request body, endpoint, HTTP code and response.
- **Delivery:** `POST` to the registered HTTPS URL (port 443), JSON. Source IPs: 119.205.223.208, .209, .213, .214,
  .215 and 203.245.45.182, .183.
- **Payload:** `{"event_no": 90001, "resource": {"mall_id": "...", "event_shop_no": "1", ...resource fields...}}`.
  Events are numbers, not names. The mall is identified inside the body.
- **Verification:** header `X-API-Key` carries the app's webhook verification key from the Developer Center; it can be
  reissued. It is a static shared secret: **there is no signature over the body**, so authenticity rests on the key and
  on TLS, and integrity cannot be checked. The SDK should compare in constant time and may also check the source IP.
  `X-Trace-ID` identifies the delivery and matches `trace_id` in the logs.
- **Retry:** not documented. The page says webhooks "may be missed or dropped" and recommends polling the log API and
  reconciling through the normal APIs. The log type "R: Resent" shows that resends happen, but neither the count nor
  the schedule nor the expected response is stated.
- A separate "payment cancellation completion notice" webhook exists for PG apps.

Events ([same page](https://developers.cafe24.com/app/front/app/develop/webhook/manage)), 82 in total:

| Group | Event numbers |
| - | - |
| App lifecycle | 90077 deleted, 90078 expired, 90079 subscription renewed |
| App billing | 90157 paid, 90158 refund requested, 90159 refunded |
| Products | 90001 added, 90002 edited, 90041 bulk edited, 90003 deleted, 90022 restored, 90075 variant inventory changed, 90150 sold-out status changed |
| Orders | 90023 order processed, 90024 shipping status, 90071 shipping bulk, 90025 payment status, 90026 cancellation, 90072 cancellation bulk, 90028 exchange, 90027 return, 90074 return bulk, 90029 refund, 90073 refund bulk, 90031 item added, 90064 shipping info changed, 90066/90068/90069 memo added/edited/deleted, 90070 checkout form deleted, 90084 added to cart, 90162 tracking number changed |
| Customers | 90032 signed up, 90063 social link, 90080 account changed, 90143 signed in, 90144 level changed, 90145 deactivated, 90146 reactivated, 90147 deleted, 90148 points changed |
| Boards | 90033–90039 (posts, comments, urgent requests) |
| Categories | 90042 added, 90043 edited, 90046 layout bulk, 90044 deleted, 90045 order changed |
| Suppliers | 90090–90093 |
| Carriers | 90100–90102 |
| Store | 90110–90112 additional shop added/edited/deleted, 90113–90115 sub-admin, 90116 privacy settings, 90117/90119 domain, 90121 profile, 90166 deleted, 90167 deactivated, 90168 reactivated, 90169 blocked |
| Settings | 90142 Kakao Sync |
| Incentive | 90047, 90048, 90050 |
| Coupons | 90151 edited, 90152 deleted, 90153 registered, 90154 issuance status |

## 7. Model facts for the adapter

From the decoded operations `GET /admin/orders`, `GET /admin/orders/{id}/items`, `GET /admin/products/{no}`,
`POST /admin/products`, `GET /products` (Front), and the endpoint pages
[variants](https://apidocs.cafe24.com/en/docs/admin/get-products-by-product-no-variants),
[inventories](https://apidocs.cafe24.com/en/docs/admin/put-products-by-product-no-variants-by-variant-code-inventories),
[customers](https://apidocs.cafe24.com/en/docs/admin/get-customers),
[shipments](https://apidocs.cafe24.com/en/docs/admin/post-orders-by-order-id-shipments),
[cancellation](https://apidocs.cafe24.com/en/docs/admin/post-cancellation),
[fulfillments](https://apidocs.cafe24.com/en/docs/admin/post-fulfillments).

### 7.1 Products, variants, options

| Concept | Cafe24 |
| - | - |
| Product id | `product_no` (integer, the path id) and `product_code` (8 characters, `P000000T`). `custom_product_code` (≤ 40) is the merchant's own code. |
| Variant id | `variant_code`, exactly 12 characters (`P000000N000A` = product code + suffix). No numeric id. `custom_variant_code` is the merchant SKU. |
| Options | `has_option` `T`/`F`; `option_type` `C` combination-integrated, `S` combination-separated, `E` linked products, `F` independent selection; a variant carries `options: [{name, value}]`. Options are a child resource (`/products/{no}/options`), created with the product or separately. |
| Price | `price`, `retail_price`, `supply_price`, `price_excluding_tax` on the product; a variant has only `additional_amount` (a delta on the product price). No per-variant absolute price, no compare-at per variant. |
| Status | Two independent flags: `display` (visible) and `selling` (purchasable), each `T`/`F`. `sold_out` is derived. Optional approval flow (`approve_status`). |
| Classification | `category` (array of category numbers with display flags), plus `brand_code`, `manufacturer_code`, `trend_code`, `supplier_code`, `classification_code`, each an 8-character code with a default such as `B0000000`. |
| Images | `detail_image`, `list_image`, `tiny_image`, `small_image`, `additional_image[]`; uploaded first through `POST /products/images`. |
| Required on create | `product_name` (≤ 250) and `supply_price`. Defaults: `display=F`, `selling=F`, `has_option=F`. `hscode` is required when `shipping_scope` is overseas. |
| Fields Shopify has no place for | `supply_price`, `margin_rate`, `tax_type` (`A` taxable, `B` duty-free, `C` small goods) and `tax_rate`, `product_condition`, `origin_place_no`/`made_in_code`, `hscode`, `shipping_fee_type` and per-product shipping rates, `buy_limit_*`, `points_*`, `adult_certification`, `use_naverpay`, `use_kakaopay`, `payment_info`/`shipping_info`/`exchange_info`/`service_info` texts, `mobile_description`, `eng_product_name`, `internal_product_name`. |
| Bundles | Separate resource `bundleproducts`; order items carry `product_bundle`, `product_bundle_no`, `product_bundle_type`. |
| Channels | Each operation and many fields are marked for channels `cafe24` and `youtube` (YouTube Shopping); many fields are "not available" for the YouTube channel. |

### 7.2 Inventory

- Inventory belongs to the variant: `GET|PUT /products/{product_no}/variants/{variant_code}/inventories`.
- Fields: `use_inventory` (`T`/`F`; `F` means unlimited), `quantity`, `safety_inventory`, `important_inventory`
  (`A`/`B`), `inventory_control_type` (`A` deduct on order, `B` deduct on payment), `display_soldout`, `origin_code`
  (shipping origin).
- Write either an absolute `quantity` or, since 2026-12-01, a relative `quantity_delta`
  ([changelog](https://developers.cafe24.com/api/changelog/front/list)). One variant per call (`x-request-limit: 1`).
- No location or warehouse dimension in the write model beyond `origin_code`; no inventory item object, no inventory
  levels list across variants. Webhook 90075 reports changes.

### 7.3 Multi-shop and language

- A mall (`mall_id`) holds several shops, numbered by `shop_no`, default 1, one per language or market; the launch
  page says up to 6 including the default.
- `shop_no` is a query parameter on reads and a top-level body field on writes; omitted means shop 1. Every resource
  echoes `shop_no`. One token serves all shops of the mall (the token response names one `shop_no`).
- A product is one record with per-shop values: the same `product_no` read with another `shop_no` returns that shop's
  name, price and currency. `translated` and the `translation` category manage the texts.
- Currency is a shop setting (`GET /admin/currency`, `GET /admin/shops`); an order has `currency`, plus
  `presentment_currency` and `exchange_rate` for shopper-currency display.

### 7.4 Orders

| Concept | Cafe24 |
| - | - |
| Order id | `order_id`, a string `YYYYMMDD-NNNNNNN` (`20170710-0000013`). |
| Line id | `order_item_code` = order id + `-NN` (`20170710-0000013-01`); also `item_no` (integer). |
| Line contents | `product_no`, `product_code`, `variant_code`, `option_id`, `option_value`, `additional_option_values`, `quantity`, `product_price`, `option_price`, `additional_discount_price`, `payment_amount`, `supplier_id`, `made_in_code`. |
| Status lives on the line | Each item has `order_status` (a code such as `N40`), `status_code` (`N1` normal, `N2` exchanged product, `C1` cancelled before deposit, `C2` cancelled before delivery, `C3` return, `E1` exchange), `status_text`, `order_status_before_cs`, `claim_code`, `claim_reason_type`, `shipping_code`, `tracking_no`. |
| Order-level summary | `paid` (`T`/`F`/`M` partial), `canceled` (`T`/`F`/`M`), `shipping_status` (`F` awaiting, `M` in transit, `T` delivered, `W` on hold, `X` awaiting confirmation), `payment_date`, `cancel_date`. |
| Amounts | `initial_order_amount` and `actual_order_amount`, each with `order_price_amount`, `shipping_fee`, `points_spent_amount`, `credits_spent_amount`, `coupon_discount_price`, `membership_discount_amount`, `app_discount_amount`, `total_amount_due`, `payment_amount`, `tax`; all strings. `payment_amount` on the order is typed number. |
| Buyer and receiver | Not in the order by default: `embed=buyer,receivers` or `/orders/{id}/buyer`, `/orders/{id}/receivers`. `member_id` and `member_email` are on the order; guest orders have `member_type` 3. Several receivers per order are possible (`multiple_addresses`). |
| Payment | `payment_method[]` (`cash` bank deposit, `card`, `tcash`, `icash` virtual account, `cell`, `deferpay`, ...), `payment_gateway_names[]`, `bank_code`, `use_escrow`, `postpay`, `easypay_name`. Bank deposit orders start unpaid. |
| Origin | `order_place_id` (`cafe24`, `mobile`, `NCHECKOUT` NAVER Pay, marketplaces), `market_id`, `market_order_no`, `order_from_mobile`. |
| Search | `start_date`+`end_date` with `date_type` (`order_date` default, `pay_date`, `shipbegin_date`, `shipend_date`, `cancel_date`, ...), `order_status`, `payment_status`, `member_id`, `product_no`, and about 40 more. |

Order status codes (from the `order_status` parameter of `GET /admin/orders`; the description was cut after E13 in my
extract, so the E and later codes are incomplete):

| Code | Meaning | Code | Meaning |
| - | - | - | - |
| N00 | awaiting payment | C00 | cancellation requested |
| N10 | order in progress | C10 / C11 | cancellation accepted / rejected by admin |
| N20 | preparing for shipment | C34 / C35 / C36 | cancelling: awaiting refund / refund complete / refund on hold |
| N21 | awaiting shipment | C40–C43 | canceled; refund pending, in progress, on hold |
| N22 | shipment on hold | C47 / C48 / C49 | canceled before payment: customer / auto / admin |
| N30 | in transit | R00, R10–R13 | return requested, accepted, rejected, on hold, picked up |
| N40 | delivered | R20, R30, R31, R34, R36 | return collected, in progress, refund states |
| N50 | purchase confirmed | R40–R43 | returned; refund states |
| N01, N02, N03 | exchange accepted variants, awaiting card payment | E00, E10–E13 | exchange requested, accepted, rejected, on hold, ... |

### 7.5 Shipping, cancellation, return, exchange

- **Ship:** `POST /orders/{order_id}/shipments` with required `tracking_no` (≤ 40), `shipping_company_code` (a Cafe24
  carrier code such as `0001`), `status` (`standby` or `shipping`); optional `order_item_code[]`, `shipping_code`,
  `carrier_id`. Bulk across orders: `POST /shipments`, `PUT /shipments`. A shipment is identified by `shipping_code`
  (`D-20180627-0000017-00`). Delivery completion and purchase confirmation are further status updates on the same resources.
- `POST /fulfillments` is the same for logistics apps and "available only to authorized clients".
- **Claims are three separate resource families**, each with request and execution steps, each keyed by `claim_code`
  (`C20190805-0000007`): `cancellation` + `cancellationrequests`, `return` + `returnrequests`,
  `exchange` + `exchangerequests`; per order (`POST /orders/{id}/cancellation`) or bulk (`POST /cancellation`, 100 orders).
- Cancellation body: `order_id`, `status` (`accepted`, `canceling`, `canceled`) required; `items[{order_item_code, quantity}]`,
  `reason`, `claim_reason_type` (letter code), `recover_inventory`, `recover_coupon`, `refund_method_code[]`,
  refund bank account fields, NAVER Pay and Kakao Pay reason codes.
- **A cancellation through the API does not cancel the payment at the gateway**: "the refund is completed, but the PG
  is not canceled, and you have to cancel the PG separately."
- Refunds are read-only (`GET /refunds`, `GET /refunds/{refund_code}`) apart from a status update under the order.
- Orders cannot be created through the published Admin API (section 3.4).

### 7.6 Customers

- The key is `member_id`, the shopper's login ID (string ≤ 20). There is no numeric customer id.
- `GET /admin/customers` **requires `cellphone` or `member_id`**; it is a lookup, not a list. It returns account
  facts: `group_no`, `member_authentication`, `use_blacklist`, `sms`, `news_mail`, `total_points`, `available_points`,
  `available_credits`, `gender`, `last_login_date`, `created_date`.
- Personal data (name, email, phone, address, birthday) is a different resource under a different scope:
  `GET /admin/customersprivacy` (list, count, one) with `read_privacy`. The store must have agreed to provide personal
  data to third parties (webhook 90116 reports changes).
- There is no create-customer endpoint; `DELETE /customers/{member_id}` exists. Groups: `customergroups`. Points and
  credits: `mileage`.
- Guests have no customer record; their data is only on the order's buyer.

## 8. Largest differences from Shopify for the unified API

| # | Difference | Absorb in the adapter | Expose as extension |
| - | - | - | - |
| 1 | No GraphQL; REST with offset paging and hard offset caps | Unified cursor = encoded (date window or `since_*`, offset); split windows when a cap is near | — |
| 2 | Refresh token rotates, 2 h / 2 w lifetimes; Shopify offline tokens do not expire | Token store interface with compare-and-swap; "reauthorization required" as a typed error | `refreshTokenExpiresAt` |
| 3 | Mall-scoped hosts and mall ID needed before OAuth | Mall ID as the tenant key, like Shopify's shop domain | — |
| 4 | Multi-shop: every call takes `shop_no`; Shopify has one shop per token and uses Markets | `shopNo` in the request context, default 1 | `shopNo` on every entity |
| 5 | Ids are strings with meaning (`order_id`, `variant_code`, `member_id`) and products have two ids | Opaque string ids in the unified model | `productCode`, `customProductCode` |
| 6 | Variant price is a delta on the product price | Compute absolute price on read, delta on write | `additionalAmount`, `supplyPrice`, `retailPrice` |
| 7 | Status is two flags (`display`, `selling`) | Map to ACTIVE/DRAFT/ARCHIVED with a fixed table | both flags |
| 8 | Order state is per line item, in ~60 codes, plus Korean payment flows (bank deposit, virtual account) | Derive order-level financial and fulfillment status from the items | raw `orderStatus`, `statusCode`, `orderPlaceId`, `paymentMethod` |
| 9 | Cancel, return and exchange are first-class resources with request/accept steps; an API cancel does not refund at the gateway; exchange has no single Shopify counterpart | Unified `cancel`, `return`; document the gateway gap | `claimCode`, claim types, exchange API in the native layer only |
| 10 | Fulfillment needs a Cafe24 carrier code and has `standby`/`shipping` states; no fulfillment orders or locations | Carrier mapping table (carriers API) | `shippingCompanyCode`, `shippingCode` |
| 11 | Inventory is on the variant, single stock figure, optional `use_inventory=F` (unlimited) | One implicit location; `adjust` via `quantity_delta`, `set` via `quantity` | `inventoryControlType`, `safetyInventory` |
| 12 | Customer data is split by privacy scope; no list-all, no create | Two calls per customer; unified `list` backed by `customersprivacy` | `groupNo`, points, credits |
| 13 | Webhooks: numeric events, set up in the console, static key, no documented retry, no body signature | Event-number to unified-topic table; verify `X-API-Key`; `subscribe()` unsupported, `setReception(on/off)` instead | `eventNo`, `traceId` |
| 14 | Money without currency per amount; taxes as `tax_type`/`tax_rate` on the product | Attach shop currency in the adapter | `taxType` |
| 15 | No idempotency key; 409 on no-op PUT; 207 partial success | Treat 409 as success on update; surface per-item results | — |
| 16 | Booleans as `T`/`F`/`M`, enums as letters, messages localised | Convert in the adapter | raw codes where lossy |
| 17 | Quota on processing time as well as call count | Limiter reads all five headers | — |
| 18 | Categories are a tree with manual product placement; brand, manufacturer, trend, supplier are separate code lists; no metafields (closest: `additional_information`, `customproperties`) | Unified `collection` = category; vendor = brand | the code lists |

## 9. Not verified

| # | Claim or gap | Why it is not verified |
| - | - | - |
| 1 | Nothing in this report was checked against a live mall. | No credentials; research only. |
| 2 | The embedded operations cover the whole surface in the same form. | I decoded 5 of 557 operations and read 8 more as page source. |
| 3 | The Postman collection: its URL, coverage, and whether it is current. | The "Run in Postman" target was not in the text I could read; the environment zip was not opened. |
| 4 | No official server-side SDK exists. | One web search and the developer-centre navigation; absence is not proven. |
| 5 | No GraphQL exists. | Rests on the reference structure, the policy text and one search; Cafe24 nowhere states it in the negative. |
| 6 | Webhook retry count, schedule, timeout and required response code. | Not on the webhook page; the "Event sample data" page and the FAQ were not read. |
| 7 | The key of the app-launch HMAC. | The page says "Hash the Client ID ... with sha256", which is garbled; from memory the key is the client secret (HMAC-SHA256, Base64). Confirm before coding. |
| 8 | Whether the rate bucket is per mall, per mall and app, or per token. | Two official pages disagree (5.1). |
| 9 | The reduced Front API limit without Basic auth. | The guide gives no number. |
| 10 | `limit` and `offset` caps for Admin products, customersprivacy and other lists. | Only orders (Admin), products (Front) and webhook logs were decoded. From memory Admin products is 100 / 8000. |
| 11 | Order status codes after E13 and the full payment-method list. | The parameter description was truncated in my extract. |
| 12 | Maximum date range of an order search and the default when no dates are given. | Not read; from memory 3 months. |
| 13 | The exact text of the 429 headers and whether `Retry-After` is always sent. | Taken from the operation schema (example 3600), not from a response. |
| 14 | Time zone of timestamps for non-Korean malls and of the OAuth expiry fields. | Examples only show `+09:00`; the OAuth fields have no offset and the guide does not name the zone. |
| 15 | Multi-shop limit of 6. | From the app-launch page; from memory the limit was raised later. |
| 16 | That `POST /admin/orders` and `GET /admin/items` are callable by ordinary apps. | They appear only in the changelog (3.4). |
| 17 | Details of the Analytics, D.Collection, PG and MCP APIs (base URLs, endpoints, limits). | Only their index pages were read. |
| 18 | The API terms allow crawling the reference to rebuild the spec. | Terms page not read. |
| 19 | "Getting Started" on apidocs: token request with the secret in the body, error body with a string `code` and `more_info` URL, refresh token "14 days". | That page conflicts with the OAuth guide, the error page and the decoded operations on the first two points; I followed the latter. |
| 20 | Counts of webhook events (82) and of Admin scopes (38). | Counted by hand from the pages. |
| 21 | Front API endpoints removed between 2026-06-01 and 2026-09-01 (21 → 18). | Counts from the sitemap only; the three were not identified. |
