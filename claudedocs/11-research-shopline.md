# 11 — Research: the SHOPLINE API surface for app developers

Research only, done on 2026-12-09 for branch `feature/multi-commerce-sdk`. No code was changed and nothing was
called against a real store: every fact comes from the public pages and files named next to it.
Section 12 lists what is not verified.

## 0. Recommendation for the SHOPLINE native layer

1. **Target the global platform first**: stores on `{handle}.myshopline.com`, documented at developer.shopline.com.
   It is the one built like Shopify (versioned Admin REST, Admin GraphQL, Storefront GraphQL, webhooks). The older
   Asian platform (`open.shopline.io/v1`) is a different API and should be a separate, later module (section 1).
2. **Generate from the Admin REST OpenAPI file, REST first.** SHOPLINE publishes an OpenAPI 3.0.0 file per version
   (`openapi-v20260901.json.gz`: 321 paths, 446 operations, every one with an `operationId`). REST is the only API
   that covers orders, fulfillment, webhooks, metafields and store settings.
3. **Admin GraphQL second, and only for what REST lacks** (B2B companies, member points and store credit, customer
   segments, automatic discounts, translations). It has 68 queries and 92 mutations and **no order operations at
   all**. No Admin GraphQL schema file is published; it would have to come from introspection (not verified).
4. **The OpenAPI file needs a normalising step before generation**: it has no `components.schemas` (every schema is
   inline), no `servers`, an empty title, and few `required` flags.
5. **Hand-write** the OAuth flow (non-standard: signed headers, 10-hour token, no refresh token), HMAC signing,
   `Link`-header pagination, a 4 requests/second throttle (no rate limit headers exist) and webhook verification.
6. Pin **`v20260901`** (the newest version the documentation marks stable today).

## 1. Which SHOPLINE

There are two platforms under the same brand. They share no API.

| | Global platform ("SHOPLINE", myshopline) | Asian platform (shoplineapp) |
| - | - | - |
| Store address | `https://{handle}.myshopline.com` | `*.shoplineapp.com` |
| Developer documentation | https://developer.shopline.com (English, Simplified Chinese) | https://open-api.docs.shoplineapp.com (API reference) and https://shopline-developers.readme.io (app guides), both Traditional Chinese and English |
| Partner site | https://developer.myshopline.com ("Partner Portal") | https://developers.shoplineapp.com ("Developer Center") |
| Admin API | REST `https://{handle}.myshopline.com/admin/openapi/{version}/...json`, GraphQL `/admin/graph/{version}/graphql.json` | REST only, one host for all merchants: `https://open.shopline.io/v1` |
| Versions | Dated, `v20260901` | One rolling version (the reference says `2.353.5`) |
| Token | OAuth, 10 hours, bearer | Merchant-made staff token (optionally never expires), or OAuth through the Developer Center, bearer |
| Shape | Close to Shopify Admin REST | Its own model (addon products, gifts, membership tiers, store credits, live streaming) |

Sources: REST and GraphQL paths, https://developer.shopline.com/docs/apps/api-instructions-for-use/api-versioning-guide ;
Asian base URL and version, the OpenAPI block inside https://open-api.docs.shoplineapp.com/reference/get_orders-1.md ;
Asian token, https://open-api.docs.shoplineapp.com/docs/getting-started and
https://shopline-developers.readme.io/docs/api-keys ; Asian OAuth host,
https://shopline-developers.readme.io/docs/authorization-server-uri-params.md .

