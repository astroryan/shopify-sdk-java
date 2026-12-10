# 13 — Research: the API surface of the Asian SHOPLINE platform (shoplineapp.com)

Research only, done on 2026-12-09 for branch `feature/multi-commerce-sdk`. No code was changed and nothing was
called against a real store: every fact comes from the public pages named next to it. Section 13 lists what is
not verified. The structure follows `claudedocs/11-research-shopline.md` (the global platform) so the two can be
compared. "Global" below means the platform of that report (`myshopline.com`, developer.shopline.com).

## 0. Recommendation for this platform's native layer

1. **Generate it, but from a file we assemble ourselves.** SHOPLINE publishes no single OpenAPI file. Each of the
   334 reference pages embeds a self-contained OpenAPI 3.0.0 fragment (one path, with named component schemas such
   as `Product`, `Order`, `Money`, `Translatable`). A script must crawl the index, merge the fragments and store
   the merged file in the repository.
2. **The merged file needs fixing before generation**: no `operationId` anywhere (derive from method + path),
   `required` is sparse and sometimes malformed, error schemas contradict their own examples.
3. **One REST API, one host, no versions**: `https://open.shopline.io/v1`, 319 operations. Pin nothing; instead
   record the documentation build (`2.353.5` today) and re-crawl on a schedule, because breaking changes arrive by
   dated notice, not by version.
4. **Hand-write**: three token types (staff token, OAuth with refresh, app installation token by webhook), the
   mandatory `User-Agent` header, a 20 requests/second throttle (no headers), `previous_id` cursor paging (the
   `page` parameter is removed on 2027-04-01), webhook verification handshake and signature.
5. **Share nothing with the global SHOPLINE module** except the brand name (section 9).
6. Treat the Storefront API (15 operations, carts only) as out of scope for the first release.

## 1. Which SHOPLINE, and where its documentation is

| What | Location | Source |
| - | - | - |
| API reference and guides ("shopline open-api") | https://open-api.docs.shoplineapp.com (ReadMe site; index at `/llms.txt`; every page has a `.md` form) | https://open-api.docs.shoplineapp.com/llms.txt |
| App developer guides ("Developer Center Documentation") | https://shopline-developers.readme.io (index at `/llms.txt`) | https://shopline-developers.readme.io/llms.txt |
| Developer Center (apps, OAuth server) | https://developers.shoplineapp.com | https://shopline-developers.readme.io/docs/authorization-server-uri-params.md |
| App store | https://apps.shopline.hk | https://apps.shopline.hk/en/apps/openapi |
| API host | `https://open.shopline.io/v1` (the old host `open.shoplineapp.com` was switched off on 2024-07-31) | https://open-api.docs.shoplineapp.com/docs/openapi-request-example.md , https://open-api.docs.shoplineapp.com/docs/coming-soon.md |
| Store address | `https://{handle}.shoplineapp.com` | https://shopline-developers.readme.io/docs/customer-access-token-exchange.md |
| Status page | https://status.shoplineapp.com | https://open-api.docs.shoplineapp.com/docs/coming-soon.md |
| GitHub organisation | https://github.com/shoplineapp (61 repositories) | https://github.com/orgs/shoplineapp/repositories?q=sdk+OR+openapi+OR+open-api |

So the believed location is correct: the reference is at open-api.docs.shoplineapp.com, and the "developer centre
for apps" is two things, the product at developers.shoplineapp.com and its guides at shopline-developers.readme.io.

