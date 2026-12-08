# 10 — Research: covering the whole Shopify API in the native layer

Research only, done on 2026-12-09 on branch `feature/multi-commerce-sdk`. No code, build file or other document was changed, nothing was committed, and Gradle was not run.
No request went to a Shopify store. No code generator was run except a throwaway script of my own (section 4.3).

## Recommendation (native Shopify layer)

1. Generate the Admin GraphQL and Storefront layers from the introspection result with **a small generator of our own**, run at build time. Section 4 gives the reasons and what a spike with Netflix DGS codegen must still settle.
2. Generate **types, inputs, enums, unions and interfaces, and one typed operation per root field** (298 queries and 537 mutations in Admin 2026-10). Do not generate "select everything" queries: they cannot pass the 1,000 point limit (section 5.4).
3. Publish **one generated module per API version**, the latest stable (`2026-10`) first. Each version adds 190 to 285 types and removes 4 to 23 (section 5.1).
4. Keep the hand-written **transport and safety code**: OAuth, sessions, retry and replay rules, rate limiter, webhook verification on raw bytes, auto-configuration. Generation replaces the 535 model files and the 279 documents (section 6).
5. **Add what is missing before anything else in auth:** the SDK has no token exchange, refresh token or client credentials code, and Shopify rejects non-expiring offline tokens of public apps from 2027-04-01 (section 7).
6. **REST:** offer only a thin, untyped REST client for Shopify (path, verb, JSON, `Link` pagination, 429 handling) and no generated or hand-written REST resource classes. Shopify publishes no machine-readable REST schema and calls REST legacy (section 3).
7. Treat the Customer Account, Partner and Payments Apps APIs as later generated modules of the same generator; Functions and Events are out of scope for a server SDK (section 1.3).

## 1. Size of the surface in API version 2026-10

### 1.1 Admin GraphQL API and Storefront API

Counted with `count.py` (section 8) from the saved introspection files `admin-2026-10.json` and `storefront-2026-10.json`. Types whose name starts with `__` are excluded.

| | Admin 2026-10 | Storefront 2026-10 |
| - | - | - |
| Object types | 2,117 (includes `QueryRoot` and `Mutation`) | 266 |
| of which `*Connection` / `*Edge` / `*Payload` | 207 / 207 / 537 | 28 / 28 / 41 |
| Input object types | 759 | 53 |
| Enum types | 693 | 62 |
| Interface types | 61 | 11 |
| Union types | 59 | 16 |
| Scalar types | 19 (5 built-in, 14 custom) | 13 (5 built-in, 8 custom) |
| **All types** | **3,708** | **421** |
| Queries (fields of the query root) | 298, 20 deprecated | 34, 4 deprecated |
| Mutations | 537, 54 deprecated | 41, none deprecated |
| Fields on objects and interfaces | 9,798, 408 deprecated | 1,269, 50 deprecated |
| Input fields | 3,060 | 209 |
| Enum values | 5,613, 47 deprecated | 1,002, 5 deprecated |
| Fields that return a connection | 486 (110 on the query root) | 35 (11 on the query root) |
| Subscription type | none | none |

Custom scalars, Admin: `ARN`, `BigInt`, `Color`, `Date`, `DateTime`, `Decimal`, `FormattedString`, `HTML`, `JSON`, `Money`, `StorefrontID`, `URL`, `UnsignedInt64`, `UtcOffset`. Storefront: `Color`, `DateTime`, `Decimal`, `HTML`, `ISO8601DateTime`, `JSON`, `URL`, `UnsignedInt64`.

Largest unions (members), Admin: `MetafieldReferencer` 22, `MetafieldReference` 14, `Discount` 8, `OrderStagedChange` 8. Largest interfaces (implementations), Admin: `DisplayableError` 232, `Node` 221, `HasMetafields` 31, `HasMetafieldDefinitions` 21.

The saved introspection results have three gaps that matter for generation (same script):
- no directive list (`directives` is empty), so `@idempotent` and `@inContext` are not in them;
- no deprecation flag on input fields and arguments (the query did not ask for it), so "0 deprecated input fields" above means "not reported";
- no `isOneOf` flag on input types.

### 1.2 Growth across versions

| From → to | Types added | Types removed | Members added to existing types | Members removed |
| - | - | - | - | - |
| Admin 2026-01 → 2026-04 | 285 | 4 | 160 | 4 |
| Admin 2026-04 → 2026-07 | 280 | 6 | 162 | 3 |
| Admin 2026-07 → 2026-10 | 187 | 23 | 134 | 11 |
| Admin 2026-10 → 2027-01 (release candidate) | 178 | 9 | 200 | 5 |
| Admin 2026-01 → 2026-10 | 752 | 33 | 434 | 15 |
| Storefront 2026-01 → 2026-10 | 5 | 0 | 17 | 0 |

"Members" are fields, input fields and enum values. Admin grew from 2,989 to 3,708 types in three quarters; Storefront is nearly static.

### 1.3 Other Shopify APIs

