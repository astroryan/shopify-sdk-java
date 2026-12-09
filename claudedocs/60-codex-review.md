Use isolated test stores for reads, with webhook handlers disabled and disposable store data for any subsequent write trials. Hold the 2.0.0 release. The most serious defect is that enabling unsigned SHOPLINE Asia deliveries lets an unauthenticated request replace a merchant’s stored API credential through the starter’s built-in handler.

## Critical


**Unsigned SHOPLINE Asia deliveries can replace a merchant credential. Confirmed by reading** `shopline-asia/.../webhook/ShoplineAsiaWebhookVerifier.java:114–131`, `spring-boot-starter/.../shoplineasia/ShoplineAsiaAutoConfiguration.java:79–84`, `shopline-asia/.../auth/ShoplineAsiaAuth.java:220–237`. With the webhook endpoint and unsigned staff-token mode enabled, the merchant identifier is the only check on unsigned business events. A token-creation event enters the same verified-delivery path as a signed event. The built-in handler persists its supplied credential under that merchant before application handlers run. This can disable the integration or redirect future calls to data accessible under a different grant. Require authenticated provenance for all credential lifecycle events, expose unsigned events through a distinct untrusted interface, and require atomic compare-and-delete for revocation. Keep the unsigned handshake separate.


**Raw Shopify GraphQL can repeat an unkeyed mutation after 5xx. Confirmed by reading** `core/.../http/GraphQlOperationInspector.java:24–30,89–96`. The classifier treats a token named idempotencyKey followed by a colon anywhere below the root as evidence of idempotency. A selection alias of that name on an ordinary create mutation is sufficient. It also accepts literal null or an empty string as a key and treats one keyed root field as protecting all the other writes in the document. If processing succeeds but the response is 502, the create can run twice. Default raw mutations to unsafe, or validate every executed root mutation against its schema and require a real key on each. Cover aliases, literals and mixed root selections.

## High


**Credentialed writes follow redirects. Confirmed by reading** `core/.../http/ReactorNettyHttpTransport.java:62`, `shopify/.../Shopify.java:46`. A 307/308 redirects the method and payload outside the executor. The transport enables redirects globally and imposes no origin restriction. Shopify's custom access-token header also falls outside Reactor Netty's standard sensitive-header list. Disable automatic redirects for authenticated calls. Test that a redirect produces no second request and that the destination receives no credentials.

**An empty Cafe24 key authenticates an empty header. Confirmed by reading** `cafe24/.../webhook/Cafe24WebhookVerifier.java:63`, `Cafe24App.java:27`. The app accepts an empty configured key and the verifier checks only for null before comparing bytes. Reject blank configuration and blank headers. Even with a strong key Cafe24 authenticates possession of the key alone. Expose the assurance level to generic handlers since the return type is the same as for signed bodies.

**Shopify updates whichever fulfillment ID is supplied. Confirmed by reading** `shopify/.../ShopifyFulfillmentOperations.java:157–179`. For order A paired with a fulfillment of order B, complete tracking details go straight to the mutation against B, including the requested notification. Partial updates also skip the parent check. Read and compare the owning order before mutating and cover mismatched parents with a no-write assertion.

**Both Shopify inventory mutations omit a field required on the wire. Confirmed by reading** `shopify/.../ShopifyInventoryOperations.java:76–79,100–103` and `shopify/spec/admin-2026-10.json:1757,1785`. The stored descriptions explicitly require the key changeFromQuantity, even when null. The adapter supplies neither an expected quantity nor an explicit null. A documented server rejects an ordinary set or adjustment before applying it. Preserve explicit null separately from omission or supply a caller-approved expected quantity. Assert actual serialized key presence in both positive wire fixtures.

**A shop currency change invalidates the money guard. Confirmed by reading** `shopify/.../Shopify.java:159–164` and `ShopifyVariantOperations.java:95`. After a successful USD lookup, change the store to EUR. The same SDK runtime can approve USD 100 indefinitely and send the bare amount 100 to a store now pricing in EUR. The owner approved one lookup per store, so this is a limitation of that decision as well as of the guard. SHOPLINE global, Asia and Cafe24 also retain successful facts indefinitely in ShoplineGlobalAdapter.java:63, ShoplineAsiaAdapter.java:55 and Cafe24Adapter.java:63. Revalidate currency for writes and document the residual race when the upstream mutation accepts only an amount.