**Which merchants.** The documents themselves point to Taiwan, Hong Kong and Southeast Asia: Traditional Chinese
first; translation locales `zh-hant`, `zh-cn`, `en`, `ms`, `vi`, `th`, `id`, `ja`, `de`, `fr`; Taiwanese
convenience-store and courier logistics (7-11, FamilyMart, T-cat, HCT) and Taiwanese e-invoice fields in the order
model; Southeast Asian cash-on-delivery carriers (NinjaVan, Kerry TH, GHTK, Pos Laju, Janio) and order sources
`shopee`, `lazada`, `zalo`, `line` (the `Order` schema in
https://open-api.docs.shoplineapp.com/reference/post_orders-1.md). I found no SHOPLINE page that states which
countries each platform serves (section 13).

### What the earlier report (11) said about this platform

| Statement in report 11 | Verdict |
| - | - |
| Documentation at open-api.docs.shoplineapp.com and shopline-developers.readme.io; partner site developers.shoplineapp.com; app store apps.shopline.hk | **Right** |
| Base URL `https://open.shopline.io/v1`, one host for all merchants, bearer token | **Right** |
| "REST only" | **Mostly right.** There is no GraphQL. But there is a second REST API, the Storefront API at `https://{handle}.shoplineapp.com/storefront-api/v1` (section 2) |
| "One rolling version (the reference says `2.353.5`)" | **Right in effect, wrong label.** `2.353.5` is the build number of the documentation (`info.version` in every fragment and the site's `readme-version`). The API itself has only `/v1` and no version policy |
| Token: merchant-made staff token (can be set never to expire), or OAuth through the Developer Center | **Right, incomplete.** A third kind exists: the app installation token, pushed to the app by webhook and practically non-expiring (section 5) |
| "The Asian Open API first needs SHOPLINE to enable API Auth for each merchant" (used as a reason to prefer the global platform) | **Wrong for apps.** That applies only to staff tokens. Apps made in the Developer Center do not need it (https://open-api.docs.shoplineapp.com/docs/getting-started) |
| "Each reference page embeds an OpenAPI 3.0.0 block, so it can be generated too; about 320 endpoints" | **Right**: 319 Open API + 15 Storefront operations |
| "`page`/`per_page` pagination" | **Right today, wrong from 2027-04-01**, when `page` is removed for the large lists in favour of `previous_id` (section 6) |
| "Rate limit numbers given only on request" | **Half right.** The Open API page states 20 requests/second. Only the limit of app tokens is "on request" |
| Webhook signature in the query string (`?sign=`), hex HMAC-SHA256 over `timestamp + ":" + JSON with sorted keys` | **Right**, and only for subscriptions made with an app token (section 7) |
| "Node SDK https://github.com/shoplineapp/shopline-sdk-node" | **Right that it exists, useless as a schema source**: it covers OAuth and three endpoints, last commit 2023-10-17 |
| "Its own model (addon products, gifts, membership tiers, store credits, live streaming)" | **Right** |

## 2. APIs offered to apps

| API | Base URL | Authentication | Versioned | Size |
| - | - | - | - | - |
| Open API (admin REST) | `https://open.shopline.io/v1` | `Authorization: Bearer` + `User-Agent` | no (`/v1` only) | 319 operations |
| Storefront API (REST) | `https://{handle}.shoplineapp.com/storefront-api/v1` | `X-Storefront-Token`, and `X-Customer-Token` for a logged-in customer | `v1`; responses carry `x-shopline-api-version` | 7 storefront operations (carts 5, product promotions 1, coupon centre 1) + 8 token and OAuth-application operations that are called on the Open API |
| Webhooks | pushed to the app | signature in the query string | `webhook_version`, default `v0` | 48 to 61 topics (section 7) |
| Customer OAuth (for the Storefront API) | `https://{handle}.shoplineapp.com/oauth/authorize`, `/oauth/token`, `/oauth/revoke` | client id and secret of a storefront OAuth application | no | — |
| Multipass, third-party customer OAuth, App Bridge, storefront app extension, storefront SDK, app proxy, app widgets, layout engine | various | — | — | extension points, not data APIs |

- **No GraphQL API exists**: neither index contains the word.
- Storefront API purpose: "enabling different storefront resources (i.e. cart resources now and many more coming)"
  for headless shops; the documentation says to "prepare for future changes, such as application scopes and API
  versioning".

Sources: https://open-api.docs.shoplineapp.com/llms.txt ,
https://open-api.docs.shoplineapp.com/reference/post_carts-exchange.md ,
https://shopline-developers.readme.io/docs/introduction_storefront_api.md ,
https://shopline-developers.readme.io/llms.txt .

**Versioning and lifetime**

- The Open API has one version, `v1`, in the path. There is no version header, no dated version, no stated
  lifetime.
- Changes are announced on one page, "[Notice] API / Webhook Breaking Changes"
  (https://open-api.docs.shoplineapp.com/docs/coming-soon.md), each with an announce date and a target release
  date, and take effect for every caller on that date. Observed notice periods in 2025 and 2026: 0 days
  (2026-01-22), about 3 weeks (2026-05-08 → 2026-05-27), 2 months (2026-08-06 → 2026-10-01, and 2026-10-30 →
  2027-01-01), 4 months (2026-03-02 → 2026-07-02), 9 months (2026-07-03 → 2027-04-01). Target dates "may be
  adjusted without further notice".
- Additive changes are in a changelog whose last entry is "Release 2.279.0" of 2025-03-19, while the reference
  is at build `2.353.5`: the changelog is not maintained (https://open-api.docs.shoplineapp.com/changelog).
- **Current version today**: API `v1`; documentation build `2.353.5` (reference pages updated 2026-05-27 and
  2026-07-09, the breaking-change page 2026-11-02).
- **Open breaking changes the SDK must already respect**: 2027-01-01 parameter changes on store credits, Update
  Product and Create Gifts; 2027-04-01 removal of `page` (section 6).

## 3. Machine-readable descriptions

| What | Exists? | Where | Good enough to generate from? |
| - | - | - | - |
| One complete OpenAPI or Swagger file | **Not found** | `https://open-api.docs.shoplineapp.com/openapi` answers 404 | — |
| OpenAPI 3.0.0 fragment per endpoint | **Yes, 334** | `https://open-api.docs.shoplineapp.com/reference/{slug}.md`, in a `json` code block under "OpenAPI definition" | Yes, after merging and fixing |
| Index of all pages | Yes | https://open-api.docs.shoplineapp.com/llms.txt | Inventory and crawl list |
| Postman collection | Not found | — | — |
| Official SDK | Node only, https://github.com/shoplineapp/shopline-sdk-node | OAuth middleware and three calls (`getMerchant`, `getStaff`, `getStaffPermission`); last commit 2023-10-17 | No |
| Third-party SDK | https://github.com/hsojo/shopline-sdk-python ("From https://open-api.docs.shoplineapp.com", version 0.4.0, last commit 2026-12-04) | Built from the same pages | Shows the approach works; not a source |
| Webhook payloads | Examples only, in two long pages | section 7 | No schema; resources match the REST schemas |

**What a fragment looks like** (measured on 8 pages: `get_orders-1`, `post_orders-1`, `post_products-1`,
`get_products-id-1`, `get_products-search-1`, `get_token-info-1`, `post_webhooks`, `get_user-coupons-list`, plus
the Storefront page `post_carts-exchange`):

- `openapi: 3.0.0`, `info.title: SHOPLINE Open API`, `info.version: 2.353.5`,
  `servers: [https://open.shopline.io/v1]`, `security: bearerAuth` (HTTP bearer, format JWT).
- Exactly one path and method, with its tag.
- `components.schemas` holds the **named** schemas the operation uses (for Create Order: `Order`, `OrderItem`,
  `OrderPayment`, `OrderDelivery`, `OrderDeliveryAddress`, `OrderInvoice`, `Money`, `Translatable`, `Media`,
  `Product`, ... 20 in all). This is better than the global platform's file, which has no named schemas.
- Storefront fragments name a different server and two API-key schemes (`X-Storefront-Token`,
  `X-Customer-Token`).

**Defects that a normalising step must handle**

- **No `operationId`** in any of the 8. Names must be derived from method and path
  (`GET /orders/{id}` → `getOrder`) or from the page slug (`get_orders-id-1`).
- `required` is rare and sometimes malformed: Create Product declares `required: [product.price,
  product.title_translations]` (dotted names at the wrong level); Create Order marks six fields inside `order`.
- Types and examples disagree (`boolean` fields with the example string `'false'`); enums are written as one
  string (`['fixed_amount discount_percentage discount_amount']`).
- Error schemas contradict their examples (section 6). 401, 403 and 429 are not declared.
- List responses are often inline (`GET /orders` has no named response schema).
- Whether the same schema name (`Product`, `Money`) is identical in every fragment is not checked; the merge
  must compare and fail on conflict.
- The reference is not the whole API: the guides describe calls that have no reference page (Get Agents, Get and
  Update Order Delivery, Metafield Definitions, Purchase Order detail), and the scope list names resources absent
  from both (`pages`, `themes`, `pos/*`, `analytics/*`).

**Best source for generation and its reliability.** The fragments, merged by our own script: read `llms.txt`,
fetch each `/reference/*.md`, take the JSON block, union `paths` and `components`, add operation IDs, store the
result with the build number. Reliability: **medium**. The fragments are what SHOPLINE's own reference renders,
so paths, parameters and field names are trustworthy; requiredness, error bodies and some types are not, and the
set can change at any deployment without a version. Mitigation: generate lenient models (every field optional,
unknown fields kept), keep a hand-written overlay file for corrections, and diff the merged file on every
re-crawl. Asking SHOPLINE's partner team for the source file is worth one message (open question 2).

## 4. Endpoint inventory

Counts are reference pages in https://open-api.docs.shoplineapp.com/llms.txt , grouped by the tag of the index.
Open API total: **319** (GET 134, POST 70, PUT 66, DELETE 37, PATCH 12). Storefront section: **15**.

| Domain | Tags (operations) | Total |
| - | - | - |
| Catalog | Products 25, Categories 7, Addon Products 9, Gifts 8, Medias 3, Staged Uploads 1, Product Review Comments 8, Product Subscriptions 4, Flash Price Campaigns 5, Channels (channel prices) 5, Warehouses (stock per warehouse) 3 | 78 |
| Orders | Orders 19, Return Orders 6, Payments (methods) 2, Delivery Options 5, Conversations 5, Carts 5, Purchase Orders 6, Inventory Transfers 1, Sales (live streaming) 7 | 56 |
| Customers | Customers 15, Customer Groups 4 + children 2, Custom Fields 1, Membership Tiers 2, Member Points 1, Member Point Rules 1, Store Credits 2, User Coupons 5, Wish List Items 3, Multipass 5 | 41 |
| Marketing | Promotions 8, Affiliate Campaigns 9 | 17 |
| Metafields | App metafields: merchant 8, product 8, order 7, customer 8, order item 4, cart item 4. Metafields: merchant 8, product 8, order 9, customer 8, order item 4, cart item 4 | 80 |
| Store | Merchants 3, Settings 22, Staffs 3, Taxes 1, Tokens 1, Webhooks 5, Bulk Operations 2, Blog Categories 5, Blog Posts 5 | 47 |
| **Open API total** | | **319** |
| Storefront API | Carts 5, Products 1, Promotions 1, Storefront OAuth Applications 4, Storefront Tokens 4 | 15 |

**The unified domains, and where they are in this API**

| Unified domain | Where | Operations |
| - | - | - |
| Products | `Products` | 25: list, get, 2 searches, create, update, delete, bulk delete, tags 2, labels 1, images 2, publish 2, price 1, and the variant and inventory calls below |
| Variants | inside `Products` (`/products/{id}/variations`) | 5 of the 25: create, update, delete, variation price, variation quantity. **No list or get of a single variation** |
| Inventory | inside `Products` + `Warehouses` | 5 of the 25 (quantity, variation quantity, quantity by SKU, bulk stock update, locked count) + 3 (warehouses, product stocks get and update); gifts and addon products have their own 4 + 4 |
| Orders | `Orders` | 19: list, get, search, create, update, split, cancel, 3 status updates, tags 2, action logs, transactions, archived report, invoice request, and the shipping calls below |
| Fulfillment | **no fulfillment resource.** Inside `Orders` + `Delivery Options` | 4 of the 19 (delivery status, labels, execute shipment, bulk execute shipment) + 5 delivery options |
| Customers | `Customers` | 15 |
| Webhooks | `Webhooks` | 5 (list, create, get, update, delete) |

Only in this platform, with no counterpart in Shopify or the global platform's unified domains: addon products,
gifts, store credits, member points and tiers, user coupons, affiliate campaigns, live-stream sales, conversations
(shop and order messages), product review comments, purchase orders, Taiwanese invoices, convenience-store
shipment execution.

## 5. Authentication

**Calling the API**: `Authorization: Bearer {token}` and a **`User-Agent` header, described as mandatory** ("a
must-have Shopline OpenAPI header value", to be set to the caller's handle code). Times are UTC. Some writes are
`multipart/form-data` (Update Product Quantity). Source:
https://open-api.docs.shoplineapp.com/docs/openapi-request-example.md .

**Three kinds of token, all used the same way**

| Kind | How obtained | Lifetime | Refresh |
| - | - | - | - |
| Staff token (merchant access token) | Merchant asks SHOPLINE to enable "API Auth", then Admin → Settings → Staff Settings → a staff → API Auth: tick the APIs, optional "Expired At", Generate | Until "Expired At"; **never expires if left empty** | None. An expired token is deleted and regenerated by hand; its IP allow list (up to 20 entries per token, since 2024-01-10) is lost |
| App OAuth token | Authorization code flow below | `expires_in: 15778476` seconds (about 6 months) | Yes, with `refresh_token` |
| App installation token | Turn on "App Installation Token" in the app's API Keys; SHOPLINE sends the token in the webhook `access_token/app_installation_token_create` when a merchant installs, and `..._revoke` on removal | `expires_in: 9999999999` (`expires_at` in the year 2340) | Not needed |

Sources: https://open-api.docs.shoplineapp.com/docs/getting-started ,
https://shopline-developers.readme.io/docs/api-keys.md ,
https://shopline-developers.readme.io/docs/app-installation-token.md .

**App OAuth flow** (standard OAuth 2.0 authorization code; RFC 6749 is the stated basis)

1. Authorize: `GET https://developers.shoplineapp.com/oauth/authorize?client_id=&response_type=code&redirect_uri=&scope=`
   with scopes separated by **spaces**; optional `merchant_id` (a merchant ID or a handle). Without it the user
   picks a store. `redirect_uri` must be on the app's allow list and must not carry query parameters. No `state`
   parameter is documented.
2. Callback: `{redirect_uri}?code=...`. The code is valid 600 seconds.
3. Token: `POST https://developers.shoplineapp.com/oauth/token`, JSON body `{code, grant_type:
   "authorization_code", client_id, client_secret, redirect_uri}`.
4. Response: `{access_token, token_type: "Bearer", expires_in: 15778476, refresh_token, scope: "products orders",
   created_at, resource_owner_id}`. `resource_owner_id` is the merchant ID.
5. Refresh: `POST https://developers.shoplineapp.com/oauth/token?grant_type=refresh_token&client_id=&client_secret=&refresh_token=&redirect_uri=`.
   Every response brings a new pair. **The refresh token expires within one day after its access token expires**,
   so refresh before expiry. Revocation (uninstall) also kills the refresh token.
6. Errors of the authorize endpoint: HTTP 401 with the usual codes (`invalid_request`, `invalid_redirect_uri`,
   `invalid_client`, `invalid_scope`, `invalid_grant`, ...). The token endpoint answers `{error,
   error_description}` (shown for the customer flow).

Sources: https://shopline-developers.readme.io/docs/authorization-server-uri-params.md ,
https://shopline-developers.readme.io/docs/select-merchant-in-the-authorization-page.md ,
https://shopline-developers.readme.io/docs/after-user-has-authorized.md ,
https://shopline-developers.readme.io/docs/refresh-token.md ,
https://shopline-developers.readme.io/docs/oauth-error-code.md .

**Scopes**: one per resource, with no read/write split: `products`, `orders`, `customers`, `categories`,
`webhooks`, `metafields`, `user_credits`, `storefront_tokens`, ... 80 in the published list "as of 2025", plus
`openid`. Finer rights ("Orders Show", "Order Index", "Order Search") are ticked in the Developer Center's App
Scopes page, not requested in the URL. New scopes need the merchant to authorize again. Sources:
https://shopline-developers.readme.io/docs/list-of-scopes.md ,
https://shopline-developers.readme.io/docs/app-scopes.md ,
https://shopline-developers.readme.io/docs/ask-merchant-to-reauthorize-your-apps.md .

**How a store is identified**

- **By the token alone.** The URL has no store part. App tokens are JWTs (HS256) whose payload holds
  `merchant_id` and `application_id`.
- `GET /token/info` returns `staff {_id, email, locale_code, merchant_ids[], name}` and `merchant {_id, email,
  handle, name}`; `GET /merchants` lists the token's merchants.
- A merchant ID is a 24-character hexadecimal string (`5e840cae77cb07003243f7c7`); the handle is the subdomain
  of `{handle}.shoplineapp.com`. One staff account can belong to several merchants.
- Source: https://open-api.docs.shoplineapp.com/reference/get_token-info-1.md .

**Storefront API tokens**: a storefront token from `POST /storefront_tokens` (scope `storefront_tokens`, does
not expire), and a customer token from the shop's own `/oauth/token` (`expires_in: 15778476`, with refresh
token). Source: https://shopline-developers.readme.io/docs/introduction_storefront_api.md ,
https://shopline-developers.readme.io/docs/customer-access-token-exchange.md .

## 6. Rate limits, pagination, errors, idempotency

**Rate limits**

| Caller | Model | Numbers | Headers |
| - | - | - | - |
| Open API (stated generally) | Fixed window: "additional requests will be temporarily blocked until the next time window starts" | **20 requests per second** (since 2023-10-26) | **None documented.** HTTP 429 with `{"error": "Rate limit exceeded for attempts to access Open API. please try again later", "code": "RateLimitExceeded"}` |
| App token | "Default rate limit", "refills continuously every second" | Not published: "reach out to your designated contact point" | none |
| Some endpoints (live streaming) | own limits | per endpoint page | none |

- What the 20 is counted per (token, merchant or IP) is not stated.
- SHOPLINE's advice: back off exponentially, stop after a fixed number of retries (three is named).
- Sources: https://open-api.docs.shoplineapp.com/docs/openapi-request-example.md ,
  https://open-api.docs.shoplineapp.com/docs/coming-soon.md (entry of 2023-10-26),
  https://shopline-developers.readme.io/docs/api-keys.md .

**Pagination**

- Today: `page` (from 1) and `per_page` (default 24). The response carries
  `pagination {current_page, per_page, total_pages, total_count}` and the rows in `items`.
- **From 2027-04-01** for Get Orders, Search Orders, Get Customers, Get Return Orders, Get Product Subscriptions
  and Get Affiliate Campaigns: `page` stops working and `total_count` and `total_pages` disappear. Use the
  existing `previous_id` (the ID of the last row of the previous page; omit it for the first page); the list is
  finished when fewer than `per_page` rows come back. Get User Coupons is replaced by `GET /user_coupons/list`
  with `next_cursor_id`. On Search Products `previous_id` is "in beta, open to some stores only".
- **No maximum `per_page` is documented.** The only hint: "if there are many products, it is suggested to set
  per_page to 50".
- Sort: `sort_by=asc|desc` on creation time; searches add `sort_type`.
- Filters: `created_after`, `created_before`, `updated_after`, `updated_before` (UTC), and on search endpoints an
  operator syntax in the value (`created_at=lt:{timestamp}`, `id=in:a,b`, "equal, not equal and multiple").
- Field selection: `fields[]`, `excludes[]`, `include_fields[]` (some fields, such as `metafields`, are returned
  only when asked for).
- Sources: https://open-api.docs.shoplineapp.com/docs/pagination.md ,
  https://open-api.docs.shoplineapp.com/docs/coming-soon.md (entry of 2026-07-03),
  https://open-api.docs.shoplineapp.com/reference/get_orders-1.md ,
  https://open-api.docs.shoplineapp.com/reference/get_products-search-1.md ,
  https://open-api.docs.shoplineapp.com/reference/get_user-coupons-list.md .

**Error format**: HTTP status plus a JSON object, **in at least four shapes**:

| Where seen | Shape |
| - | - |
| Schema `ServerError`, `NotFoundError` | `{"message": "...", "code": "NOT_FOUND", "extras": {}}` |
| Example of the same 404 | `{"error": "Not found.", "code": "NotFoundError", "caused_by": null}` |
| 422 on Create Order | `{"error": "Order total error.", "code": "UnprocessableEntityError"}`; the schema also allows `message` and `extras` |
| 400 on Create Product | `{"error": [ ... ]}` (an array) |
| 429 | `{"error": "...", "code": "RateLimitExceeded"}` |

- Codes mix two styles (`NOT_FOUND` and `NotFoundError`, `UNKNOWN` and `UnknownError`).
- One 422 can join several messages in one string ("Product(...) not found., Order subtotal error., Order total
  error.").
- The SDK's error type must read `error` (string or array) and `message`, keep `code` as a string, and not map
  codes to an enum.
- Bodies for 401 and 403 are not in the pages I read.
- Sources: the `responses` of https://open-api.docs.shoplineapp.com/reference/post_orders-1.md ,
  `.../post_products-1.md` , `.../get_products-id-1.md` .

**Idempotency**: no idempotency key or header exists. A retried `POST /orders` can create a second order.
What exists instead: `client_reference_id` on staged uploads and bulk media creation (unique inside one request,
for matching results); Cancel Product Subscription is documented as idempotent; orders carry `ref_order_id` "for
third party custom order id". Webhooks are at-least-once and are deduplicated by `trace_id`
(https://open-api.docs.shoplineapp.com/docs/implementation-best-practices.md).

## 7. Webhooks

There are **two webhook systems** with the same payload envelope.

| | Merchant webhook | App webhook |
| - | - | - |
| Created by | `POST /webhooks` on the Open API (any token with the webhook permission) | The Developer Center screen (App → Deploy & Release → Webhook), separately for the development and the release version. **No API** |
| Topics | 48 on the topic page; the `topics` enum of Create Webhook lists 57 | 61 on the topic page |
| Customer topics are called | `user/create`, `user/update`, ... | `customer/create`, `customer/update`, ... (renamed in 2024) |
| Signature | **Only if the subscription was made with an app token** | Yes |
| Response time allowed | 15 seconds | 3 seconds |
| Retry | "resend up to 3 times", then the endpoint may be blocked | Not stated; failed events can be resent by hand from the webhook log (kept 14 days) |
| Circuit breaker | yes | yes: more than 1,200 errors per app per minute for 5 minutes; resumed by hand ("Resume Now") |

**Creating a merchant subscription**

- `POST https://open.shopline.io/v1/webhooks` with `{"address": "https://...", "topics": ["order/create"]}`;
  optional `webhook_version` (default `v0`). One subscription holds many topics.
- Response: `{id, format: "json", address, status: "active"|"removed", merchant_id, created_at, updated_at,
  topics, webhook_version}`. List, get, update and delete exist.
- **Ownership check at creation**: SHOPLINE posts `{"topic": "webhook/verification"}` to the address, which must
  answer in plain text with base64 of the **application ID** (app token) or of the **merchant ID** (other
  tokens). Otherwise the create call fails with 422.
- Since 2026-07-02 the address must be HTTPS on port 443.

**Topics** (merchant list): category 3; customer 12 (`user/create`, `update`, `remove`, `sign_in`,
`mobile_sign_in`, `mobile_sign_up`, `membership_tier_update`, `user_coupon/create`, `user_credit/create`,
`member_point/create`, `customer_group/update`, `remove`); order 24 (`order/create`, `update`, `pending`,
`confirm`, `complete`, `cancel`, `remove`, three notify topics, `order_payment/update`, `complete`, `refund`,
`order_delivery/update`, `status_update`, `return_order/create`, `complete`, `cancel`, `pos_return_order/*`,
`invoice/*`); product 5 (`product/create`, `update`, `remove`, `inventory_update`, `stock/update`); warehouse 1;
other 3 (`merchant/update`, `promotion/redeem`, `comment/payment_slip_upload`). App webhooks add
`application/install`, `uninstall`, `access_token/*`, `application_subscription/*`, `subscription_record/*`,
`metafields/*`, `app_metafields/*`, `metafield_definitions/*`, `bulk_operation/status_update`,
`flash_price_campaign/*`, `persistent_cart/abandoned_cart`, `tag/*`, `product_review_comment/create`.

**Payload envelope**: `{"event": "Order", "merchant_id": "...", "resource": { ... }, "topic": "order/create",
"trace_id": "<uuid>", "ts": "1683038404039389949"}`. `ts` is a string in nanoseconds; app webhooks add
`is_devstore`. `resource` is the REST resource.

**Signature**

- Location: the **query string** of the delivery URL, `https://your-endpoint/?sign={signature}`. Not a header.
- Algorithm: HMAC-SHA256, key = the app secret, output hexadecimal.
- Signed text: `timestamp + ":" + JSON.stringify(payload with keys sorted alphabetically at every level)`, where
  `timestamp` is the request header `x-shopline-developer-event-timestamp`.
- **This is not a hash of the raw body.** The receiver must parse, sort and serialise again exactly as
  JavaScript does. The documentation warns about Java and Go by name: a number parsed as `10.0` instead of `10`,
  or `<`, `>`, `&` escaped as `<`, breaks the signature. A Java verifier must keep number text as received
  and control escaping.
- Test vector from the documentation: secret
  `b5138dd0a7c04f674260e1d3b3a762347421396fc5fc1bee55a2c2653c4207bd`, timestamp `1618994178`, the
  `application/uninstall` payload shown there, result
  `ae8b68f6a26d8f95290c761d10dbce01c775fd4d734e942e643aee20c86ebf4b`.
- A merchant webhook created with a staff token has no signature at all: the receiver can only keep its URL
  secret.

**Delivery**: at least once, not ordered (compare `ts` or `updated_at`), not guaranteed; SHOPLINE recommends a
reconciliation job with `updated_after`.

Sources: https://open-api.docs.shoplineapp.com/docs/create-webhook.md ,
https://open-api.docs.shoplineapp.com/reference/post_webhooks.md ,
https://open-api.docs.shoplineapp.com/docs/webhook-verification.md ,
https://open-api.docs.shoplineapp.com/docs/webhook-topic-and-payload-examples.md ,
https://open-api.docs.shoplineapp.com/docs/implementation-best-practices.md ,
https://shopline-developers.readme.io/docs/webhook.md ,
https://shopline-developers.readme.io/docs/2-webhook-topic-and-payload-examples.md ,
https://shopline-developers.readme.io/docs/webhook-signature.md ,
https://shopline-developers.readme.io/docs/circuit-breaker.md ,
https://shopline-developers.readme.io/docs/4-webhook-log.md ,
https://open-api.docs.shoplineapp.com/docs/coming-soon.md (entry of 2026-03-02).

## 8. Product and order model facts for the adapter

From the schemas in https://open-api.docs.shoplineapp.com/reference/get_products-id-1.md ,
`.../post_products-1.md` , `.../post_orders-1.md` , `.../get_orders-1.md` , and the pages
https://open-api.docs.shoplineapp.com/docs/money.md and `.../docs/translation.md` .

**Identifiers**: 24-character hexadecimal strings (`5d3594c276e7ec003b7021c0`) for products, variations,
orders, customers, merchants, warehouses. Orders also have `order_number` (`2019052707260498`),
`system_order_number` and `merchant_order_number`. The unified API must use `String` IDs.

**Text is always a translation object.** There is no plain `title`. A `Translatable` is an object with the keys
`en`, `zh-hant`, `zh-cn`, `vi`, `ms`, `ja`, `th`, `id`, `de`, `fr`, each a string. Product fields:
`title_translations`, `summary_translations`, `description_translations` (100,000 characters per locale),
`seo_title_translations`, `seo_description_translations`, `preorder_note_translations`. `TranslatableArray` is
the same with an array of strings per locale. The adapter needs a rule for "the" title (the store's default
language, read from the merchant) and must write at least one locale.

**Money**

- Read: an object `{cents, currency_symbol, currency_iso, label, dollars}`, for example `{"cents": 1160,
  "currency_iso": "HKD", "label": "HK$11.60", "dollars": 11.60}`.
- **Trap**: for currencies without decimals (TWD, JPY) `cents` equals `dollars` (`cents: 30`, `dollars: 30.0`),
  it is not multiplied by 100. Convert with the currency's exponent, or use `dollars`.
- Write: a plain number (`"price": 999.9`, `"subtotal": 3699`), no currency. Maximum price 99999999900 cents.
- An order has one `currency_iso`; there is no shop and presentment pair.

**Products, variations, options**

- Options: `variant_options[]` = `{id, name_translations, type, media, index}`, `type` one of `color`, `size`,
  `custom_1`, `custom_2`, `custom_3`. **At most 3 types per product.** The names of custom types are set with
  `variant_custom_type_translations`; `field_titles[]` carries the titles when read.
- Variations: `variations[]` = `{id, sku, price, price_sale, member_price, retail_price, cost, quantity,
  total_orderable_quantity, unlimited_quantity, preorder_limit, media, weight, barcode, barcode_type, gtin, mpn,
  location_id, variant_option_ids[], fields_translations}`. A variation points to its option values by
  `variant_option_ids`; `fields_translations` holds the value names per locale.
- **A product without options has no variation.** Price, SKU and quantity are then on the product itself. In
  Shopify every product has at least one variant, so the adapter must make a synthetic default variant.
- `same_price`: when true the variations take the product's price. `all_variations` on create asks SHOPLINE to
  build every combination.
- Several prices per item: `price`, `price_sale`, `member_price`, `retail_price` (POS), `cost`, price tiers per
  membership tier, flash price sets, channel prices.
- Status: `status` = `active`, `draft`, `hidden`, `removed`; a separate `retail_status` for POS.
- Stock: `quantity`, `unlimited_quantity`, `out_of_stock_orderable`, `locked_inventory_count`; per warehouse
  through `/products/{id}/stocks`. **There is no inventory item or inventory level resource.**
- Images: URLs in `images[]` and `detail_images[]` when writing, `medias[]` and `detail_medias[]` (max 20) when
  reading.
- `tags`: a comma-separated string when writing, an array when reading. Each tag has 3 to 40 characters.
- `weight` in kilograms. Categories by `category_ids[]` (a product has no collection objects).
- **Addon products and gifts are separate resources** with their own endpoints and IDs, and appear in orders as
  `item_type` `AddonProduct` and `Gift`.
- **Required on create** (`POST /products`): `product.price` and `product.title_translations`. Shopify requires
  only a title.

**Orders**

- Three independent statuses, each changed by its own PATCH endpoint:

  | Field | Values |
  | - | - |
  | `status` | `temp`, `pending`, `confirmed`, `completed`, `cancelled`, `removed` (POS orders: `confirmed`, `completed`, `cancelled`) |
  | `order_payment.status` | `pending`, `failed`, `expired`, `completed`, `refunding`, `refunded` |
  | `order_delivery.status` | `pending`, `shipping`, `shipped`, `arrived`, `collected`, `returned`, `returning` |
  | `order_delivery.delivery_status` (carrier) | 13 values, among them `request_submitted`, `request_accepted`, `store_closed`, `expired`, `failed` |

- No partial states (`partially_paid`, `partially_fulfilled`, `partially_refunded`): an order has one payment
  and one delivery. There is no fulfillment object and no refund object; returns are `return_orders`, shipping
  is "execute shipment" for a fixed list of carriers.
- Lines: `subtotal_items[]` with `item_type` (`Product`, `AddonProduct`, `Gift`, `CustomProduct`), `item_id`,
  `item_variation_key` (`item_variation_id` is to be deprecated), `sku`, `quantity`, `item_price`, `total`,
  `title_translations`, `fields_translations`; discounts in `promotion_items[]` and `custom_discount_items`.
- Totals: `subtotal`, `order_discount`, `user_credit`, `order_points_to_cash`, `total_tax_fee`, `total` (all
  Money); `order_payment.payment_fee`, `order_delivery.total`.
- Customer on the order: `customer_id`, `customer_name`, `customer_email`, `customer_phone`,
  `customer_phone_country_code`, `is_guest_checkout`. Address: `delivery_address` with `recipient_name`,
  `recipient_phone`, `address_1`, `address_2`, `city`, `district`, `state`, `postcode`, `country_code`, and
  `layer1` to `layer3` and `logistic_codes` for Asian address trees and pickup stores.
- Other: `invoice` and `invoices[]` (Taiwanese e-invoice: `tax_id`, `carrier_type`, `invoice_number`),
  `parent_order_id` and `child_order_ids` (split), `combined_to_order_id`, `created_by` (`shop`, `admin`,
  `openapi`, `pos`, `sc`, `mc`, `import`, `shop_crm`), `order_source.type`, `ref_order_id`, `tags` (at most 10),
  `custom_data`. Old orders are archived and fetched through a separate report endpoint (since 2024-09-18).
- Times are UTC, written `2019-09-26T09:56:16.803+00:00`; some request fields take `2018-01-01 00:00:00`.
- **Required on create** (`POST /orders`): `order.delivery_option_id`, `order.payment_method_id`,
  `order.subtotal`, `order.total`, `order.items`, `order.delivery_address`, and one of `customer_id` or
  `customer_email`. The caller must send totals that SHOPLINE recomputes and rejects when wrong ("Order total
  error"). Third-party payment and third-party logistics options are "currently not allowed"; delivery and
  payment fees are not counted. Shopify needs only line items. Flags beside `order`:
  `is_registering_as_member`, `is_inventory_fulfillment` (deduct stock, default false), `mail_notify`.

**Naming**: a customer is a `user` in older names (`user_credits`, `user_coupons`, topic `user/create`) and a
`customer` in paths and newer names.

## 9. How it differs from the global SHOPLINE platform and from Shopify

| Topic | SHOPLINE Asia (shoplineapp.com) | SHOPLINE global (myshopline.com) | Shopify |
| - | - | - | - |
| Store address | `{handle}.shoplineapp.com` | `{handle}.myshopline.com` | `{shop}.myshopify.com` |
| API host | One host: `open.shopline.io/v1` | Per store: `{handle}.myshopline.com/admin/openapi/{version}` | Per store: `{shop}.myshopify.com/admin/api/{version}` |
| API styles | REST; small Storefront REST | REST + partial Admin GraphQL + Storefront GraphQL | GraphQL (REST is legacy) + Storefront GraphQL |
| Versions | None (`v1`); changes by dated notice | Dated `vYYYYMMDD`, about 12 months | Dated `YYYY-MM`, 12 months |
| Machine-readable schema | 334 OpenAPI fragments in reference pages, named schemas, no `operationId` | One OpenAPI file per version, `operationId` on all, no named schemas | GraphQL introspection |
| Token header | `Authorization: Bearer` + required `User-Agent` | `Authorization: Bearer` | `X-Shopify-Access-Token` |
| OAuth server | Central: `developers.shoplineapp.com/oauth/authorize`, `/oauth/token`; standard parameters; client secret in the body | Per store, camelCase parameters, requests signed with HMAC (`appkey`, `timestamp`, `sign`) | Per store, standard parameters, HMAC on the callback |
| Token life | OAuth about 6 months with refresh token; installation token and staff token practically unlimited | 10 hours, refreshed by a signed call without refresh token | Offline tokens do not expire (unless expiring tokens are chosen) |
| Scopes | Resource names (`orders`), separated by spaces | `read_orders` / `write_orders`, commas | `read_orders` / `write_orders`, commas |
| Store identification | Inside the token; `GET /token/info` | Handle in the host | Shop domain in the host |
| IDs | 24-hex strings | Numeric strings up to 26 digits | GIDs (64-bit integers in REST) |
| Text fields | Translation objects (`title_translations`) | Plain strings; translations through GraphQL | Plain strings; translations API |
| Money | Object with `cents` and `dollars` on read, number on write | Decimal strings, `*_set` with shop and presentment money | Decimal strings, money bags |
| Options per product | 3 typed (`color`, `size`, `custom_n`) | 5 | 3 (REST) |
| Product without options | No variation; price on the product | One default variant | One default variant |
| Inventory | Quantity on product or variation; stocks per warehouse | Inventory items and levels, locations | Inventory items and levels, locations |
| Order status | `status` + one payment status + one delivery status | `status`, `financial_status`, `fulfillment_status` | financial and fulfillment status |
| Fulfillment | None; delivery status and "execute shipment" | Fulfillments and fulfillment orders | Fulfillment orders |
| Order create needs | Delivery option, payment method, subtotal, total, items, address, customer | `line_items`, `price_info` | line items |
| Rate limit | 20 requests/second, fixed window, no headers | Leaky bucket 4/s, burst 40, no headers | Leaky bucket with headers (REST), cost points (GraphQL) |
| Pagination | `page`/`per_page`, moving to `previous_id` | `page_info` cursor in the `Link` header | Cursor (`Link` header or GraphQL connections) |
| Error body | `{error or message, code}`, several shapes | `{"errors": "string"}` | `errors` string or object; GraphQL `userErrors` |
| Webhook subscription | `POST /webhooks` with many topics, plus a URL verification call; app webhooks only in a screen | `POST webhooks.json`, one topic, with `api_version` | GraphQL mutation or app configuration |
| Webhook topics | singular: `order/create`, `product/update` | plural: `orders/create`, `products/update` | plural: `orders/create` |
| Webhook signature | `?sign=` in the URL; hex HMAC-SHA256 of `timestamp:sorted JSON` | Header `X-Shopline-Hmac-Sha256`; HMAC-SHA256 of the raw body | Header `X-Shopify-Hmac-Sha256`; base64 HMAC-SHA256 of the raw body |
| Webhook dedup key | `trace_id` in the body | `X-Shopline-Webhook-Id` header | `X-Shopify-Webhook-Id` header |
| Idempotency | None | None | On some GraphQL mutations |

**Can the two SHOPLINE modules share anything?**

| Candidate | Shared? | Why |
| - | - | - |
| Generated client and DTOs | **No** | Different hosts, paths, resource names and field names; no common schema |
| Authentication code | **No** | Standard OAuth with client secret and refresh token against a signed, non-standard flow with 10-hour tokens |
| Webhook verifier | **No** | Query parameter over re-serialised JSON against a header over the raw body |
| Pagination, rate limiting, error parsing | **No** | Every mechanism differs (table above) |
| Domain model | **No** | Translation objects, Money objects, no default variant, no fulfillment against a Shopify-shaped model |
| Credentials | **No** | Separate developer accounts (developers.shoplineapp.com against developer.myshopline.com), separate app stores, separate stores |
| Anything | Only what all platform modules share: the SDK's HTTP client, retry and throttle primitives, HMAC helper, the unified interfaces | |

**Only the name is shared.** The adapter for the global platform can start from Shopify REST shapes; the adapter
for this platform is closer in effort to Cafe24: its own model mapped field by field.

## 10. Compact table for the platform comparison

| | SHOPLINE Asia (`open.shopline.io/v1`, documentation build 2.353.5) |
| - | - |
| Authentication | Bearer token + mandatory `User-Agent`. Three sources: staff token made by the merchant (optional expiry); OAuth 2.0 authorization code at `developers.shoplineapp.com/oauth/authorize` and `POST /oauth/token` (client secret in the body, about 6 months, refresh token valid until one day after expiry); app installation token delivered by webhook (does not expire in practice). Scopes are resource names separated by spaces. The store is identified by the token |
| Rate limits | 20 requests/second, fixed window; 429 with `{error, code: "RateLimitExceeded"}`; no headers. App tokens: unpublished default |
| Pagination | `page` + `per_page` (default 24, no documented maximum) with `pagination {current_page, per_page, total_pages, total_count}`. From 2027-04-01 on the large lists: `previous_id` cursor, end when rows < `per_page` |
| Error model | HTTP status + JSON, not uniform: `{error: string or array, code}` or `{message, code, extras}`; codes in two naming styles |
| Webhook signature | Query parameter `sign` = hex HMAC-SHA256(app secret, header `x-shopline-developer-event-timestamp` + ":" + payload re-serialised with sorted keys). Only for app tokens and app webhooks; staff-token webhooks are unsigned. URL ownership check at subscription (`webhook/verification` → base64 of app or merchant ID) |
| Webhook retry | Merchant webhooks: 200 within 15 s, up to 3 resends. App webhooks: 3 s, circuit breaker at more than 1,200 errors/minute for 5 minutes, manual resume and manual replay (14 days of log) |
| Idempotency | None for API calls. Webhooks: `trace_id` in the body |
| Machine-readable schema | No single file. 334 OpenAPI 3.0.0 fragments in the reference pages (319 Open API + 15 Storefront), with named component schemas and no `operationId` |

## 11. Naming the two SHOPLINE modules

Proposal: **never use the bare word `shopline` for a module, package, class, enum value or configuration key.**

| | Asian platform | Global platform |
| - | - | - |
| Platform enum | `SHOPLINE_ASIA` | `SHOPLINE_GLOBAL` |
| Module / artifact suffix | `shopline-asia` | `shopline-global` |
| Java package segment | `shoplineasia` | `shoplineglobal` |
| Class prefix | `ShoplineAsia` (`ShoplineAsiaClient`) | `ShoplineGlobal` (`ShoplineGlobalClient`) |
| Configuration prefix | `commerce.shopline-asia.*` | `commerce.shopline-global.*` |
| One-line description, repeated in the README table, the Javadoc of the client and the enum | "Stores on `*.shoplineapp.com`. API `open.shopline.io`. Apps from developers.shoplineapp.com." | "Stores on `*.myshopline.com`. API `{handle}.myshopline.com/admin/openapi`. Apps from developer.myshopline.com." |

Guards so that a wrong choice fails early and says why:

1. Each client checks its input: the global client rejects a domain ending in `shoplineapp.com`, and the Asian
   client rejects any `myshopline.com` domain or handle-style base URL, both with a message that names the other
   module.
2. The Asian client calls `GET /token/info` once at start-up (optional) and reports the merchant handle; a global
   token fails there with a clear authentication error.
3. Webhook entry points are separate types (`ShoplineAsiaWebhookVerifier`, `ShoplineGlobalWebhookVerifier`); no
   common `ShoplineWebhookVerifier`.

The suffixes follow what users can see (their admin URL), and the documentation always gives the domain, because
the region split itself is not confirmed by SHOPLINE (section 13). If the owner prefers names that cannot be
wrong about regions, the same scheme works with `shoplineapp` and `myshopline` as suffixes.

## 12. Open questions for the owner

1. Is assembling the OpenAPI file from 334 documentation pages acceptable as the generation source, with a
   scheduled re-crawl and diff? The alternative is a hand-written client for the unified domains only (about 70
   of the 319 operations).
2. Can the owner ask SHOPLINE's partner contact for (a) the source OpenAPI file, (b) the rate limit of app tokens
   and what the 20 requests/second is counted per, (c) the maximum `per_page`? None of the three is published.
3. Which token kinds must the first release support? Staff tokens are the simplest (no OAuth) but need SHOPLINE to
   enable API Auth per merchant; OAuth and installation tokens need a Developer Center app.
4. Is there a development store and a Developer Center app to test against? Needed for the webhook signature in
   Java, the error shapes, 401/403 bodies and required fields.
5. Should the unified API expose a single title string (store default language) and keep all locales in the
   platform-specific extension, or model translations in the unified API?
6. Module names: `shopline-asia` / `shopline-global` (proposal) or `shoplineapp` / `myshopline`?
7. Should the Storefront API (7 cart and promotion operations, new, no version policy yet) wait for a later
   release?

## 13. Not verified

1. **Nothing was called with a real token.** All behaviour is from documentation.
2. **Region split.** That this platform serves Taiwan, Hong Kong and Southeast Asia is inferred from locales,
   carriers, invoice fields and the `.hk` app store. No SHOPLINE page read states it, and none states the
   relationship to the global platform.
3. **"No single OpenAPI file" and "no Postman collection"** mean: not in either documentation index, one guessed
   URL (`/openapi`) answered 404, and two web searches found none. Third-party listings (apis.io, apitracker.io)
   claim to hold Shopline specifications; I did not open them and they may describe the global platform.
4. **Fragment quality was measured on 9 of 334 pages.** "No `operationId` anywhere" and "named schemas
   everywhere" are extrapolations. Whether equally named schemas are identical across pages is unchecked.
5. **Counts** (319, 15, per tag) are index entries, not parsed operations. The "8 Storefront token and
   OAuth-application operations are Open API calls" rests on the introduction page naming them "Admin API"; I
   read only one Storefront fragment.
6. **Webhook topic counts** (48, 57, 61) come from three lists that disagree; which topics a given token may
   subscribe to was not tested. Topic lists in section 7 are from headings, not from every payload.
7. **Webhook retry for app webhooks** is not documented in the pages read. "Up to 3 resends" and "15 seconds"
   are from the Create Webhook guide and are stated for merchant webhooks.
8. **Whether staff-token webhooks are really unsigned**: the page says signatures are sent "for request using
   developer center app token" and gives nothing for other tokens.
9. **The signature test vector** was copied, not recomputed. The 2024-08-21 notice "Go Version Upgrade &
   potential Webhook Signature breaking change" was seen as a heading only.
10. **Rate limit scope** (per token, merchant or IP) and whether the window is really fixed: the wording differs
    between the Open API page ("next time window") and the app page ("refills continuously").
11. **`per_page` maximum**: none documented. **`previous_id`** on Search Products is described as beta.
12. **Error shapes**: from schemas and examples of four operations. 401 and 403 bodies were not found.
13. **OAuth details not documented**: `state` parameter, token revocation endpoint for app tokens, whether the
    refresh call accepts a JSON body (the page shows query parameters), exact refresh token lifetime ("within one
    day after the access token has expired").
14. **The `User-Agent` requirement** is stated in the request example page; what happens without it is unknown.
15. **Customer model, promotions, return orders, metafields and settings** were not read in detail; only
    products and orders were.
16. **Update semantics of quantity endpoints** (replace or adjust), and whether `POST /orders` with
    `ref_order_id` can be used to detect duplicates, were not read.
17. **Breaking changes of 2027-01-01** (store credits, Update Product, Create Gifts): I read the scope, not the
    field-level table.
18. **Developer Center account separation** from the global Partner Portal is inferred from the different hosts.
19. **Global platform and Shopify columns** of section 9 are taken from `claudedocs/11-research-shopline.md` and
    from memory, not looked up again today.
20. **Tool note**: pages were read with a scraping connector, in their `.md` form; two cached pages came back with
    escaped markdown and one of them (`get_orders-1`) was fetched again fresh.