| API | What it is | Machine-readable schema | Source |
| - | - | - | - |
| Customer Account API | GraphQL API for a signed-in buyer's own data (orders, addresses). OAuth 2.0 with PKCE, endpoints found through `/.well-known/openid-configuration` and `/.well-known/customer-account-api` on the storefront domain. Versioned like Admin (page shows `2026-10`). | GraphQL, so introspectable in principle. Not introspected here. | <https://shopify.dev/docs/api/customer> |
| Partner API | GraphQL API for a Partner organisation's data: transactions, app events, app pricing subscriptions. Endpoint `https://partners.shopify.com/{partner_id}/api/2026-10/graphql.json`, token of a Partner API client. | GraphQL. Not introspected here. | <https://shopify.dev/docs/api/partner> |
| Payments Apps API | GraphQL API for approved payments partners to resolve, reject or pend payment, capture, refund and void sessions. Endpoint `https://{shop}/payments_apps/api/2026-10/graphql.json`. | GraphQL. Not introspected here. | <https://shopify.dev/docs/api/payments-apps> |
| Shopify Functions | App logic compiled to WebAssembly that Shopify runs inside checkout, discounts and delivery. Each Function API has a GraphQL schema for its input and output; Shopify recommends Rust. Not an HTTP API that a server SDK calls. | A GraphQL schema per Function API, scaffolded by Shopify CLI. | <https://shopify.dev/docs/api/functions> |
| Webhooks | Notifications over HTTPS, Google Pub/Sub or Amazon EventBridge. Topics are the Admin enum `WebhookSubscriptionTopic`: 234 values in 2026-10 (219 in 2026-01, 251 in 2027-01). | Topic names: yes, the enum. Payload shapes: no schema found; they are documented as examples per topic. | Count: `count.py`. <https://shopify.dev/docs/apps/build/webhooks/verify-deliveries> |
| Events | Newer than webhooks: subscriptions declared in `shopify.app.toml` with field-level triggers and a GraphQL Admin query that shapes the payload. Signed like webhooks, with `Shopify-`-prefixed headers. Configured only in the app configuration file, not through an API. | Payload is the result of the app's own Admin query, so the Admin schema describes it. | <https://shopify.dev/docs/api/events> |
| Bulk operations | Part of the Admin GraphQL API (`bulkOperationRunQuery`, `bulkOperationRunMutation`, `bulkOperation(id:)`). Result is a JSONL file. | Covered by the Admin schema. | <https://shopify.dev/docs/apps/build/apis/graphql-admin/bulk-operations/queries> |
| App Events API, ShopifyQL, Shop API, Multipass | Listed on the API index. Not looked at. | Not established. | <https://shopify.dev/docs/api> |