**Concurrent deletion or reauthorization can lose to an old refresh. Confirmed by reading** `core/.../auth/InMemoryTokenStore.java:44–46`. If a refresh starts, then an uninstall deletes the grant, completion of the old refresh recreates it. A newer authorization saved during the refresh can likewise be overwritten. Serialize save/delete with refresh or conditionally replace only the original token and return the current state on conflict.


**Shopify can silently ship a subset of requested lines. Confirmed by reading** `shopify/.../ShopifyFulfillmentOperations.java:110–145`. A request for all remaining units of two lines can name one valid line and one absent or already exhausted line. The unlimited sentinel stays in the map for both. Once any line is chosen, the validation accepts both, so it ships only the valid line and may notify the customer. Track per-line matches separately from remaining quantity and fail before the mutation if any requested line was unfulfilled.


**Credentials are exposed by diagnostic objects. Confirmed by reading** `core/.../http/HttpCall.java:17`, `core/.../webhook/WebhookRequest.java:14`, `core/.../http/ApiCallExecutor.java:124–139`. Both records inherit Java's field-printing toString. Logging an authorized call reveals token headers, and logging an Asia refresh URI includes its client secret and refresh token (ShoplineAsiaAuth.java:200–205). A logged Cafe24 WebhookRequest reveals the shared key. Every response header also reaches listeners, including Set-Cookie if returned. The generated OpenAPI POJO toString also includes every field (commercePojo.mustache:50), including passwords in CreateACustomerBodyCustomer and access tokens in CreateAnAccessTokenResponseStorefrontAccessToken. Provide redacted representations and allowlist diagnostic headers.


**Asia OAuth accepts an uncorrelated callback. Confirmed by reading** `shopline-asia/.../auth/ShoplineAsiaAuth.java:126–136,159–163`. Even when the application supplies an expected state, a missing state is accepted. The discover-the-merchant overload then saves a grant for whichever merchant the exchange names. Require a matching nonblank nonce when one was supplied. If the provider omits state, require another authenticated, session-bound correlation mechanism before linking a grant.

## Medium


**Asia signs one representation and exposes another. Confirmed by reading** `shopline-asia/.../webhook/ShoplineAsiaCanonicalJson.java:73–98` and `ShoplineAsiaWebhookVerifier.java:131`. Duplicate keys collapse to the last member for verification while consumers get the original bytes. A first-key-wins consumer can interpret a different value. Conversely JavaScript stringifies 10.0 as 10 and integer-like keys in numeric order, whereas this class preserves numeric spelling and sorts keys lexically. Reject duplicate keys, verify vendor test vectors including numeric edge cases, and hand the authenticated parsed representation to consumers.

**Unbounded buffering before verification. Confirmed by reading** `spring-boot-starter/.../webhook/WebhookController.java:74`. Concurrent large deliveries to an enabled platform allocate entire bodies before the verifier runs. Enforce a configurable streaming limit including chunked requests and return 413 on overflow. The outbound transport similarly aggregates decompressed responses in `ReactorNettyHttpTransport.java:82`.

**Refresh success is observable before durable storage succeeds. Confirmed by reading** `core/.../auth/AccessTokenProvider.java:78–83`. A Cafe24 exchange can rotate the pair successfully and a database save can then fail. Observers already received REFRESHED, while the last durable pair may now be unusable. Emit the success event after commit and distinguish a failed persistence of an already rotated grant from a rejected exchange.

**Token refill can count elapsed time twice. Confirmed by reading** `core/.../http/LeakyBucketThrottle.java:259–272`. Two callers can read the same old refill time; the second can read the first caller's updated token count before either advances the clock and add the elapsed permits again. Atomically update timestamp and tokens as a pair. Reject nonpositive acquisition counts and invalid refill rates at the boundary.

**Normalisation can change the wire media type. Confirmed by reading** `build-logic/.../openapi/CommonRules.java:154–160`. The first media key containing “json” wins and is rewritten as application/json. A merge-patch or vendor JSON operation can acquire an incompatible Content-Type or lose a second, differently shaped JSON schema. Preserve the actual media type or fail generation on ambiguity.