**Which merchants.** The Asian platform is the original product for merchants in Taiwan and Hong Kong (its
documentation is written in Traditional Chinese first, and its app store is on `apps.shopline.hk`). The global
platform is the newer product; its app install request names store languages `zh-hans-cn`, `zh-hant-tw`, `en`,
`ms`, `vi`, `th`, `id`, `ja` (https://developer.shopline.com/docs/apps/api-instructions-for-use/app-authorization).
Two integration vendors state that `.shoplineapp.com` stores (Taiwan/Hong Kong) "run a completely different API"
(https://www.agentplanners.com/docs/shopline). I found no SHOPLINE page that states the split by region, so the
region mapping is in section 12.

**Target first: the global platform.** Reasons: (a) it has the same structure as Shopify, so the adapter and the
unified API map with the least work; (b) it publishes a machine-readable REST definition per version; (c) it has a
public app model with OAuth, where the Asian Open API first needs SHOPLINE to enable "API Auth" for each merchant.
If the owner's customers are Taiwan or Hong Kong merchants, the Asian platform is the one they use, and this
choice must be reversed: that is open question 1.

The rest of this report is about the global platform unless a line says "Asian platform".

## 2. APIs offered to apps

| API | Base URL | Versioned | Notes |
| - | - | - | - |
| Admin REST | `https://{handle}.myshopline.com/admin/openapi/{version}/{endpoint}.json` | yes | "eight concurrent versions in a rolling window" |
| Admin GraphQL | `POST https://{handle}.myshopline.com/admin/graph/{version}/graphql.json` | yes | max query depth 13 |
| Storefront GraphQL | `POST https://{handle}.myshopline.com/storefront/graph/{version}/graphql.json`, or the store's custom domain | yes | token from Admin REST `storefront_access_tokens` |
| Webhooks | pushed to the app | yes | the version is chosen per subscription |
| Ajax API, Sline, Handlebars (themes) | storefront | no | not relevant to the SDK |
| Payments app API, Checkout UI extensions, App Bridge, POS extensions, Pixel, Multipass, App proxy | various | — | extension points, not data APIs |

Sources: https://developer.shopline.com/docs/apps/api-instructions-for-use/api-versioning-guide ,
https://developer.shopline.com/docs/apps/api-instructions-for-use/rest-admin-api/overview ,
https://developer.shopline.com/docs/apps/api-instructions-for-use/graph-ql-admin-api/overview ,
https://developer.shopline.com/docs/apps/api-instructions-for-use/storefront-api/overview ,
https://developer.shopline.com/llms.txt (the index of all pages).

**So the coordinator's belief is confirmed in part**: SHOPLINE does offer both an Admin REST and an Admin GraphQL
API, but they are not two views of the same data. GraphQL covers a smaller and different set of domains (section 4).

**Versioning** (https://developer.shopline.com/docs/apps/api-instructions-for-use/api-versioning-guide):

- Name: `vYYYYMMDD`, in the URL path. A new version "typically every three months" (the table has no `v20250901`).
- Each version goes unstable → release candidate → stable. A stable version "typically remains active for 12
  months"; two consecutive stable versions overlap for 9 months. SHOPLINE may extend an old version.
- A removed endpoint answers HTTP 405 in the version that removed it.

| Version | Status on the page | Stable date | Earliest deprecation |
| - | - | - | - |
| `v20270301` | Unstable | 2027-03-01 | 2028-03-01 |
| `v20261201` | Release candidate | 2026-12-01 | 2027-12-01 |
| `v20260901` | Stable | 2026-08-14 | 2027-09-01 |
| `v20260601` | Stable | 2026-06-01 | 2027-06-01 |
| `v20260301` | Stable | 2026-03-01 | 2027-03-01 |
| `v20251201` | Stable | 2025-12-01 | 2026-12-01 |
| `v20250601`, `v20250301` | Stable (past their listed dates) | | 2026-06-01, 2026-03-01 |

**Current stable version today: `v20260901`.** The page still shows `v20261201` as release candidate although its
stable date (2026-12-01) has passed; the reference pages and SHOPLINE's own registry file also name `v20260901` as
the latest (`"latest":"v20260901"` in the registry of section 3). `v20261201` changes the customer model
(`gender`, `tags`, address field names; https://developer.shopline.com/docs/apps/api-instructions-for-use/api-release-notes/api-release-notes),
so the SDK's customer DTOs must be version-aware from the start.

## 3. Machine-readable descriptions

| API | What exists | Where | Good enough to generate from? |
| - | - | - | - |
| Admin REST | **OpenAPI 3.0.0 JSON, one file per version** (8 versions, `v20250301` to `v20270301`) | `https://s2cdn.myshopline.com/openapi/docs/prod/ec20/mcp/@shoplineos/shopline-developer-mcp/openapi-{version}.json.gz` | Yes, after normalising |
| Storefront GraphQL | **Introspection result JSON** per version (`data.__schema`; 365 types, 61 queries, 52 mutations in `v20260901`) | same folder, `storefront-{version}.json.gz` | Yes |
| Admin GraphQL | **No file found.** Only the HTML reference and an "API Explorer" on demo data (https://developer.shopline.com/graphql/admin) | — | Only through introspection of a store or the explorer (not verified), or by scraping the reference |
| Webhooks | HTML reference only, one page per topic and version | https://developer.shopline.com/docs/webhook/... | No; payloads are close to the REST resources |
| All | `llms.txt`, an index of every documentation page; every page has a "Copy MD" form | https://developer.shopline.com/llms.txt | Inventory only |

How the files were found: SHOPLINE's official MCP server (`@shoplineos/shopline-developer-mcp`,
https://developer.shopline.com/docs/apps/development-tool/shopline-developer-mcp) has a tool `get_rest_api_definition`.
Its source (https://unpkg.com/@shoplineos/shopline-developer-mcp@1.1.1/dist/index.js) reads the registry
`https://dev-mcp.myshopline.com/dev/resources.json?agent=@shoplineos/shopline-developer-mcp`, which lists the file
URL and an MD5 tag for each version. The registry has the keys `openapi`, `storefront` and `mcp`; there is no Admin
GraphQL entry (a guessed `admin-v20260901.json.gz` answers 403).

What I measured in `openapi-v20260901.json.gz`:

- `openapi: 3.0.0`, `info.version: v20260901`, `info.title` empty, no `servers`, no top-level `security`.
- 321 paths, 446 operations (195 GET, 141 POST, 58 PUT, 52 DELETE), all with an `operationId`
  (kebab-case, for example `create-a-product`), all tagged (63 tags).
- `components` holds only `securitySchemes.Authorization` (HTTP bearer). **There is no `components.schemas`**:
  every request and response schema is inline, so a generator will invent type names and will not share `Product`
  between "get" and "list".
- `Authorization` and `Content-Type` are declared as header parameters on every operation.
- `required` is rare: the create-product request marks nothing required; create-order marks `order`, `line_items`
  and `price_info`.
- Responses declare the headers `link` and `traceId`, and 401 and 429 bodies `{ "errors": string }`.
- Paths are relative to `/admin/openapi/{version}` (for example `/products/products.json`).

Reliability: the file is the data behind SHOPLINE's own tool and has the same operation count as the reference
(446 operations against 450 index pages under `admin-rest-api`), but its URL is not documented as a public
contract. Plan: download the file for each supported version into the repository, with the MD5 tag, and generate
from the stored copy.

**Official SDKs**: only Go, https://github.com/shoplineos/shopline-sdk-go (beta, hand-written, "doesn't yet
implement all resources"; OAuth, REST calls, webhooks). The pagination page shows Java code in a package
`com.shopline.client.api`, but the `shoplineos` GitHub organisation has no Java repository (13 repositories:
templates, the Go SDK, an AI suite). **No Postman collection** was found.

**Asian platform**: each reference page of https://open-api.docs.shoplineapp.com embeds an OpenAPI 3.0.0 block
(`servers: https://open.shopline.io/v1`, bearer auth), so it can be generated too; the index lists about 320
endpoints.

## 4. Endpoint inventory (`v20260901`)

REST counts are operations in the OpenAPI file, grouped by its tags. GraphQL counts are reference pages in
https://developer.shopline.com/llms.txt (queries + mutations). "—" means the domain does not exist in that API.

| Domain | Admin REST operations | Admin GraphQL (queries + mutations) |
| - | - | - |
| Products | 8 (+ 6 images, 7 files, 2 variant images, 4 size chart) | 3 + 3 (`productCreate`, `productUpdate`, `productDelete`) |
| Variants | 6 | 2 + 3 (bulk create, update, delete) |
| Collections | 15 (+ 7 collects, 7 taxonomy) | 4 + 4 |
| Inventory | 8 | 3 + 5 |
| Locations | 7 + 3 | — (only as a field) |
| Orders | 19 (+ 2 archive, 7 order edit, 3 abandoned checkouts, 2 transaction list) | **—** |
| Draft orders | 7 | — |
| Fulfillment and shipping | 32 (+ 6 fulfillment service, 5 carrier service) | — |
| Returns and refunds | 7 (refunds are inside the order tag) | — |
| Payments and transactions | 4 (+ 6 SHOPLINE Payments, 4 payments app) | — |
| Tax | 9 | — |
| Customers | 15 (+ 7 addresses, 7 groups, 3 third-party login) | 11 + 14 (includes segments, merge, tax exemptions) |
| B2B | 14 (catalogs only) | 7 + 17 (companies, contacts, locations, credit) |
| Discounts | 11 discount codes + 7 price rules + 9 flash sales + 2 | 10 + 32 (code and automatic discounts, by type) |
| Gift cards | 9 | 1 + 0 (in "member system") |
| Member system (points, store credit, membership) | — | 14 + 6 |
| Metafields | 5 definitions + 7 resource + 6 store + 6 "to be deprecated" | — |
| Metaobjects | 5 + 5 | — |
| Markets | 11 | — |
| Languages and translations | 8 (store languages) | 3 + 2 (`translationsRegister`, `translationsRemove`) |
| Sales channels and publications | 13 | 2 + 1 (+ 2 publish mutations) |
| Subscriptions (selling plans) | 8 + 7 | — |
| Online store (pages, blogs, comments, redirects, themes, assets, policies, script tags) | 4 + 6 + 7 + 10 + 6 + 5 + 2 + 6 + 6 | 2 + 3 (script tags only) |
| Store settings | 7 (+ 1 subscribe) | 3 + 0 (`shop`, staff members) |
| Webhooks | 6 | — |
| Bulk operations | 5 (+ 1 batch create) | — |
| Marketing events and automation | 10 + 1 | — |
| Storefront access tokens | 3 | — |
| **Total** | **446** | **68 + 92 = 160** |

- **Only in REST**: orders, draft orders, fulfillment, shipping, returns, payments, tax, locations, metafields,
  metaobjects, markets, webhooks, online store content, subscriptions, bulk operations.
- **Only in GraphQL**: B2B companies, member system (points, store credit, membership), customer segments,
  customer merge, automatic discounts, translation of resources, staff members.
- **In both**: products, variants, collections, inventory, customers, discount codes, script tags, publications.

Other GraphQL reference pages: 312 objects, 83 inputs, 77 enums, 14 scalars, 11 unions.
Storefront GraphQL: 62 queries and 52 mutations in the index (cart, checkout, customers, products, search,
online store, member system, messages, metaobjects).
Webhooks: 134 topic pages (section 7).

## 5. Authentication

Sources: https://developer.shopline.com/docs/apps/api-instructions-for-use/app-authorization ,
https://developer.shopline.com/docs/apps/api-instructions-for-use/rest-admin-api/overview ,
https://developer.shopline.com/docs/apps/api-instructions-for-use/generate-and-verify-signatures ,
https://developer.shopline.com/docs/apps/api-instructions-for-use/access-scope .

**App types**

| Type | Token | Lifetime |
| - | - | - |
| Public app (app store) | OAuth | 10 hours |
| Custom app (one merchant, by link) | OAuth | 10 hours |
| Private app (made in the store admin) | copied from Admin → Apps → Develop Apps → API certificate | 3 years, refreshed by hand in the admin |

**OAuth flow** (authorization code, but not standard OAuth 2.0 in its details):

1. Install: SHOPLINE calls `GET {appUrl}?appkey=&handle=&lang=&timestamp=&sign=`. Verify `sign`.
2. Redirect the merchant to
   `https://{handle}.myshopline.com/admin/oauth-web/#/oauth/authorize?appKey=&responseType=code&scope=&redirectUri=`
   (camelCase parameters, scopes separated by commas, optional `customField` in place of `state`).
3. Callback: `GET {redirectUri}?appkey=&code=&customField=&handle=&timestamp=&sign=`. The code lives 10 minutes.
4. Token: `POST https://{handle}.myshopline.com/admin/oauth/token/create`, JSON body `{"code": "..."}`, headers
   `appkey`, `timestamp` (milliseconds), `sign`.
5. Response: `{"code":200,"i18nCode":"SUCCESS","message":null,"data":{"accessToken","expireTime","scope"},"traceId"}`.
   Errors come as `code: 500` with an `i18nCode` such as `OAUTH_CODE_INVALID`.
6. Refresh: `POST https://{handle}.myshopline.com/admin/oauth/token/refresh`, **no body and no refresh token**:
   the app key, timestamp and signature are the credential. The old token stays valid for 5 minutes. Both token
   endpoints are rate limited (`REQUEST_FREQUENTLY`); the page warns not to refresh right after creating.

**Signing** (HMAC-SHA256 with the app secret, hex output):

- GET: sort the query parameters by name without `sign`, join as `k=v&k=v`, sign.
- POST: sign `body + timestamp`; send `sign` and `timestamp` as headers.
- SHOPLINE suggests rejecting requests whose timestamp is more than 10 minutes old.

**Calling the API**: `Authorization: Bearer {accessToken}` for REST and GraphQL. Data calls are not signed.

**Scopes**: `read_x` / `write_x`, about 65 (`read_products`, `write_orders`, `read_inventory`, `read_location`,
`write_draft_orders`, `read_assigned_fulfillment_orders`, `write_markets`, `write_translation`, ...), plus
`unauthenticated_*` scopes for Storefront tokens. Some need approval (`write_payment_gateways`,
`read_subscription_contracts`). An app can also set an IP allow list (`REQUEST_NOT_IN_APP_IP_WHITELIST`).

## 6. Rate limits, pagination, errors, idempotency

**Rate limits**

| API | Model | Numbers | Headers |
| - | - | - | - |
| Admin REST | Leaky bucket per app and store | 4 requests/second, burst 40; "unlimited" for enterprise stores | **None documented.** 429 with `{"errors":"Too many request"}` |
| Admin GraphQL | Cost points | Numbers "Coming soon"; 429, or 200 with `TOO_MANY_REQUESTS` / `REQUEST_LIMIT_EXCEEDED` | none |
| Storefront | Time-based leaky bucket per app and IP | 1 second of compute per second, bucket 60 seconds | none |

Sources: https://developer.shopline.com/docs/apps/api-instructions-for-use/rest-admin-api/flow-control/ ,
https://developer.shopline.com/docs/apps/api-instructions-for-use/shopline-api-rate-limit ,
https://developer.shopline.com/docs/apps/api-instructions-for-use/graph-ql-admin-api/overview .
The OpenAPI file declares only `link` and `traceId` response headers: there is no equivalent of Shopify's
`X-Shopify-Shop-Api-Call-Limit` or `Retry-After`, so the client must throttle itself. Status 434 means the limit
was exceeded by far, and 423 means the store was locked, for example for exceeding limits.

**Pagination**

- REST (https://developer.shopline.com/docs/apps/api-instructions-for-use/paging-mechanism/): cursor based.
  First page with `since_id` (default 0) and filters; later pages with `page_info` taken from the `link` response
  header (`<url>; rel="next"`, `rel="previous"`). `limit` default 50, maximum 1,000 on the general page; single
  endpoints set their own (customers in a group: 1–250). `fields` selects fields. With `page_info`, every filter
  except `limit` and `fields` is ignored. No `link` header means last page. Response size limit 8 MB.
- GraphQL: Relay connections, `first`/`after`, `last`/`before`, `reverse`, `query`; result has `edges`, `nodes`,
  `pageInfo` (https://developer.shopline.com/docs/admin-graph-ql-api/products-and-collections/queries/products).

**Errors**

- REST: HTTP status plus `{"errors": "<string>"}` (always a string in the documentation and the OpenAPI file).
  Statuses beyond the usual ones: 402 store frozen, 405 endpoint removed in this version, 412 blocked content,
  423 store locked, 433–436 security blocks, 501 endpoint not open to this store
  (https://developer.shopline.com/docs/apps/api-instructions-for-use/http-status-code).
- GraphQL: HTTP 200 with `errors[].message` and `errors[].extensions.code` (`PARAM_ILLEGAL`, `DATA_NOT_EXIST`,
  `SYSTEM_ERROR`, ...); 4xx with `{"errors": "<string>"}` for token and store problems.
- Token endpoints: envelope `{code, i18nCode, message, data, traceId}`.
- `traceId` is returned as a response header on REST calls: keep it in the SDK's exception.

**Idempotency**: no idempotency key anywhere (the word does not occur in the OpenAPI file). A retried POST can
create a duplicate. Webhooks can be deduplicated by `X-Shopline-Webhook-Id`.

## 7. Webhooks

Source: https://developer.shopline.com/docs/apps/api-instructions-for-use/webhooks/overview .

- **Subscribe**: `POST /admin/openapi/{version}/webhooks.json` with
  `{"webhook": {"topic": "products/create", "address": "https://...", "api_version": "v20260901"}}`; all three are
  required. List, count, get, update, delete exist; get, update and delete use the unusual path
  `/{id}/webhooks.json`.
- **Topics**: 134 pages. Shopify-style names (`orders/update`, `orders/edited`, `products/create`). Groups:
  orders 31 (create, update, paid, cancelled, edited, fulfilled, refunds, fulfillment orders, subscription
  contracts, draft orders), products 19 (+ catalog 5, selling plans 3, taxonomy 3; includes collections,
  inventory items and levels, gift cards), customers 12, transactions 14 (carts, checkouts, locations, returns),
  marketing 8, member system 7, sales channels 6, online store 13, app 4 (install status, plan), payments 2
  (disputes), store 4, bulk operation 1, GDPR (customer data delete, store data delete).
- **Request**: POST, JSON. Headers `X-Shopline-Topic`, `X-Shopline-Hmac-Sha256`, `X-Shopline-Shop-Domain`,
  `X-Shopline-Shop-Id`, `X-Shopline-Merchant-Id`, `X-Shopline-API-Version`, `X-Shopline-Webhook-Id` (stable over
  retries).
- **Signature**: HMAC-SHA256 of the raw body with the app secret. **Encoding is contradictory in the
  documentation**: the header example is base64 (`XWmrwMey6OsLMeiZKwP4FppHH3cmAiiJJAweH5Jo4bM=`), SHOPLINE's Go
  sample compares against hex. The SDK should accept both until tested (section 12).
- **Response and retry**: answer 200 within 5 seconds. Otherwise up to 19 retries over 48 hours (0 s, 5 s, 10 s,
  30 s, 45 s, 1 min, 2 min, 5 min, 12 min, 38 min, 1 h, 2 h, then 4 h seven times). If all fail and no other
  delivery of that topic succeeded meanwhile, **the subscription is deleted** and an email is sent. Duplicates are
  possible; delivery is "not guaranteed to be 100% reliable".

Asian platform, for contrast: the signature is in the query string (`?sign=`), computed as hex HMAC-SHA256 over
`timestamp + ":" + JSON with sorted keys` (https://shopline-developers.readme.io/docs/webhook-signature.md). A
verifier for one platform cannot be reused for the other.

## 8. Product and order model facts for the adapter

From the OpenAPI file `v20260901` and the sample in
https://developer.shopline.com/docs/apps/api-instructions-for-use/rest-admin-api/overview .

**Identifiers**: strings everywhere. Product, variant and option IDs are numeric strings too long for a `long`
(`"16070259818748421542564095"`, 26 digits); inventory item and media IDs are 19 digits; address IDs look like
`SL201UA592875161232815849`. GraphQL uses `gid://shopline/{Object}/{id}`. The unified API must use `String` IDs.

**Products, variants, options**

- Same structure as Shopify REST: `product.options[]` (`name`, `values`) and `product.variants[]` with
  `option1`...; but **up to 5 options** (`option1`–`option5`) and 500 variants, 502 media.
- Options also carry `option_values[]` with IDs, `values_colors` and `values_images` (swatches).
- Extra product fields: `subtitle`, `spu` (merchant's product code), `path`, `product_category`,
  `standard_category_id`, `combined_listing`, `media[]` (`IMAGE` or `VIDEO`; `images[]` is deprecated),
  `published_scope` fixed to `web`.
- `tags` is a comma-separated string when read (sample) and an array of strings when written.
- Variant: `inventory_tracker` (boolean) where Shopify has `inventory_management`; `required_shipping` where
  Shopify has `requires_shipping`; `weight` is a string; `inventory_item_id`, `inventory_policy`
  (`deny`/`continue`), `barcode`, `sku`, `compare_at_price` as in Shopify.
- SEO is set through metafields, not product fields.
- Create product: the OpenAPI file marks no field required (section 12).

**Money and currency**: decimal strings with two decimals (`"100.00"`); `currency` ISO 4217. Orders carry both the
plain amount in store currency and a `*_set` object with `shop_money` and `presentment_money`, as in Shopify.
Order create takes `currency` and `exchange_rate`.

**Orders**

- Create order requires `order.line_items` (maximum 100) **and `order.price_info`**
  (`total_shipping_price`, `current_extra_total_discounts`, `taxes_included`), which Shopify does not have.
  Payments are passed as `transaction_list[]` (`status` required).
- Statuses differ in spelling: `status` `open`/`canceled`; `financial_status` includes `unpaid`,
  `partially_paid`, `authorized`; `fulfillment_status` is `unshipped`/`shipped` when writing and
  `fulfilled`/`partial`/`null` when reading.
- Archive is `hidden_order` with `/orders/{id}/hide_mark.json`. Order editing is a set of
  `order_edit_*` endpoints (begin, add variant, set quantity, commit), like Shopify's GraphQL order edit.
- Fulfillment: both `orders/{id}/fulfillments` and fulfillment orders (hold, move, reschedule), plus fulfillment
  services and carrier services.
- Extra fields: `order_note`, `buyer_note`, `market_region_country_code`, `company_location_id` and `po_number`
  (B2B), member point deductions, `pos_location_id`.
- Dates are ISO 8601 with the store's offset (`2025-06-05T15:41:02+08:00`).

**Customers**: endpoints are split (`/customers.json` to create, `/customers/v2/{id}.json` to read,
`/customers/v2/search.json` to list). The model changes in `v20261201` (section 2).

**Multi-language, multi-market, multi-store**

- Markets: 11 REST endpoints (list, currency settings, publish products to a market, variant prices per market).
- Languages: 8 REST endpoints for store languages; translations of resources through GraphQL
  `translatableResources` and `translationsRegister`.
- One token is for one store (`handle`). A merchant can own several stores: webhooks carry both
  `X-Shopline-Shop-Id` and `X-Shopline-Merchant-Id`. There is no multi-store API; B2B is modelled as companies,
  company locations and catalogs.

## 9. How close to Shopify

**The same, or nearly**

- Resource and field names of products, variants, orders, customers, inventory items and levels, locations,
  price rules and discount codes, custom and smart collections, collects, metafields, script tags, draft orders.
- `{handle}.myshopline.com`, `.json` suffix, wrapped bodies (`{"product": {...}}`), `Link` header with
  `page_info`, `since_id`, `fields`, `limit`.
- Leaky bucket 40 with a refill of 4 per second, where Shopify REST has 40 with 2 per second.
- Dated versions, release candidates, 12-month support.
- GraphQL: global IDs, Relay connections, `query` search syntax, mutation names (`productCreate`,
  `productVariantsBulkCreate`, `inventoryAdjustQuantities`, `discountCodeBasicCreate`, `translationsRegister`).
- Webhook topic names and the `X-Shopline-*` headers that mirror `X-Shopify-*`.
- Storefront API with carts, checkouts and storefront access tokens.

**Only looks the same**

| Topic | Shopify | SHOPLINE |
| - | - | - |
| Path | `/admin/api/2026-10/products.json` | `/admin/openapi/v20260901/products/products.json` (resources are nested under a group; customers under `/customers/v2/`) |
| Token header | `X-Shopify-Access-Token` | `Authorization: Bearer` |
| Token life | offline tokens do not expire (unless expiring tokens are chosen) | 10 hours; refresh by signed call without a refresh token |
| OAuth | standard parameters, HMAC of the query | camelCase parameters, `sign` + `timestamp`, signed JSON POST |
| IDs | 64-bit integers in REST | strings, up to 26 digits |
| Options per product | 3 | 5 |
| Rate limit headers | `X-Shopify-Shop-Api-Call-Limit`, `Retry-After` | none |
| Error body | `errors` is a string or an object by field | `errors` is a string |
| Order create | no price block | `price_info` required |
| Main API | GraphQL (REST is legacy) | REST (GraphQL is partial and has no orders) |
| Webhook failure | subscription removed after repeated failures over days | removed after 19 retries in 48 hours |
| Webhook subscription | version comes from the app | `api_version` is a field of each subscription |
| Idempotency | supported on some GraphQL mutations | none |

Consequence for the design: a Shopify REST DTO set would be a better starting point for the SHOPLINE adapter than
the SDK's current Shopify GraphQL services, but no class can be shared, because IDs, paths, authentication and
many field names differ.

## 10. Compact table for the three-platform comparison

| | SHOPLINE (global, `v20260901`) |
| - | - |
| Authentication | OAuth authorization code; `POST /admin/oauth/token/create` with headers `appkey`, `timestamp`, `sign` (HMAC-SHA256 hex of body + timestamp); bearer token, 10 hours; refresh by signed `POST /admin/oauth/token/refresh`, no refresh token; private app token 3 years |
| Rate limits | REST: leaky bucket per app and store, 4/s, burst 40, 429, no headers. GraphQL: cost points, numbers not published. Storefront: time based per app and IP |
| Pagination | REST: cursor, `since_id` then `page_info` from the `link` header, `limit` default 50 (maximum 1,000, lower on some endpoints). GraphQL: Relay `first`/`after` |
| Error model | REST: HTTP status + `{"errors": string}` + `traceId` header. GraphQL: 200 + `errors[].extensions.code`. Token endpoints: `{code, i18nCode, message, data, traceId}` |
| Webhook signature | Header `X-Shopline-Hmac-Sha256`, HMAC-SHA256 of the raw body with the app secret; base64 or hex not settled |
| Webhook retry | 200 within 5 s; 19 retries in 48 h; then the subscription is deleted |
| Idempotency | None for API calls. Webhooks: `X-Shopline-Webhook-Id` |
| Machine-readable schema | REST: OpenAPI 3.0.0 per version (446 operations). Storefront: introspection JSON. Admin GraphQL: none published |

## 11. Open questions for the owner

1. Which SHOPLINE do the SDK's users have: `myshopline.com` stores (this report) or `shoplineapp.com` stores in
   Taiwan and Hong Kong? The second needs its own module and reverses the recommendation.
2. Is it acceptable to generate from an OpenAPI file whose URL SHOPLINE has not documented, stored in the
   repository per version? The alternative is to scrape the reference pages, which is less reliable.
3. Should the SHOPLINE module include Admin GraphQL in the first release? It adds B2B, member points and
   translations, has no published schema, and is not needed for the unified domains.
4. Is a SHOPLINE development store and app available to test the webhook signature encoding, GraphQL
   introspection and the required fields?

## 12. Not verified

1. **Nothing was called with a real token.** All behaviour is from documentation and the published files.
2. **Region split of the two platforms.** That the Asian platform serves Taiwan and Hong Kong and the global one
   serves cross-border and other markets rests on the languages of the documentation, on domain names and on
   third-party pages (agentplanners.com, litextension.com), not on a SHOPLINE statement.
3. **Stability of the OpenAPI file URLs.** They come from the registry of SHOPLINE's MCP package, not from a
   documented download page. I parsed only `openapi-v20260901` and `storefront-v20260901`.
4. **Admin GraphQL introspection.** I did not test whether a store endpoint or the API Explorer answers an
   introspection query. "No Admin GraphQL schema file" means: not in the registry, and one guessed URL gave 403.
5. **Webhook signature encoding** (base64 in the header example, hex in the Go sample).
6. **Old token validity after a private app token is refreshed**: the REST overview says 5 minutes, the GraphQL
   overview says 30 minutes.
7. **Whether `v20261201` is stable today.** The versioning page says release candidate with a stable date of
   2026-12-01; I treated `v20260901` as current.
8. **Required fields on product creation.** The OpenAPI file marks none; the API probably requires at least
   `title`. Required flags in the file are not trustworthy in general.
9. **GraphQL counts** come from the documentation index (`llms.txt`), not from a schema. The index text was cut in
   three places by the fetch tool, so a count can be off by one or two pages. REST "450 pages" against "446
   operations" is the same kind of difference.
10. **GraphQL product and customer field shapes** were not read in detail; only the operation lists and the
    `products` query arguments were.
11. **`limit` maximum of 1,000** is from the general pagination page; I checked one endpoint with a lower limit
    (1–250) and did not check the others.
12. **Asian platform facts** (about 320 endpoints, `page`/`per_page` pagination, rate limit numbers given only on
    request, Node SDK https://github.com/shoplineapp/shopline-sdk-node) were read from the index and two pages,
    not studied.
13. **No Postman collection and no official Java SDK**: absence after a search of the documentation index and the
    `shoplineos` GitHub organisation, not a proof.
14. **Shopify comparison values** (40/2 bucket, three options, header names) are from memory and from this
    repository's documents, not looked up again today.