Shopify lists official libraries for Ruby and Node and "official and community API libraries for Ruby, Node, PHP, Python, Go, and .NET". Java is not among them (<https://shopify.dev/docs/api>, <https://shopify.dev/docs/api/admin-graphql>).

## 2. Coverage today

Method (`count.py`): a schema type counts as covered when a class, enum, interface or record with the same simple name exists under `model/**` (Storefront types: under `model/storefront/**`). A query or mutation counts as covered when it is a top-level field of a GraphQL document found in a Java string outside `model/**`. This is name matching. It says nothing about whether the fields of a matched class are complete or right; `01-spec-dto-audit.md` covers that.

### 2.1 Totals

| | Schema 2026-10 | Covered by the SDK | Share |
| - | - | - | - |
| Admin types (no scalars, no roots) | 3,687 | 326 | 9 % |
| – objects | 2,115 | 223 | 11 % |
| – inputs | 759 | 54 | 7 % |
| – enums | 693 | 38 | 5 % |
| – interfaces | 61 | 3 | 5 % |
| – unions | 59 | 8 | 14 % |
| Admin queries | 298 | 82 | 28 % |
| Admin mutations | 537 | 123 | 23 % |
| Storefront types (no scalars, no roots) | 406 | 68 | 17 % |
| Storefront queries | 34 | 19 | 56 % |
| Storefront mutations | 41 | 15 | 37 % |

The model directory has 535 files with 544 type names; 469 are outside `model/storefront`. 143 of those 469 names match no Admin 2026-10 type (REST-shaped classes, SDK-specific names; `01-spec-dto-audit.md` section 6.4 lists examples). My script found 293 document fragments in 60 files, where `05-review-fixes.md` reports 279 documents in 59 files; the difference comes from how concatenated strings are split, so the operation counts above are approximate by a few.

### 2.2 By domain

Domain here is the first word of the type or operation name (`ProductVariant` → product, `productCreate` → product). `*Connection`, `*Edge` and `*Payload` types are left out. Plural root fields (`products`, `orders`) fall into their own small groups, so the query numbers per domain are low by one or two.

| Domain | Types: schema / covered | Mutations: schema / used | Queries: schema / used |
| - | - | - | - |
| checkout (285 of them are checkout branding types) | 293 / 45 | – | 5 / 1 |
| subscription | 176 / 1 | 37 / 3 | 9 / 1 |
| collection | 174 / 9 | 13 / 5 | 8 / 1 |
| order | 111 / 4 | 28 / 5 | 6 / 1 |
| product | 108 / 6 | 32 / 3 | 16 / 1 |
| delivery | 104 / 12 | 11 / 1 | 7 / 3 |
| inventory | 96 / 3 | 27 / 1 | 10 / 2 |
| discount | 95 / 19 | 30 / 11 | 7 / 0 |
| customer | 94 / 17 | 30 / 10 | 11 / 1 |
| fulfillment | 75 / 5 | 31 / 5 | 5 / 1 |
| metafield | 62 / 2 | 5 / 0 | 3 / 0 |
| metaobject | 52 / 4 | 8 / 4 | 5 / 3 |
| selling (selling plans) | 51 / 9 | 7 / 0 | – |
| app | 46 / 5 | 8 / 3 | 8 / 1 |
| shopify (Shopify Payments) | 44 / 1 | – | – |
| market | 43 / 4 | 12 / 1 | 7 / 1 |
| return | 35 / 8 | 10 / 6 | 5 / 1 |
| company (B2B) | 25 / 7 | 31 / 3 | 5 / 1 |
| cash (POS cash tracking) | 33 / 0 | 5 / 0 | 7 / 0 |
| gift (gift cards) | 32 / 1 | 8 / 6 | – |
| payment | 31 / 2 | 10 / 0 | 3 / 0 |
| draft (draft orders) | 22 / 2 | 12 / 1 | 6 / 0 |

The checkout branding count of 285 is not computed separately; it is my reading of the 293 "checkout" names and is listed under "Not verified".

### 2.3 Largest uncovered domains

By number of schema types with no class: checkout branding (about 250), subscriptions (175), collections (165, mostly the collection source model added in 2026-07), orders (107), products (102), inventory (93), delivery (92), customers (77), discounts (76), fulfillment (70), metafields (60).

By mutations not used: subscriptions (34), products (29), companies (28), fulfillment (26), inventory (26), orders (23), customers (20), discounts (19), draft orders (11), markets (11), payments (10), delivery (10), marketing (9), URL redirects (9).

Domains with no class and no operation at all: cash tracking, segments (18 types, 5 queries, 3 mutations), URL redirects (15 types), reverse logistics (17 types), comment events (17 types), channels (13 types).

Storefront: the largest gap is the cart (66 types, 11 covered; 24 mutations, 7 used).

## 3. REST Admin API in 2026-10

### 3.1 What Shopify says

- "The REST Admin API is a legacy API as of October 1, 2024. Starting April 1, 2025, all new public apps must be built exclusively with the GraphQL Admin API." The reference is still published for `2026-10`, `2027-01` (release candidate) and `unstable`, with the path pattern `/admin/api/2026-10/{resource}.json`. Source: <https://shopify.dev/docs/api/admin-rest>.
- "All apps and integrations should be built with the GraphQL Admin API." REST follows the same quarterly versions and 12-month support as GraphQL. Source: <https://shopify.dev/docs/api/admin-rest/usage/versioning>.
- "Some newer platform features may only be available in GraphQL." Same reference page.
- Shopify's partner blog says existing apps can continue to use REST and gives no shutdown date; a search on 2026-12-09 found no later announcement of one (search result summaries of <https://www.shopify.com/partners/blog/all-in-on-graphql> and Shopify community threads; I did not open these pages).
- Admin tokens: from 2027-04-01 the REST Admin API also rejects non-expiring offline tokens of public apps (<https://shopify.dev/docs/api/usage/response-codes>, section 403).

### 3.2 Which resources still exist

I could not get the full resource list of the 2026-10 reference: the page's navigation is loaded per group and the page text does not contain it. What is established:

- Products group, seven resource pages exist for the latest version: `collect`, `collection`, `customcollection`, `product`, `product-image`, `product-variant`, `smartcollection` (links on <https://shopify.dev/docs/api/admin-rest/2026-10/resources/product>). The product page carries the note that listing, creating, updating and deleting products is deprecated as of REST 2024-04 (`02-service-logic.md` section 7).
- The endpoints this SDK calls were checked one by one on 2026-12-08, see `02-service-logic.md` section 7. Still documented: recurring and one-time application charges, price rules and discount codes, draft orders, reading fulfillments, fulfillment cancel and tracking update, inventory items and levels, locations (read only), metafields, script tags, products, orders. Not documented any more: creating fulfillments under an order, fulfillment `complete` and `open`, activating a recurring charge, updating a location. Gift card pages returned 404.
- `X-Shopify-API-Deprecated-Reason` is the response header that marks a deprecated REST call (<https://shopify.dev/docs/api/admin-rest/usage/versioning>).

### 3.3 Recommendation

Offer REST for Shopify as a **generic client only**: `get/post/put/delete(path, query, body)` returning JSON (a tree or a caller-supplied class), with the version prefix, the access token header, `Link`-header pagination, 429 with `Retry-After`, and the deprecation header surfaced in the log. `RestClientImpl` is already close to that.

Do not build typed REST resources for Shopify, and plan to drop the 22 REST-shaped model files and the REST services in the new major version. Reasons:

- There is nothing to generate from. Shopify publishes no OpenAPI document for the REST Admin API that I could find, so "covers the whole API, generated from the schema" cannot be met for REST. Typed REST means maintaining resource classes by hand against a legacy reference.
- REST is a shrinking subset. Endpoints the SDK used are already gone (3.2), new features are GraphQL-only, and new public apps may not use REST at all.
- The owner's rule "REST and GraphQL both usable where the platform offers both" is still met: a caller can reach any REST endpoint that exists through the generic client. For Shopline and Cafe24, where REST is the main API, the typed REST layer is the generated one; for Shopify the typed layer is GraphQL.

The one REST use with no GraphQL replacement that `02-service-logic.md` kept is billing through `recurring_application_charges` and `application_charges`; the Admin schema has `appSubscriptionCreate` and `appPurchaseOneTimeCreate` for the same purpose, so this is a migration, not a gap. (Both mutation names are in my memory of the schema, not re-checked today.)

## 4. Code generation for Java

### 4.1 Options

Release dates are from the GitHub releases and commit lists of each repository, read on 2026-12-09.

| | Netflix DGS codegen | graphql-java-codegen (kobylynskyi) | Apollo Kotlin, Java output | graphql-java-generator (etienne-sf) | Shopify `graphql_java_gen` | Own generator |
| - | - | - | - | - | - | - |
| Maintained | Yes. v8.9.0 on 2026-12-03, v8.8.0 on 2026-11-02 | No. Last release v5.10.0 on 2024-02-24, last commit 2024-03-04 | Yes. v5.2.0 on 2026-09-16 (v4.4.4 maintenance on 2026-10-29). Java client lives in `apollo-kotlin-java-support`, v1.0.0 on 2026-07-21 | Yes. Gradle plugin commit "Ready for release 4.0.3" on 2026-11-23 | No. Repository archived | Ours |
| Gradle 9 | Its own build uses the Gradle 9.9.3 wrapper; issue 786 "Gradle 9 compatibility" is closed. Not run here | Not established; last release predates Gradle 9 | Not established | Its build moved to the Gradle 9.9.2 wrapper on 2026-11-23. Not run here | Not a Gradle plugin; a Ruby gem | A plain `JavaExec` or `buildSrc` task; no plugin compatibility question |
| Java 17 | Not established for 8.9.0 | Not established | Not established | Not established | Generated code targets Java 8 lambdas | Our choice |
| Generates | Types, inputs, enums, interfaces; a constants class; with `generateClientv2`, one `…GraphQLQuery` class per query and mutation field and a `…ProjectionRoot` builder per returned type | Types, inputs, enums, request and response-projection classes, resolver interfaces (from memory) | Models **per operation** that we write in `.graphql` files, plus input types and enums that those operations use. It does not emit a class per schema type (from memory) | Types and query/mutation executors, Spring-based runtime (from memory) | Query builders with lambdas and response classes, in one file or one file per type | What we decide: types, inputs, enums, sealed interfaces, operation classes, connection helpers |
| HTTP client | None generated. Requests are serialised with classes of the DGS client library | None generated (from memory) | Own runtime; the Java client is callback-based, with RxJava adapters, and "currently doesn't support the HTTP or normalized caches" | Own Spring runtime (from memory) | None; needs `com.shopify.graphql.support:support:0.2.1` | Our existing `GraphQLClient` (WebClient) |
| Unions and interfaces | Java interface with `@JsonTypeInfo` on `__typename` and `@JsonSubTypes` (seen in issue 490). `__typename` must be selected for deserialisation | Interface plus implementations (from memory) | Per-operation model classes with one nested class per selected fragment (from memory) | Not established | Abstract type with `__typename` switch (from memory) | Sealed interface, `__typename` selected automatically, an `Unknown…` fallback implementation for members added later |
| Custom scalars | `typeMapping` map from GraphQL type to a Java class; date and time types go to `java.time` | Custom type mapping (from memory) | Scalar adapters (from memory) | Custom scalar configuration (from memory) | `custom_scalars` with a Java type and a deserialise expression | A table in the generator: `Money`/`Decimal` → `BigDecimal`, `DateTime` → `OffsetDateTime`, `JSON` → `JsonNode`, `URL` → `URI`, the rest `String` |
| Jackson | Yes for the data types (annotations above) | Yes (from memory) | No, own JSON reader and adapters (from memory) | Yes (from memory) | No, own JSON handling in the support library | Yes; we already expose Jackson types |
| Reports on large schemas | The documentation warns: for a large or cyclic schema, client generation gives "a large number of projections" and "can cause code generation to slow down significantly, or run out of memory"; `includeQueries` and `includeMutations` exist to limit it. Issue 336 (closed) was "Entire schema is parsed multiple times during generation". No published number for a schema of 3,700 types found | None found | None found | None found | None found | Measured for types only, section 4.3 |
| Licence | Apache-2.0 (from memory) | MIT (from memory) | MIT (from memory) | MIT (from memory) | MIT (README) | – |

Sources: <https://github.com/Netflix/dgs-codegen/releases>, <https://netflix.github.io/dgs/generating-code-from-schema/>, <https://github.com/Netflix/dgs-codegen/issues/490>, <https://github.com/Netflix/dgs-codegen/issues/786>, <https://github.com/Netflix/dgs-codegen/issues/336>, <https://github.com/kobylynskyi/graphql-java-codegen>, <https://github.com/apollographql/apollo-kotlin/releases>, <https://apollographql.github.io/apollo-kotlin-java-support/>, <https://github.com/graphql-java-generator/graphql-gradle-plugin-project>, <https://github.com/Shopify/graphql_java_gen>.

### 4.2 Recommendation: our own generator

Recommended: a generator of our own, a few hundred lines, that reads the introspection JSON (with `graphql-java`, already a dependency at 26.2 and unused, or with plain Jackson) and writes Java sources.

Why not an existing tool:

- **Apollo Kotlin** generates code for operations that someone writes, not for the schema. "Cover the whole API" would mean writing 835 operation documents first, and its models are not Jackson classes.
- **graphql-java-codegen** has had no release for two years and nine months.
- **`graphql_java_gen`** is archived, needs Ruby, and brings its own JSON layer.
- **DGS codegen** is the only maintained tool that generates schema-wide types with Jackson annotations, and it is the fallback. Against it: the full client API for 835 root fields is the case its own documentation warns about; its request classes pull in the DGS client library; and the behaviour this SDK needs is not configurable in it as far as the documentation shows: a fallback for unknown enum values and unknown union members, `NON_NULL` inputs, selections limited by query cost, `@idempotent`, one package per API version with the version in the name.
- **graphql-java-generator** is maintained but brings a Spring runtime of its own next to the client we keep; I did not look at it closely enough to rule it in.

Why our own is realistic: emitting the types is the easy part (4.3). The work is in the operation layer, and that part has to be designed for Shopify's cost limit whichever tool emits the types.

What I could not establish without running the tools, and what a one-day spike should measure before the decision is final:

1. DGS codegen 8.9.0 on Admin 2026-10 with `generateClientv2`: does it finish, how long, how many files, does the result compile on Java 17, and how long does `compileJava` take. The introspection JSON must first be converted to SDL; DGS reads `.graphqls` files.
2. Whether DGS's generated enums and interfaces can be given an unknown-value fallback through Jackson configuration alone.
3. Compile time and jar size of about 3,700 generated classes per version (4.3 gives source size only).
4. Whether Gradle's incremental compilation copes when the generated sources live in the same module as hand-written code; a separate module per version avoids the question.

### 4.3 What I ran

`python3 -I …/scratchpad/gen.py` (path in section 8). It reads `admin-2026-10.json` and `storefront-2026-10.json` and writes one Java source file per type: records for objects and inputs, enums with an extra `UNKNOWN_TO_SDK` constant, interfaces with `@JsonTypeInfo`/`@JsonSubTypes` for unions and interfaces. No query builders, no Javadoc. **The output was not compiled.**

| Schema | Files | Source size | Lines | Generation time |
| - | - | - | - | - |
| Admin 2026-10 | 3,689 | 1.32 MB | 40,787 | 0.36 s |
| Storefront 2026-10 | 408 | 0.14 MB | 5,006 | 0.04 s |

Two things the run showed. `QueryRoot` (298 fields) and `Mutation` (537 fields) are the only types with more than 254 members, which is over the JVM limit of 255 constructor parameters, so the roots must not become records or all-args classes. And with descriptions as Javadoc and with builders the source will be several times larger; the 9,798 fields and 5,613 enum values each carry a description.

## 5. How generated code should handle…

### 5.1 Multiple API versions

Facts: four stable versions are callable at any time and each lives at least 12 months (`01-spec-dto-audit.md` section 2; <https://shopify.dev/docs/api/admin-rest/usage/versioning>). A retired version is answered as the oldest supported one. Per quarter the Admin schema adds 190 to 285 types and removes 4 to 23 (section 1.2). One version is about 3,700 classes.

Recommendation: **one generated module per version, with the version in the package name** (for example `…shopify.admin.v2026_10`), and the SDK release ships the latest stable by default. The generator takes the version as a parameter, so adding `2027-01` is a build change. A second module for the previous version is published only if a user needs it. Do not put four versions in one jar (about 14,800 classes), and do not generate a single "union of all versions" model: `02-service-logic.md` section 2.3 shows `collectionCreate` changed its argument in 2026-07 so that no single document is valid in all supported versions.

Consequence for the layers above: adapters and the unified API bind to one generated version per SDK release; a version bump is a recompile that shows every break at compile time. That is the main gain over hand-written DTOs.

### 5.2 Unknown enum values and union members

Enum values grew from 4,887 to 5,613 within 2026, and 10 of the SDK's hand-written enums were missing values (`01-spec-dto-audit.md` section 6.4). A client pinned to `2026-10` should not see new values, but a retired version falls forward, and webhook payloads follow the webhook API version.

Recommendation: every generated enum gets one extra constant marked with `@JsonEnumDefaultValue`, with the mapper feature `READ_UNKNOWN_ENUM_VALUES_USING_DEFAULT_VALUE`; the current mapper reads unknown values as `null` (`02-service-logic.md` section 5), which loses the difference between "absent" and "unknown". Every generated union and interface gets a fallback implementation through `@JsonTypeInfo(defaultImpl = …)` that keeps `__typename` and the raw JSON. The generator adds `__typename` to every selection on an abstract type.

### 5.3 Deprecated fields

2026-10 has 408 deprecated fields, 47 deprecated enum values, 20 deprecated queries and 54 deprecated mutations. Generate `@Deprecated` plus Shopify's reason as Javadoc, and leave deprecated fields out of any default selection. Re-run introspection with deprecation of input fields and arguments included; the saved files do not have it (section 1.1).

### 5.4 Query cost

Rules: scalar and enum 0, object 1, connection sized by `first`/`last`, mutation 10; a single query may not exceed 1,000 points requested cost, on any plan; throttling works on a bucket per app and store (<https://shopify.dev/docs/apps/build/apis/graphql-admin/rate-limits>).

Estimate from `gen.py` with these rules, selecting every field that has no required argument, without repeating a type on a path:

| Type | Own fields, connections at `first: 10` | Two levels, `first: 10` | Two levels, `first: 50` |
| - | - | - | - |
| `Product` | 225 | 6,184 | 118,584 |
| `Order` | 231 | 3,591 | 46,591 |
| `Customer` | 111 | 4,264 | 68,664 |
| `ProductVariant` | 166 | 5,264 | 95,864 |
| `Collection` | 118 | 4,371 | 83,691 |

The first column selects each connection's nodes with scalars only. These are estimates by the published rules, not costs returned by Shopify. They show that one level of "everything" on one object fits, a list of such objects does not (`first: 5` on `products` is already over 1,000), and two levels never fit.

Recommendation:
- Every generated type has a **default selection** of its scalar and enum fields (cost 0) and nothing else. Object fields and connections are selected explicitly by the caller through a typed selection builder or a raw selection string.
- The generator emits a **static cost estimate** for a built selection by the rules above, and the client refuses a request over 1,000 before sending it. `MAX_COST_EXCEEDED` is the error code Shopify returns otherwise (<https://shopify.dev/docs/api/admin-graphql>, sample error).
- Tests against a real shop can send the header `Shopify-GraphQL-Cost-Debug=1` to get the cost per field (rate limits page).
- Large reads go to bulk operations, which have neither the cost limit nor the rate limit (same page).

### 5.5 Pagination

All lists are Relay connections with `first`/`after` and `pageInfo { hasNextPage endCursor }`; a page has at most 250 nodes; pagination stops at 25,000 objects and counts above that return 25,001; a complete scan should sort by `ID` because other sort keys move under the cursor (<https://shopify.dev/docs/api/usage/pagination-graphql>, <https://shopify.dev/docs/api/usage/limits>). Input arrays are limited to 250 items.

Recommendation: do not generate 207 connection classes and 207 edge classes for Admin. Generate one generic `Connection<T>` with `nodes` and `pageInfo`, select `nodes` instead of `edges` by default, and give each of the 110 connection-returning root fields a paging helper that returns a `Flux` and carries the cursor. Nested connections (376 fields) need the parent's ID and a second query; the helper should make that explicit, not hide it.

### 5.6 Bulk operations

Facts (<https://shopify.dev/docs/apps/build/apis/graphql-admin/bulk-operations/queries>): one top-level field per bulk query, nested connections allowed; from 2026-01 up to five bulk queries per app and shop at once; an operation must finish within 10 days; the result is a JSONL file at a signed URL that expires after one week; each node of a nested connection is its own line; completion is signalled by the `bulk_operations/finish` webhook or by polling `bulkOperation(id:)`; an app that has not started a bulk operation in 31 days must enable the feature again; bulk mutations take a JSONL file of variables and can carry `@idempotent` per row (<https://shopify.dev/docs/api/usage/idempotent-requests>).

Recommendation: the typed selection builder of 5.4 also produces the document for `bulkOperationRunQuery`, so a bulk query is type-checked like a normal one. A streaming JSONL reader maps each line to the generated type by the type name in its ID and links children to parents. The existing `BulkOperationService` keeps its polling logic and loses its hand-written export documents.

## 6. What to keep and what generation replaces

File names are from `src/main/java/com/shopify/sdk` (listed with `scan.py`).

Keep, as the hand-written runtime of the native layer:

| Area | Files | Why |
| - | - | - |
| HTTP and GraphQL transport | `client/HttpClientConfig`, `client/graphql/GraphQLClient`, `GraphQLRequest`, `GraphQLResponse` | One shared `HttpClient`; throttle handling from `extensions.cost` (`02-service-logic.md` section 8) |
| Replay safety | `client/graphql/GraphQLOperationInspector`, `GraphQLRetryPolicy` | Review finding 1: a mutation without an idempotency key is not sent again after a 5xx (`05-review-fixes.md`). With generated operations the inspector can be replaced by a flag on the operation, which is more reliable than scanning text |
| Retry and rate limit | `retry/RetryService`, `ratelimit/RateLimiter`, `RateLimitService`, `RateLimitPermitException` | Review findings 9 and 12. Still one bucket per application, not per shop (`02-service-logic.md` section 8, "not done") |
| REST | `client/rest/RestClientImpl` | Becomes the generic REST client of section 3.3 |
| OAuth and sessions | `auth/ShopifyOAuth`, `JwtTokenValidator`, `session/*` | Authorization code grant, HMAC validation, ID token validation, session store with its own cleanup scheduler (finding 6) |
| Webhooks | `webhook/WebhookProcessor`, `WebhookController`, `WebhookEvent`, handlers | Finding 2: HMAC over the raw bytes before parsing. Reads `X-Shopify-Webhook-Id`; does not read `X-Shopify-Event-Id` |
| Spring wiring | `config/ShopifyAutoConfiguration`, `ShopifyConfiguredCondition`, `ShopifyProperties`, `JacksonConfiguration` | Findings 7 and 8; one mapper |
| Errors | `exception/*` | Needs the codes of section 7 added; no source file mentions `ACCESS_DENIED` or `MAX_COST_EXCEEDED` today |
| Tests | the MockWebServer suites of `05-review-fixes.md` | They test transport behaviour, which generation does not change |

Replaced by generation:

| Today | Replaced by |
| - | - |
| 535 files under `model/**`, of which 326 match a schema type by name | About 3,700 generated types per Admin version, 408 for Storefront |
| 279 GraphQL documents in about 59 services, hand-checked against the schema with `queries2.py` | Generated operations, valid by construction for their version |
| `webhook/WebhookEventType` (227 of 234 topics) | Generated from `WebhookSubscriptionTopic`. The enum gives names such as `ORDERS_CREATE`, not the header strings such as `orders/create`; seven topic strings could not be found on the reference page (`02-service-logic.md` section 5), so the mapping rule needs a check |
| `model/common/ApiVersion` | A constant of the generated module |
| Version-dependent code such as the two `collectionCreate` documents | One generated module per version |
| 22 REST-shaped model files and the REST services | Dropped, or kept as an optional legacy module (section 3.3) |

Lost unless carried over deliberately: the convenience logic in services that is more than one call, for example `InventoryService.adjustInventoryQuantities` adding the idempotency key, `NavigationService.getMenuByHandle`, the deprecated-method fallbacks of `02-service-logic.md` section 6, and the mapping of GraphQL responses onto REST-shaped DTOs. In the three-layer plan these belong to the Shopify adapter, not to the generated client. Every public service and model class changes, which fits a new major version.

Missing today and not produced by generation: token exchange, refresh of expiring offline tokens, the client credentials grant (no source file contains `grant_type`, `refresh_token` or `token-exchange`), a per-shop rate limiter, webhook de-duplication storage, and the Storefront private token and buyer IP headers (no source file contains `Shopify-Storefront-Private-Token`).

## 7. Cross-platform comparison table (Shopify column)

| Topic | Shopify, API version 2026-10 | Source |
| - | - | - |
| API style and base URL | Admin GraphQL: `POST https://{shop}.myshopify.com/admin/api/{version}/graphql.json`. Admin REST (legacy): `https://{shop}.myshopify.com/admin/api/{version}/{resource}.json`. Storefront GraphQL: separate endpoint and tokens | <https://shopify.dev/docs/api/admin-graphql>, <https://shopify.dev/docs/api/admin-rest> |
| Versioning | Date-named version every quarter, each supported at least 12 months; a retired version is served as the oldest supported one; response header `X-Shopify-API-Version` shows the version used | <https://shopify.dev/docs/api/admin-rest/usage/versioning> |
| Authentication, Admin | OAuth 2.0. Grants: token exchange (embedded apps, ID token → access token), authorization code, client credentials (stores of the app's own organisation). Header `X-Shopify-Access-Token`. Access is limited by scopes granted at install | <https://shopify.dev/docs/api/usage/authentication>, <https://shopify.dev/docs/apps/build/authentication-authorization/access-tokens> |
| Token lifetime | Expiring offline token: 1 hour, refresh token 90 days and rotated on each refresh. Online token: 24 hours or until logout, no refresh token. Client credentials token: 24 hours. Non-expiring offline tokens: not allowed for apps created from 2026-12-01; public apps using them are delisted on 2027-01-01 and rejected with 403 from 2027-04-01 | access tokens page; <https://shopify.dev/docs/api/usage/response-codes> |
| Authentication, Storefront | Public token in `X-Shopify-Storefront-Access-Token`, or private token in `Shopify-Storefront-Private-Token` plus `Shopify-Storefront-Buyer-IP` for buyer traffic, or no token with a complexity limit of 1,000 | <https://shopify.dev/docs/api/storefront> |
| Rate limit, GraphQL Admin | Calculated query cost, leaky bucket per app and store. Restore rate 100 points/s (standard), 200 (Advanced), 1,000 (Plus), 2,000 (enterprise); the standard bucket holds 2,000 points. One query at most 1,000 points. State is returned in `extensions.cost.throttleStatus`. Over the limit: HTTP 200 with error code `THROTTLED`, not 429 | <https://shopify.dev/docs/apps/build/apis/graphql-admin/rate-limits>, response codes page |
| Rate limit, REST Admin | Bucket of 40 requests per app and store, leaking 2/s (Plus: 400 and 20/s). Header `X-Shopify-Shop-Api-Call-Limit: 32/40`. Over the limit: HTTP 429 with `Retry-After` in seconds as a decimal | <https://shopify.dev/docs/api/admin-rest/usage/rate-limits> |
| Rate limit, other | Storefront: no limit on buyer traffic, bot protection by IP. Partner API: 4 requests/s per client, HTTP 429. Store with over 500,000 variants: 10,000 new variants per day, HTTP 429 (not on Plus) | <https://shopify.dev/docs/api/usage/limits>, <https://shopify.dev/docs/api/partner> |
| Pagination | GraphQL: cursor-based Relay connections, `first`/`after`, `pageInfo.hasNextPage` and `endCursor`, at most 250 per page, at most 25,000 objects deep. REST: cursor-based through the `Link` response header; page numbers were deprecated in 2019-07 | <https://shopify.dev/docs/api/usage/pagination-graphql>, REST rate limits page |
| Bulk read and write | Asynchronous bulk operations in GraphQL Admin, JSONL result, no cost or rate limit, five concurrent bulk queries per app and shop | bulk operations page |
| Error model, GraphQL | Three levels. HTTP status for transport and shop state (402 frozen, 403 fraudulent shop, 423 locked, 5xx). Top-level `errors[]` with `extensions.code` in a 200 response: `THROTTLED`, `ACCESS_DENIED`, `SHOP_INACTIVE`, `INTERNAL_SERVER_ERROR`, `MAX_COST_EXCEEDED`. Per-mutation `userErrors { field message }` in the payload for input problems; the field name varies by mutation. Success means no top-level error and an empty error field | <https://shopify.dev/docs/api/admin-graphql>, response codes page |
| Error model, REST | HTTP status (401, 402, 403 missing scope, 404, 422 validation, 423, 429, 5xx) with `errors` or `error` in the body, as a string, a list or an object | response codes page, REST reference |
| Webhook signature | Header `X-Shopify-Hmac-SHA256`: base64 of HMAC-SHA256 over the raw request body with the app's client secret. HTTPS deliveries only; Pub/Sub and EventBridge are not signed this way. After a secret rotation the old secret can be in use for up to an hour | <https://shopify.dev/docs/apps/build/webhooks/verify-deliveries> |
| Webhook delivery | Answer 2xx within 5 seconds (1 second to connect). Eight retries over 4 hours, then a subscription created through the API is deleted. Duplicates are possible: de-duplicate on `X-Shopify-Webhook-Id`; `X-Shopify-Event-Id` links deliveries of one event. Payload version in `X-Shopify-Api-Version` | same page, REST versioning page |
| Idempotency | No general header. Per mutation: either an `idempotencyKey` input field (for example `subscriptionBillingAttemptCreate`) or the directive `@idempotent(key: "…")` (for example `inventoryAdjustQuantities`, required there from 2026-04 per `02-service-logic.md`). A UUID is recommended. REST has its own idempotency guide, not read | <https://shopify.dev/docs/api/usage/idempotent-requests> |
| Machine-readable schema | GraphQL introspection for Admin and Storefront (3,708 and 421 types). None found for REST or for webhook payloads | section 1 |

## 8. How the numbers were produced

Scripts are in my scratch directory `/private/tmp/claude-501/-Users-ryankim-Workspace-etc-ryanium-proj-ryan-shopify-connector-java/c73d1afd-49ee-47dd-94b4-b89ed6dece08/scratchpad/`. It belongs to this session and can disappear; copy the files if the design Task should reuse them.

| File | Purpose |
| - | - |
| `count.py`, `count-out.json`, `show.py` | Type and operation counts for the ten saved schemas, version differences, coverage by name and by domain |
| `gen.py`, `gen-out/` | The throwaway type emitter and the cost estimate of sections 4.3 and 5.4 |
| `scan.py` | File lists and feature strings in the SDK sources (section 6) |
| `md.py`, `kb.py` | Reading saved web pages; a search of `~/kb`, which has no entry for this repository or for GraphQL code generation |

Each was run as `python3 -I <path>`. Web pages were read on 2026-12-09 through a scraping tool; several were served from its cache of 2026-12-06 to 2026-12-08.

## Not verified

- **No generator other than `gen.py` was run.** Every statement about DGS codegen, Apollo Kotlin, graphql-java-codegen and graphql-java-generator on this schema (run time, memory, output size, compile time, whether the result compiles) is open. Gradle 9 and Java 17 support of each tool is not established beyond what the table says.
- **The output of `gen.py` was not compiled.**
- **From memory, not from a page read today:** the licences of DGS codegen, graphql-java-codegen, Apollo Kotlin and graphql-java-generator; what graphql-java-codegen and graphql-java-generator generate and that they use Jackson; that Apollo Kotlin generates per-operation models with its own JSON layer and no class per schema type; how `graphql_java_gen` represents unions; the JVM limit of 255 method parameters; the mutation names `appSubscriptionCreate` and `appPurchaseOneTimeCreate`; that bulk JSONL lines link to parents by a parent ID field.
- **DGS unions and interfaces:** the `@JsonTypeInfo` on `__typename` is taken from the search excerpt of issue 490, not from generated code or the issue page.
- **REST:** the complete list of REST resources in 2026-10 was not obtained (section 3.2). That no OpenAPI document exists for the REST Admin API is "none found", not a statement by Shopify. The partner blog post and community threads on the REST timeline were read as search summaries only. The REST idempotency and REST pagination pages were not opened.
- **Other APIs:** the Customer Account, Partner and Payments Apps schemas were not introspected and their sizes are unknown. Whether shopify.dev offers the same introspection proxy for them as for Admin and Storefront was not tried. App Events API, ShopifyQL, Shop API and Multipass were not looked at. Customer Account API rate limits are one line from the limits page.
- **Coverage numbers** are name matches by a regular-expression scan, not a parse of the Java or GraphQL sources. Document count differs from the earlier report by 14 (section 2.1). The domain grouping is by first word of the name; "285 checkout branding types" is my reading of that group and was not counted separately.
- **Cost estimates** in section 5.4 follow the published default rules. Shopify sets some field costs by hand and says running a query is the only way to know its cost. None was run.
- **Webhook topic strings:** that the enum name maps mechanically to the header string for all 234 topics was not checked.
- **Client credentials grant:** only its token lifetime was read, not its eligibility rules. The expiring-token dates are from the access tokens page as scraped today.
- **Storefront rate limits and error codes** were read only as matching lines of the page, not the whole page.
- **Bulk mutations:** concurrency and file size limits were not read.
- **Nothing was run against a Shopify store.**