**Release automation still targets the old publication. Confirmed by reading** `.github/workflows/ci.yml:141,183,233` and `scripts/deploy-maven-central.sh:36,67`. The workflow derives a version from the old file convention and calls the former Shopify publication task. Its release notes instruct users to install the old coordinate. Update all six module coordinates and exercise publication metadata validation without uploading.


**Create success can identify the wrong variant or silently skip requested data. Confirmed by reading** `shopline-asia/.../ShoplineAsiaVariantOperations.java:113–118` and `cafe24/.../Cafe24CommerceClient.java:379–389`. If the Asia service returns translated or reordered option values, the fallback returns the final variant irrespective of its identity. On Cafe24, a create with SKU followed by a read containing zero or several variants is reported successful without writing the SKU. Surface an explicit partial-result error with the created product ID and reconcile before allowing a retry.


**GraphQL one-of and OpenAPI requiredness can disappear at the Java boundary. Confirmed by reading** `build-logic/.../graphql/ClientGenerator.java:270–301`, `build-logic/src/main/resources/openapi/templates/commercePojo.mustache:20–24` and `api.mustache:126–138`. The generated GraphQL builder documents exactly one field but accepts zero or two. A generated request checks path parameters, while required JSON members and query values can remain null. A docs-derived type mistake can cause a remote rejection or deserialization error after a successful write. Validate required and one-of inputs at construction, preserve absent versus explicit null, and test sample wire documents independently of the generator.


**Verified deliveries retain mutable body bytes. Confirmed by reading** `core/.../webhook/WebhookRequest.java:17`, `shopify/.../webhook/ShopifyWebhookVerifier.java:71,92,107`, `spring-boot-starter/.../webhook/WebhookController.java:89`. Shopify keeps the original array and exposes it through the record accessor. A handler modifying the array changes what a later handler deserializes from the same verified event. Snapshot the input before verification and expose a defensive copy or immutable parsed view.

## Low


**Worker permissions travel with the repository. Confirmed by reading** `.claude/settings.json:1`. A checkout carries worker-specific tool approvals into later developer sessions. Remove the tracked settings before merge.

## Write-path inspection

File references use the module and unique class name; Java source paths are abbreviated. Entries describe code paths reviewed. A wire switch shows the instruction sent, while the platform's actual accounting, stock, or messaging effect still requires a test store.

| Operation | Shopify | SHOPLINE global | SHOPLINE Asia | Cafe24 |
|---|---|---|---|---|
| Product create/update | productSet create with nested variants and shop currency check | One product POST, optional nested variants. Updates omit null tags and send an explicit empty list | Create rejects multiple variants before store facts. Translations depend on store language | Shop 1 create restriction. POST, readback and possible SKU write can partially complete. Scoped updates carry shop_no |
| Variant create/update | Bulk mutation scoped to product. Currency guard precedes write | Reads option names and checks update's parent before write | Create result guesses identity. Synthetic variant ID equal to product ID selects product-wide updates | Create is capability-gated. Update derives an additional amount from current product price, leaving a concurrent base-price-change race |
| Inventory set/adjust | Reads variant parent/item and uses a key on each mutation. Both omit mandatory CAS input | Validates location and parent before absolute/delta write | Rejects a location, distinguishes replace versus delta; equal variant/product IDs route to product quantity | Rejects locations; sends quantity or quantity_delta with the shop selection |
| Cancel | Explicit original-payment refund and notify booleans, asynchronous job | Explicit Manual versus OriginalPayment Refund and email flag | Explicit refund_order and mail_notify flags. Restocking is a declared side effect | Explicit payment_gateway_cancel and restock choice. Notify true refused. Readback failure can follow a committed cancel |
| Fulfillment create/tracking | Incomplete line selection and unchecked parent as above | Scopes create/update by order; notification on create is explicit, update refuses true | Whole order only, notification explicit. Tracking then status are two non-atomic writes, disclosed by the capability | Carrier extension, whole-item selection, shop scope; rejects URL and notification |
| Customer create/update | Optional input fields; customer creation and tracking use separate mutation types | Rejects address replacement on update. No notification switch in the inspected create body | Explicit false by default for welcome message; refuses whole-address-list replacement on update | Create and update capability-gated before sending |
| Webhook subscribe | Checks address and maps topic to subscription mutation | Validates address and calls typed REST endpoint | Rejects unknown or unmappable topic before create | Unsupported before network |

## Coverage at 9d474f2

| Area | Coverage | What checked out or remains open |
|---|---|---|
| 1. Money and data | Partial, all requested write families traced above | Cancellation defaults and Asia welcome switches encode the requested intent. Payment-provider behavior and email delivery unverified. No live transactions. |
| 2. Retry and replay | Partial, core executor, REST template, raw/generated GraphQL, transport bytecode and socket tests | Executor preserves transport causes, has a bounded 401 refresh path, and delegates ordinary backoff. Generated REST GET/HEAD are safe by default. RetryPolicy.java:34–46 stops after three retries and declines a Retry-After above 30 seconds, so “always” excludes both cases. Reactor Netty 1.2.18 HttpObserver disables reset retry when operations report headers sent. The socket tests count fully received requests, not attempted connections, and exercise no redirect. Connection reacquisition before headers is still enabled. Use disableRetry(true) for strict policy ownership. |
| 3. Auth | Partial, in-memory store, Cafe24 rotation, both SHOPLINE auth implementations, Shopify token tests | Concurrent subscribers share the in-process refresh. An exchange error skips the token put; a durable write failure after remote rotation is a different failure. Global signer uses ordered GET pairs and the exact POST body plus timestamp. No distributed store or live provider tested. |
| 4. Webhooks | Partial, all four verifiers and servlet dispatch | Shopify and global HMAC the raw bytes and compare in constant time. Cafe24 documents its static key. Handshake returns before business handlers. Authenticated body and tenant/topic header provenance are separate; the Shopify/global body MAC does not bind those routing headers. |
| 5. Contract consistency | Partial, inventory contract, fulfillment parent checks, variant identity, capability gates | InventoryContract asserts returned and reread quantities. Rehearsed responses can make both pass with an invalid Shopify mutation. The inventory-set/04-request.json fixture and exact variables assertion in ShopifyAdapterWireTest.java:183–185 encode the missing CAS field as success. ShoplineAsiaCanonicalJsonTest.java:37 also asserts that 10.0 keeps its spelling, contrary to JSON.stringify. |
| 6. Concurrency and resources | Partial, pool limits, delays, token store, allocation and response handling | Pool limits 100 connections and 500 pending acquisitions per pool, with a 45-second acquisition timeout. Throttle waits have deadlines. Per-store throttle map has no removal. No stress testing. |
| 7. Generation | Partial, both generators, common rules, template inputs, enum handling | Duplicated operation IDs fail early. OpenAPI unknown enum values map to UNKNOWN_TO_SDK and lose their raw value. Money inputs mapped to BigDecimal can be serialized as strings. GraphQL unknown union members retain the raw JSON. SpecNormaliserTest.java:370–373 checks repeated application gives byte-identical output for a fixture. No exhaustive schema validation or cross-machine determinism test. |
| 8. Starter | Partial, auto-configuration conditions, dependencies, legacy hint | Platform dependencies are compileOnly with per-platform class guards. Shared beans require an active platform, endpoint requires servlet plus opt-in, mapper is a nondefault candidate, legacy hint examines property names. CommerceAutoConfigurationTest.java:140,161 checks Cafe24-only and Shopify-only classpaths. No application-wide scheduling activation found. |
| 9. Tests | Partial, ledger samples below, mock server and contract assertions | Wall-clock lower bounds remain. API-specific money movement cannot be established by generated fixtures. |
| 10. Build and release | Partial, six module declarations, publishing convention, CI, deployment script, added-lines credential scan | All four platforms and the starter depend on core. Core excludes test-fixture variants from publication. Known token-format scan found zero added Shopify/GitHub/AWS-key/private-key-marker matches. It does not detect arbitrary opaque credentials. Inspected the six binary jars. None contained a spec or fixture directory, test directory, PEM, P12, JKS or environment file by entry name. Published POM resolution was not exercised. No upload or publication task ran. |

## Legacy test sample

Ledger references are line numbers in claudedocs/41-shopify-test-ledger.md. The comparison is between the named behaviour and the assertions in the replacement.

| Ledger row | Same wire behaviour? | Evidence |
|---|---|---|
| 65, authorization URL | Yes for the new URL shape | ShopifyAuthTest:47 asserts exact path and query including state, scope and redirect. |
| 66, null callback parameters | No | Old ShopifyOAuthTest.testRejectNullParameters exercises null inputs; ShopifyAuthTest:74 exercises forged signature, wrong state and wrong shop. |
| 67, invalid HMAC | Yes | Same replacement checks refusal and zero requests. |
| 69, exchange code | Yes for exchange, with new expiring-token parameters | ShopifyAuthTest:62–70 checks form, endpoint, rotated pair and persistence. |
| 72, valid callback HMAC | Indirectly | A signed callback reaches the exchange; it does not independently verify every canonicalisation case. |
| 78, Admin query | Yes | ShopifyAdminClientTest:48 records the token, versioned endpoint and generated body, then checks the response. |
| 79, Storefront query | Yes | ShopifyStorefrontClientTest:36–42 checks body and public header and excludes the Admin token. |
| 80, configured Storefront version | Partial | Same test checks the fixed release version. Legacy selectable version behaviour is gone. |
| 86, 429 replay | Yes | ShopifyReplayTest compares both request bodies and checks two arrivals. |
| 87, ordinary GraphQL error | Yes for the sampled errors | ShopifyReplayTest checks three error cases and a total of three arrivals. |
| 88, persistent throttle | Yes | Checks four arrivals, final RATE_LIMITED and THROTTLED. |
| 89, Retry-After delay | Partial | Replacement has a real-time 450 ms lower bound; extra unrelated latency can satisfy it. |
| 90, missing mutation key | Yes for generated calls only | Null, empty and blank keys produce three 502s in three sends. Raw-document classification is independently defective. |

Dropped rows 68, 113, 115–116, 118, 171–172, 174, 215, 227, 241, 251, 253–254, 274–278, 285, 294, 305, 307, 311, 318, 321, 328–329, 353 and 394 were reviewed as a group. The retired REST billing, tracking, price-rule, stock and metafield payloads have no corresponding per-resource wire guarantee in the generic REST API. Alternate-version and removed deprecated method calls likewise have no equivalent assertion. Dropping socket smoke tests does not remove the request assertions above. Two explanations deserve correction: the starter currently *does* expose a named, replaceable mapper (CommerceAutoConfiguration.java:75–80), and removing the legacy unverified processing method does not prove every new handler receives authenticated events.

## Reproduced tests

- The requested parallel `./gradlew clean build integrationTest --rerun-tasks` failed when the Gradle daemon disappeared during compilation after schema generation. The daemon output did not establish the cause.
- A serial recovery build succeeded in 1m 7s with cached test outputs. A subsequent `./gradlew --max-workers=1 --no-build-cache clean build integrationTest --rerun-tasks` succeeded in 3m 1s, with 99 tasks executed and one up-to-date. Fresh JUnit XML recorded **951 tests, 943 passed, eight skipped, zero failures and zero errors**. This total includes 23 tests inside build-logic's nested generated-client functional fixtures.
- XML totals before the isolated reruns were core 278, Shopify 155, global 148, Asia 130, Cafe24 115, starter 56, generated OpenAPI client test module eight, build-logic 38 and nested fixtures 23. The two missing-required-extension scenarios were skipped apiece for Shopify, global, Asia and the fake adapter. Cafe24 exercised its required-extension paths.
- Six additional independent executions of ShopifyAdminClientTest.aThrottledResponseIsSentAgain passed, each with exactly two counted requests. Its fixtures are one HTTP 200 GraphQL throttle and one success, with a nonexpiring token and a fresh MockWebServer. Neither that sequence nor the bounded reset tests explain the historic third request. The count alone cannot establish duplicate processing: MockShopify.java:87–103 captures both the request line and any mock read failure for the next occurrence. No historical request trace was available to distinguish these cases.
- These results cover documentation and mock-server behaviour. No store was contacted and no actual refund, stock adjustment, notification or token rotation was attempted.
