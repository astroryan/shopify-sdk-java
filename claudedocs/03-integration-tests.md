# 03 — Integration tests for Shopify API 2026-10

Task 3 of 3 for `io.github.astroryan:shopify-spring-sdk`, branch `feature/shopify-api-refresh`, done on 2026-12-08.
It builds on `claudedocs/01-spec-dto-audit.md` and `claudedocs/02-service-logic.md`. I committed, pushed and published nothing.

**These tests use a mock server (OkHttp MockWebServer). Nothing was verified against a real Shopify store.**
The response fixtures are written by hand from the introspected 2026-10 schema and the shopify.dev reference; they
are not recorded Shopify responses. A passing test shows that the SDK sends the request I expect and reads the
response I wrote. It does not show that Shopify accepts the request or answers in that shape.

> **Current state: section 9 (Follow-up).** The owner decided the open defects D-open-1 to D-open-4, and they are
> handled there. Both test tasks and `./gradlew build` now end with BUILD SUCCESSFUL: `test` 113 passed,
> `integrationTest` 117 passed, none failed or skipped. Sections 1 to 8 describe the state before that.

## 1. Result in short

| Command (`--rerun-tasks`) | Before | After |
| - | - | - |
| `./gradlew test` | 85 tests: 85 passed, 0 failed, 0 skipped (16 classes) | 100 tests: 99 passed, **1 failed**, 0 skipped (19 classes) |
| `./gradlew integrationTest` | 5 tests: 1 passed, 0 failed, **4 skipped** (2 classes) | 101 tests: 99 passed, **2 failed**, 0 skipped (20 classes) |

- **Both tasks end with `BUILD FAILED`.** The three failing tests are open defects in production code that I did
  not fix, because the fix is a design decision (section 5.2). The task said to leave such a test failing.
- **No skipped test remains.** No test has `@Disabled`, and the tag `integration-disabled` is used by no class.
  Before, 8 more tests in 3 classes had that tag and ran in neither task.
- **Production defects found: 12.** Fixed: 5 (section 5.1, which also lists one change made for testability).
  Left open: 7 (section 5.2), 3 of them with a failing test.
- **Risk R2 of Task 2 is confirmed and fixed:** Spring Boot 3 did not load the SDK's auto-configuration.
- Task 2's GraphQL validator after my production changes:
  `documents=279 withErrors=2 withDeprecations=59 unparsed=0 dynamic=1 files=59` (unchanged; the 2 are the legacy
  collection documents).

## 2. Before: why tests were skipped or did not test anything

Baseline run before any change: `./gradlew test integrationTest --rerun-tasks --continue`. The counts are from the
result XML files of that run. The Gradle daemon disappeared at the very end of it, after both tasks had written
their results ("Gradle build daemon disappeared unexpectedly"); that happened once and not in any later run.

| Test class | State before | Cause found |
| - | - | - |
| `ShopifyApiMockIntegrationTest` (4 tests) | Skipped: class-level `@Disabled("Temporarily disabled due to environment-specific failures")` | Not the environment. With `@Disabled` removed, 3 of 4 failed: (1) "fetch products via GraphQL" built its mock JSON wrongly, `edges` was an object and not an array; (2) "fetch orders via REST" stubbed `restClient.get(..)`, but the service calls `restClient.getOrders(..)`, so the mock returned `null`; behind that is a real defect (D-open-2); (3) "handle GraphQL errors" returned a response with `errors` from the mocked client, but the real client throws, and the service never looks at `errors`. |
| `ShopifyApiIntegrationTest` (5 tests) | Never ran: tag `integration-disabled` | All 5 timed out after 5 seconds. They used `mockWebServer.getHostName()` (`localhost`) as shop, and resolving that name through Reactor Netty takes about 30 seconds on this macOS machine (the log: `Unable to load io.netty.resolver.dns.macos.MacOSDnsServerAddressStreamProvider`). The same call made `MockWebServerTest` take 30 seconds while passing. Its REST assertions also compared an `ID` with a `Long` and a `MoneyScalar` with a `BigDecimal`, which can never be equal. |
| `BaseIntegrationTest`, `SimpleApiIntegrationTest` (2 tests) | Never ran: tag `integration-disabled` (inherited) | The context only started with `MockWebServerTestConfiguration`, which replaced the REST client, the HTTP configuration, the session store and two more beans. "Should connect to MockWebServer" queued a response and asserted that no request had been made: it tested nothing of the SDK. |
| `SimplifiedShopifyIntegrationTest` (1 test) | Never ran: tag `integration-disabled` | Nothing wrong with the test; it uses a mock client and passes. |
| `OrderServiceTest` "Should handle GraphQL errors gracefully" | Passed for the wrong reason | The mocked client returned a response without data; the service returned `null` from `Mono.map`, and the expected `RuntimeException` was Reactor's `NullPointerException`. |

Where the earlier reports differ from what I found:

- Task 1 and Task 2 call the 4 skipped tests "not checked". The causes are above.
- Task 2, section 5: "Both [ObjectMapper beans] are now the same mapper". That holds only when the application
  scans `com.shopify.sdk`. In an auto-configured application the SDK gets Spring Boot's mapper (D-open-1).
- Task 2, section 10: the new tests prove "the version in Admin, Storefront and REST URLs". For Storefront that was
  proved for `StorefrontGraphQLClient` with a mock. `ShopifyGraphQLClient.storefrontQuery` sent its requests to a
  wrong path (D-fixed-2).
- `src/test/java/com/shopify/sdk/contract/` exists and is empty, as the task says. I left it.

## 3. What changed in the tests

### 3.1 Infrastructure

- **`BaseIntegrationTest`** (rewritten, tag `integration`). Starts an application with `@EnableAutoConfiguration`
  only, no component scanning of `com.shopify.sdk`, so every SDK bean comes from `ShopifyAutoConfiguration` as in a
  consumer's application. The HTTP clients are the SDK's own. One MockWebServer per test; the shop argument is
  `127.0.0.1:<port>`. Helpers: `enqueueFixture`, `takeAdminGraphQLRequest` (asserts POST, the path
  `/admin/api/2026-10/graphql.json` and the token header for every GraphQL request), `query` (document with
  whitespace collapsed).
- **`config/MockWebServerTestConfiguration.java` is deleted.** It was the anonymous `RestClient` that built its own
  URL with `/admin/api/2024-01`. Nothing uses a replacement client now; `SimpleApiIntegrationTest` asserts that the
  `RestClient` bean is exactly `RestClientImpl`.
- **Fixtures:** 61 JSON files under `src/test/resources/fixtures` (`admin-graphql/<domain>`, `admin-graphql/errors`,
  `storefront`, `rest`).
- **No dependency added. `build.gradle` is unchanged**, and so is the version number. The dependency update of
  Task 1 needed no change in the tests: the `okhttp3.mockwebserver` API of OkHttp 5.5.1 is the one the tests use.
  `@MockBean` (deprecated for removal) is replaced by `@MockitoBean` in `ShopifyApiMockIntegrationTest`.
- **`TEST_SETUP.md`** now describes MockWebServer (it said WireMock), the fixtures, how to run one class, and the
  three failing tests. It no longer says that environment variables run the integration tests against a real store:
  no test reads them.

### 3.2 Evidence that the fixtures have the 2026-10 shape

I wrote `fixtures.py`: every key under `data` of a fixture must be a field of the schema type at that place, every
enum value a value of the enum, and a non-null field must not be null. Run against Task 1's introspection files:

```
fixtures checked=51 withProblems=0 skipped=10 schema=2026-10
```

The 10 skipped files are the 6 REST fixtures and the 4 top-level `errors` responses, for which the schema says
nothing. The script is at
`/private/tmp/claude-501/-Users-ryankim-Workspace-etc-ryanium-proj-ryan-shopify-connector-java/22606ac0-3ab8-4746-bf96-778fe1d1d224/scratchpad/tools/fixtures.py`.
That directory belongs to this session and can disappear. The check does not know aliases, and it cannot tell
whether Shopify really returns a value such as `"numberOfOrders": "25"` as a string (I took that from the scalar
type `UnsignedInt64`).

### 3.3 New and changed test classes

Integration tests (`./gradlew integrationTest`), all through `ShopifyApi` and the real HTTP clients unless noted:

| Class | Tests | What it proves |
| - | - | - |
| `ShopifyApiIntegrationTest` (rewritten) | 5 | Admin GraphQL goes to `/admin/api/2026-10/graphql.json` with `X-Shopify-Access-Token`, JSON content type and a user agent; REST goes to `/admin/api/2026-10/orders.json` with one version prefix and its query parameters; a 429 with `Retry-After: 0.3` is retried after that time; top-level `errors` become `ShopifyGraphQLException` with message, location and extensions, without a retry; a response slower than the client timeout ends in an error. |
| `StorefrontIntegrationTest` (new) | 3 | `ShopifyGraphQLClient.storefrontQuery` and `StorefrontGraphQLClient` both post to `/api/2026-10/graphql.json` with `Shopify-Storefront-Private-Token` and without the Admin token header; `StorefrontShopService` maps brand images from `MediaImage.image`. |
| `ThrottlingIntegrationTest` (new) | 12 | `THROTTLED` with `extensions.cost` is retried after `(requested − available) / restoreRate` (0.4 s measured between 0.35 and 0.95 s) with the same request; without cost data after 1 s; after 3 retries the `THROTTLED` error is reported (4 requests); `MAX_COST_EXCEEDED` and `INTERNAL_SERVER_ERROR` in a 200 response are not retried; GraphQL 429 with and without `Retry-After`; GraphQL 502 is retried after 1 s; REST 429 with `Retry-After` (also for a POST), without it (1 s), and given up after 3 retries as `ShopifyApiException`; REST 503 is not retried. |
| `ProductIntegrationTest` (new) | 6 | `productCreate(product: ProductCreateInput!)` and `productUpdate(product: ProductUpdateInput!)`: no `input`, no `description`, no `collectionsToLeave` on create, no `giftCard` on update, unset fields not sent; the product fixture with `status: UNLISTED`, `variantsCount` and the deprecated `totalVariants`; **cursor pagination** over two pages (`after` absent, then the end cursor of page 1); `userErrors` → `ShopifyApiException`; `productDelete`. |
| `InventoryIntegrationTest` (new) | 8 | `inventoryAdjustQuantities(input:) @idempotent(key:)` with a UUID key, `changeFromQuantity` sent as a number or as explicit `null`; a new key per call; `userErrors` with `code`; the deprecated `adjustInventoryQuantity` sends two requests (level lookup, then adjust); `location.inventoryLevels` with named quantities and a cursor; inventory item with `unitCost` and harmonized system codes as a connection; REST `adjust.json` with `available_adjustment`; REST item update with PUT and snake_case. |
| `OrderIntegrationTest` (new) | 5 | `getOrder` selects `displayFinancialStatus`, `displayFulfillmentStatus`, `number`, `isGiftCard` and the `*Set` money bags and none of the removed fields; the order fixture fills the new fields, the deprecated scalars and the line item connection, and leaves `financialStatus`, `fulfillmentStatus`, `orderNumber`, `giftCard` null; enum values `DECLINED`, `REQUEST_DECLINED`; `orderCancel` with `reason`, `restock`, `refundMethod`, `staffNote`, returning the job; `orderCancelUserErrors` → exception; the deprecated `cancelOrder` sends the mutation with `OTHER` and the text as staff note, then reads the order. |
| `FulfillmentIntegrationTest` (new) | 6 | Fulfillment order query with sub-selections and its response; fulfillment orders of an order with a cursor; `fulfillmentCreate` and `fulfillmentTrackingInfoUpdate` (not the `V2` mutations) with their variables; `userErrors`; REST `fulfillments/{id}/update_tracking.json` with `tracking_info`, and the lowercase REST status read into `FulfillmentStatus`. |
| `CustomerIntegrationTest` (new) | 7 | Customer fixture: `numberOfOrders` (a string on the wire), `amountSpent` as `MoneyV2`, `defaultEmailAddress`, `defaultPhoneNumber`, and the deprecated `email`, `phone`, consent objects and `addresses`; no `ordersCount` in any query; list with cursor; `customerCreate` without `addresses`; `userErrors`; `customerMerge` reads `resultingCustomerId` and the job; `customerAddressUpdate` and `customerAddressDelete` with `customerId`, reading `address`. |
| `DiscountIntegrationTest` (new) | 4 | `discountCodeBasicCreate` sends `context` and no `customerSelection`; the response through the `DiscountCodeBasic` fragment; `userErrors` → exception; `discountCodeDelete`; REST price rule update with PUT at `/admin/api/2026-10/price_rules/{id}.json` and snake_case body. |
| `MetafieldIntegrationTest` (new) | 6 | The `... on HasMetafields` query returns nodes; `type` read from `single_line_text_field` and `list.product_reference`, an unknown type as `null`; `metafieldsSet` sends the lowercase type and no `description`; `userErrors`; `metafieldsDelete` by owner, namespace and key; the deprecated delete by ID sends lookup, then delete; REST update with PUT. |
| `WebhookIntegrationTest` (new) | 7 | Subscription with `uri` and `apiVersion { handle displayName supported }`; list with cursor; create sends a `callbackUrl` as `uri` and neither `callbackUrl`, `privateMetafieldNamespaces` nor an unset `name`; update with `uri`, `filter`, `name`; `userErrors`; a signed delivery of the topic `returns/approve` (added by Task 2) is parsed with API version `2026-10`. **1 fails:** a delivery with a wrong HMAC is accepted (D-open-3). |
| `BillingIntegrationTest` (new) | 7 | `appSubscriptionCreate` with `AppSubscriptionLineItemInput` (`appRecurringPricingDetails`, `appUsagePricingDetails`, `monthly` sent as `EVERY_30_DAYS`) and the `confirmationUrl` in the result; `userErrors` of create and of `appUsageRecordCreate`; usage record with a UUID `idempotencyKey`, and **the same key when the request is retried** after `THROTTLED`; `allSubscriptions` mapped to the flat DTO, `ACTIVE` and `CANCELLED` recognised; REST recurring charge at one version prefix. |
| `CollectionIntegrationTest` (new, 2026-10) | 4 | `collectionCreate(collection: CollectionCreateInput!)` without `products` and `ruleSet`, then `collectionAddProducts` as a second request; `collectionUpdate(collection:)` with the ID; an input with a rule set is rejected with **no request**; `productsCount` as `Count`, `MOST_RELEVANT`, `PRODUCT_CATEGORY_ID_WITH_DESCENDANTS`. |
| `CollectionLegacyVersionIntegrationTest` (new, configured `2026-04`) | 3 | Requests go to `/admin/api/2026-04/graphql.json`; `collectionCreate(input: CollectionInput!)` in one request with products and rule set; `collectionUpdate(input:)`; REST and Storefront URLs follow the configured version too (`/admin/api/2026-04/locations.json`, `/api/2026-04/graphql.json`). |
| `DeprecatedMethodsIntegrationTest` (new) | 6 | 10 deprecated methods fail with the documented exception and the name of the replacement, and the mock server receives **0 requests**: customer address update and delete without customer ID, `ReturnService.getReturns`, REST fulfillment create, complete and open, `RestOrderService.createFulfillment`, `LocationService.updateLocation`, `BlogService.getArticles` with a query, `DeliveryPromiseService.upsertDeliveryPromiseProvider`. Also `returnCreate(returnInput:)` without `notifyCustomer` and `returnReason`, with `returnReasonDefinitionId`. |
| `ResponseMappingIntegrationTest` (new) | 4 | The reshaping of GraphQL responses into REST-shaped DTOs: gift card (money objects → amount and currency, date → instant, customer → ID), gift card connection, location (flattened address, `isActive`), validation (`shopifyFunction` → `functionId`, `appName`). |
| `SimpleApiIntegrationTest` (rewritten) | 2 | The context starts without test replacements; `RestClient` is `RestClientImpl`; the configured version is `OCTOBER_26` and `ApiVersion.LATEST` is `2026-10`; a real request reaches the mock server. |
| `ShopifyApiMockIntegrationTest` (repaired, mocked clients, context with component scanning) | 4 | The 4 formerly skipped tests run. 3 pass: products, empty list, a client error passed on. **1 fails:** orders via REST (D-open-2). This class also shows that an application that scans `com.shopify.sdk` now starts without defining its own `SessionStore`. |
| `SimplifiedShopifyIntegrationTest` (tag and version changed) | 1 | `ShopifyGraphQLClient` delegates to `GraphQLClient` with the context. |
| `MockWebServerTest` (address changed) | 1 | MockWebServer works; 1 second instead of 30. |

Unit tests (`./gradlew test`):

| Class | Tests | What it proves |
| - | - | - |
| `config/ShopifyAutoConfigurationRegistrationTest` (new) | 4 | An application with `@EnableAutoConfiguration` and no component scanning gets `ShopifyApi` and its services, `RestClientImpl` and `InMemorySessionStore`; `shopify.api-version=2026-07` binds; the application's own `SessionStore` replaces the default; without properties the start fails with `ShopifyConfigException` naming `apiSecretKey`, `hostName`, `apiKey`. All 3 of these failed before the fix. **1 fails:** the mapper (D-open-1). |
| `model/Api202610DtoDeserializationTest` (new) | 9 | Task 1's scratch `DtoCheck` as repository tests, with a mapper that fails on unknown properties: product with options, category and variants; customer; order with shipping lines as a connection, line item weight and money sets; webhook subscription; metafield and `MetafieldType` in both directions; inventory level and item; collection count, app subscription, `ReturnStatus.CANCELED`; an unknown enum value read as `null` by the SDK mapper; the `NON_NULL` input fields of `WebhookSubscriptionInput`, `DiscountCodeBasicInput`, `CustomerInput`, `ReturnInput`, `ReturnLineItemInput`. |
| `model/ConnectionDeserializationTest` (new) | 2 | Task 1's scratch `ConnCheck`: every non-generic `*Connection` class under `model/**` (at least 60 are found) keeps its edge, node and cursor when read from JSON; the three repaired ones (`product.CollectionConnection`, `OrderLineItemConnection`, `AppSubscriptionConnection`) explicitly. Two classes have no `getEdges()` and are not connection shapes: `DeliveryLocationConnection`, `AppSubscriptionLineItem.UsageRecordConnection`. |
| `service/order/OrderServiceTest` (changed) | 5 | Mock data has the 2026-10 fields (`displayFinancialStatus`, `displayFulfillmentStatus`, `number`, `totalPriceSet`) instead of `financialStatus` and `fulfillmentStatus`; the error test now expects `ShopifyGraphQLException` from the client. |
| `webhook/WebhookProcessorTest`, `config/ShopifyTestConfiguration`, `application-test.properties` (changed) | | The retired versions `2024-01` and `JANUARY_24` are replaced by `2026-10`. |

## 4. Auto-configuration (risk R2 of Task 2)

**Confirmed.** Before the fix all three tests of `ShopifyAutoConfigurationRegistrationTest` failed: with
`@EnableAutoConfiguration` and no component scanning the context had no SDK bean at all.

**Fix:** new file `src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`
with the line `com.shopify.sdk.config.ShopifyAutoConfiguration`. `spring.factories` is kept.

What the context needs and what changes for a consumer, each observed in a test unless marked:

- **Required properties:** `shopify.api-key`, `shopify.api-secret-key` and `shopify.host-name`
  (`ConfigValidator` asks for the admin API access token instead of the API key for a custom store app; I did not
  test that branch). Without them the application
  **does not start** (`ShopifyConfigException`). This is new for an application that has the SDK on its classpath
  and did not scan it: such an application started before and now needs the properties.
- **Beans found only by component scanning** are still not part of the auto-configuration:
  `WebhookController` (asserted absent in the test), `JacksonConfiguration`, `ShopifyConfigFactory` as a
  component, and the `@Component` annotation of every service (the auto-configuration defines the services itself).
  An application that wants the webhook endpoint must scan or import `com.shopify.sdk.webhook` (read in the code,
  not tested with `shopify.webhook.enabled=true`).
- **`ObjectMapper`:** the SDK takes the application's mapper, which is Spring Boot's. See D-open-1.
- **`@EnableScheduling`** on `ShopifyAutoConfiguration` now turns scheduling on in every consumer application
  (read in the code, not tested).
- **Component scanning still works**, and better than before: `InMemorySessionStore` is a `@Component` with
  `@ConditionalOnMissingBean(SessionStore.class)`, and that condition finds the component itself and removes it
  (condition report: "found beans of type SessionStore inMemorySessionStore"). A scanned application therefore had
  no `SessionStore` and failed to start unless it defined one; that is why the old tests carried a `SessionStore`
  bean. With the imports file the auto-configuration runs after scanning and supplies the store.

## 5. Production defects

### 5.1 Fixed (each exposed by a test that failed first; the last row is a change for testability)

| # | Defect | Fix | Files |
| - | - | - | - |
| D-fixed-1 | Auto-configuration not registered for Spring Boot 3 (section 4). | `AutoConfiguration.imports` added. | new file under `src/main/resources/META-INF/spring/` |
| D-fixed-2 | `ShopifyGraphQLClient.storefrontQuery` posted to `/api/{version}/graphql/graphql`: the base URL ended in `/graphql` and the client appended `/graphql`. The Storefront endpoint is `/api/{version}/graphql.json`. | Base URL ends at the version; the client appends `/graphql.json` for Admin and Storefront. | `client/HttpClientConfig.java` (1 line), `client/graphql/GraphQLClient.java` (1 line) |
| D-fixed-3 | `userErrors` were never read in `BillingService` (3 mutations), `DiscountGraphQLService` (11), `MetafieldService` (2) and `WebhookSubscriptionService` (3). The mutation result was `null`, and the caller got `NullPointerException: The mapper returned a null value` or "Failed to parse" without Shopify's message. | Each service checks `userErrors` and throws `ShopifyApiException` with them. | the four service files |
| D-fixed-4 | A REST response could not be read into a DTO with an `ID` field: `ID` had no creator for a JSON number, and REST IDs are numbers. Every read of `RestOrderService` failed (tested); `RestProductService` reads into the same `ID` type (not tested). | `ID.of(long)` as a second `@JsonCreator`. | `model/common/ID.java` |
| D-fixed-5 | `FulfillmentStatus` had lowercase values but no `@JsonCreator`, so Jackson matched the constant name and the REST value `"success"` failed the whole fulfillment (or became `null` with the SDK mapper). | A tolerant `@JsonCreator`, as `MetafieldType` has: value or constant name, unknown → `null`. | `model/fulfillment/FulfillmentStatus.java` |
| D-fixed-6 | `StorefrontGraphQLClient` always built `https://` URLs, unlike `HttpClientConfig` and `RestClientImpl`, which build `http://` when `test.mode`, `shopify.use-ssl=false` or the `test` profile is set as a system property. No test could send its requests to a mock server. This is a change for testability, not a production defect: without those system properties the URL is unchanged. | The same switch as in the other two clients. | `client/StorefrontGraphQLClient.java` |

`ShopifyAutoConfiguration.java`, `WebhookEventType.java` and `application.properties.example` show as modified in
`git status`; those are Task 2's changes, not mine. `CHANGELOG.md` has a new "Fixed" block for the rows above.

### 5.2 Left open

| # | Defect | Evidence | Why not fixed, and the options |
| - | - | - | - |
| **D-open-1** | **In an auto-configured application the SDK reads Shopify responses with Spring Boot's `ObjectMapper`.** `ShopifyAutoConfiguration.shopifyObjectMapper()` is `@ConditionalOnMissingBean`, and Spring Boot's Jackson auto-configuration has already defined a mapper. That mapper ignores unknown properties but **fails on an unknown enum value**, so an enum value that Shopify adds breaks the response. Task 2's tolerance (`READ_UNKNOWN_ENUM_VALUES_AS_NULL`) only holds when `com.shopify.sdk` is scanned. Every test that extends `BaseIntegrationTest` ran with Spring Boot's mapper. | Failing test: `ShopifyAutoConfigurationRegistrationTest` "Should read Shopify responses with a mapper that tolerates unknown fields and enum values". | Every fix changes the consumer's application. (a) `@AutoConfigureBefore(JacksonAutoConfiguration.class)`: one line, but the SDK's mapper becomes the application's mapper and `spring.jackson.*` settings and Spring Boot's modules are lost. (b) A mapper of the SDK's own, injected by qualifier into the about 90 bean methods: no effect on the application, but a large change. I recommend (b). |
| **D-open-2** | **`RestOrderService` and `RestProductService` map REST JSON to the GraphQL-shaped DTOs.** Only fields whose REST and GraphQL names are equal are filled (`id`, `name`, `email`, `confirmed`); `order_number`, `total_price`, `financial_status`, `created_at`, line items and the rest stay `null`. Task 2 noted this in its section 7. | Failing test: `ShopifyApiMockIntegrationTest` "Should successfully fetch orders via REST API" (`getOrderNumber()` is `null`). | Needs REST DTOs or a mapping per field; not a small fix. `RestProductService` is already deprecated; `RestOrderService` is not. |
| **D-open-3** | **Webhook deliveries are not verified in a Spring-configured SDK (security).** `WebhookProcessor` skips the HMAC check when `ShopifyAuthContext.webhookSecret` is empty, and nothing sets it: `ShopifyProperties` has no such property and `ShopifyConfigFactory` does not fill it. A delivery signed with any key is accepted and routed to the handlers. Also, `WebhookController` has an endpoint `/webhooks/shopify/test` that processes without verification whenever the controller is enabled (read in the code, not tested). | Failing test: `WebhookIntegrationTest` "Should reject a delivery whose HMAC does not match the app secret". | The fix is small (default the secret to `shopify.api-secret-key`, which is what Shopify signs app webhooks with), but it makes the SDK reject deliveries it accepts today, for example webhooks created by hand in the Shopify admin, which carry another secret. That needs the owner's decision, and probably a `shopify.webhook-secret` property. **This should be decided before the release.** |
| D-open-4 | `userErrors` are also never read in 7 more services, 27 mutations: `CollectionService` (8), `StorefrontCartService` (7), `ReturnService` (6), `SubscriptionService` (3), `CheckoutBrandingService` (1), `RefundService` (1), `TransactionService` (1). Same effect as D-fixed-3. | Found by searching the services for a `userErrors` selection without any read of it. No test. | Outside the domains this task names; the fix per service is the one of D-fixed-3. |
| D-open-5 | Many service methods return `null` from `Mono.map` when Shopify answers `null` for an object that does not exist (for example `getProduct` with an unknown ID). Reactor turns that into a `NullPointerException`. | The mechanism is what D-fixed-3 showed. Not tested for the queries. | A behaviour decision: empty `Mono` or a not-found exception. |
| D-open-6 | An HTTP 4xx other than 429 on a GraphQL request (401, 403, 404) surfaces as Spring's `WebClientResponseException`, not as `ShopifyHttpException`, although that class has `isUnauthorized()` and `isForbidden()`. REST wraps every failure in `ShopifyApiException`. | Read in `GraphQLClient.exchange`; not tested. | Changes the exception type callers see. |
| D-open-7 | `InMemorySessionStore` is a `@Component` whose own condition always removes it (section 4). | Spring's condition report in the test log. | Harmless now that the auto-configuration supplies the store; the annotation pair should be removed with care for applications that scan. |

## 6. What remains uncovered

- **A real store.** No access scope, real query cost, real error text, or real response was involved.
- **Replaced operations of Task 2 without a wire-level test:** `cartTransformCreate` by handle, the carrier service
  mutations, `giftCardUpdate`, `giftCardSendNotificationToRecipient`, `dataSaleOptOutByEmail`,
  `deliveryPromiseProviderUpsert` for a location, `shopifyqlQuery` (`AnalyticsService`, whose `rows` shape is still
  unknown), the bulk operation polling, and every service of Task 2's section 4.2 that I do not name in section 3.3.
- **Response mapping without a test:** `MobilePlatformAppService` (aliases), `StorefrontMetaobjectService`,
  `AnalyticsService`. `BillingService.getAppSubscriptions`, gift cards, locations, validations and the Storefront
  shop are covered.
- **Deprecated methods that still call Shopify** and were not exercised: `InventoryService.bulkAdjustInventory` and
  `getInventoryLevels`, `BusinessEntityService.getBusinessEntities(first, after)`,
  `CartTransformService.createCartTransform`, `DataPrivacyService.dataSaleOptOut`,
  `GiftCardGraphQLService.sendNotification(id, email)`, `FulfillmentService.updateFulfillment`,
  `BillingService.activateRecurringCharge`.
- **Variants:** the SDK has no variant service. `ProductVariant` is covered by the DTO test only.
- **Storefront services** other than the shop: cart, customer, product, collection, search, article, metaobject.
- **Pagination** is proved over two pages for products. For inventory levels, fulfillment orders, customers and
  webhook subscriptions the tests check that the cursor is sent and the page info is read, on one page.
- **OAuth, session handling, `RateLimitService`, `RetryService`, monitoring:** no new tests.
- **HTTPS.** The tests run over plain HTTP through the SDK's test switch.
- **JDK 17:** the build and the tests ran on OpenJDK 23.0.1 with target 17.
- **JaCoCo's 0.80 rule** (`jacocoTestCoverageVerification`) was not run.

## 7. Open risks

- **The build is red** until D-open-1, D-open-2 and D-open-3 are decided: `./gradlew build` fails at `test`.
- **D-open-3 is a security hole** in every installation that uses the Spring configuration.
- **The auto-configuration fix changes start-up behaviour** (section 4): required properties, the application's
  mapper, scheduling.
- **Timing assertions.** 8 integration tests measure a retry delay with a window, for example 350 to 950 ms for a
  400 ms wait. On a heavily loaded machine one can fail without a defect. They passed in every run here.
- **Fixtures are hand-written.** If Shopify's real responses differ from the schema-derived shape (a string where I
  wrote a number, a missing field), the tests still pass and the SDK fails in production.
- **`localhost` resolution.** Requests to a host name took 30 seconds on this machine through Reactor Netty's
  resolver. The tests use the IP address. An application on a Mac without
  `io.netty:netty-resolver-dns-native-macos` may see the same delay; I did not investigate further.

## 8. How to reproduce

```bash
./gradlew test --rerun-tasks              # 100 tests, 1 failed
./gradlew integrationTest --rerun-tasks   # 101 tests, 2 failed
./gradlew integrationTest --tests "*OrderIntegrationTest"
```

Reports: `build/reports/tests/test/index.html` and `build/reports/tests/integrationTest/index.html`.

The counts in this section and in sections 1 to 7 are the state before the follow-up. Section 9 has the current state.

## 9. Follow-up: the owner's decisions on D-open-1 to D-open-4

Done on 2026-12-08, after the owner decided the open defects of section 5.2. I committed, pushed and published
nothing, and the version number is unchanged.

**Nothing in this follow-up was run against a real Shopify store.** The webhook checks use signatures that the
tests compute themselves; no delivery from Shopify was received.

### 9.1 Result

| Command | Before the follow-up | After |
| - | - | - |
| `./gradlew test --rerun-tasks` | 100 tests: 99 passed, 1 failed, 0 skipped (19 classes) | BUILD SUCCESSFUL. 113 tests: 113 passed, 0 failed, 0 skipped (21 classes) |
| `./gradlew integrationTest --rerun-tasks` | 101 tests: 99 passed, 2 failed, 0 skipped (20 classes) | BUILD SUCCESSFUL. 117 tests: 117 passed, 0 failed, 0 skipped (21 classes) |
| `./gradlew build` | failed at `test` | BUILD SUCCESSFUL |
| `queries2.py`, schema 2026-10 | `documents=279 withErrors=2 withDeprecations=59 unparsed=0 dynamic=1 files=59` | the same line |

`./gradlew build` runs `assemble` and `check`. `check` runs `test` and the JaCoCo report; it does not run
`integrationTest`, and it does not run `jacocoTestCoverageVerification` (the 0.80 rule is not wired into `check`,
and I did not run it).

No test fails on purpose any more. The three tests that failed are green for these reasons:

| Test | Why it passes now |
| - | - |
| `ShopifyAutoConfigurationRegistrationTest` "Should read Shopify responses with a mapper that tolerates unknown fields and enum values" | The defect is fixed. The two assertions on the features are unchanged. What changed is the mapper they inspect: before, the application's mapper, because that was the one the services got; now the bean `shopifyObjectMapper`, and the test first asserts that `ProductService`, `GraphQLClient` and `RestClient` hold exactly that bean. Two assertions were added: the mapper reads a product with an unknown enum value and an unknown field. This is a change of the test, made because the decision moves the SDK to a mapper of its own. |
| `WebhookIntegrationTest` "Should reject a delivery whose HMAC does not match the app secret" | The defect is fixed. The test is unchanged. |
| `ShopifyApiMockIntegrationTest` "Should successfully fetch orders via REST API" | The defect is **not** fixed, by decision. The test now asserts the limitation (section 9.4). |

### 9.2 D-open-3: webhook verification (security fix, behaviour change)

- New property `shopify.webhook-secret` (`ShopifyProperties.webhookSecret`), carried into
  `ShopifyAuthContext.webhookSecret` by `ShopifyConfigFactory`.
- New `ShopifyAuthContext.getWebhookVerificationSecret()`: the webhook secret when it is set, otherwise the API
  secret key, otherwise `null`. Because the fallback is in the context, it also applies to a context built by hand
  with `ShopifyAuthContext.builder()`.
- `ShopifyOAuth.validateWebhook` uses that secret, returns `false` when there is none, and compares with
  `MessageDigest.isEqual`. `validateHmac` (OAuth callback) compared with `String.equals` too and now uses the same
  constant-time comparison.
- `WebhookProcessor`: the branch that skipped verification is gone; `verifyWebhookSignature` no longer returns
  `true` without a secret. `processWebhookWithoutVerification` is `@Deprecated` and calls `processWebhook`, so it
  verifies. I did not delete it, because it is public API; its name is now wrong, which the Javadoc says.
- `WebhookController`: the endpoint `POST /webhooks/shopify/test` is removed.
- **A defect I found while doing this, and fixed, because the fix above would otherwise have broken real
  deliveries:** `WebhookProcessor` looked the headers up with the exact names `X-Shopify-Hmac-Sha256`,
  `X-Shopify-Topic` and so on. Shopify documents the header as `X-Shopify-Hmac-SHA256`, and HTTP/2 delivers names
  in lower case. `WebhookController` passes the names as the servlet container reports them. With verification
  skipped this only lost the topic; with verification enforced, every such delivery would have been rejected.
  The lookup is now case-insensitive.

Tests:

| Requirement | Test |
| - | - |
| A delivery signed with the app secret is accepted | `WebhookProcessorTest` "Should accept a delivery signed with the API secret key when no webhook secret is set"; `WebhookIntegrationTest` "Should process a signed delivery of a topic added for 2026-10"; `WebhookControllerTest` "Should process a delivery signed with the app secret and answer 200" |
| One signed with another key is rejected | `WebhookProcessorTest` "Should reject a delivery signed with another key" (also: no handler is called); `WebhookIntegrationTest` "Should reject a delivery whose HMAC does not match the app secret"; `WebhookControllerTest` "Should not process a delivery with a wrong or missing signature" (wrong key, no header, body changed after signing) |
| With `shopify.webhook-secret` set, only that secret is accepted | `WebhookProcessorTest` "Should accept only the webhook secret when one is set"; `ShopifyAutoConfigurationRegistrationTest` "Should verify webhooks with shopify.webhook-secret when it is set, and with the API secret key otherwise" (the property through binding, factory, context and processor) |
| With no secret, rejected | `WebhookProcessorTest` "Should reject every delivery when no secret is configured at all" |
| Other | `WebhookProcessorTest` "Should find Shopify's headers whatever their case", "Should verify the deprecated processWebhookWithoutVerification too", "Should reject a delivery without an HMAC header"; `WebhookControllerTest` "Should have one POST endpoint for deliveries and none that skips verification" |

`WebhookProcessorTest` no longer mocks `ShopifyAuthContext` and `ShopifyOAuth`: it runs the real context and the
real HMAC check, and the five older tests that expect a delivery to be processed sign their payloads. Its test "Should handle missing required headers"
expected a delivery without an HMAC header to be processed; it now expects the rejection and is renamed
"Should reject a delivery without an HMAC header".

Files: `config/ShopifyProperties.java`, `config/ShopifyConfigFactory.java`, `config/ShopifyAuthContext.java`,
`auth/ShopifyOAuth.java`, `webhook/WebhookProcessor.java`, `webhook/WebhookController.java`,
`src/main/resources/application.properties.example`; tests `webhook/WebhookProcessorTest.java`,
`webhook/WebhookControllerTest.java` (new), `config/ShopifyAutoConfigurationRegistrationTest.java`.

### 9.3 D-open-1: an ObjectMapper of the SDK's own (breaking change)

- New qualifier annotation `com.shopify.sdk.config.ShopifyObjectMapper` (meta-annotated
  `@Qualifier("shopifyObjectMapper")`).
- `ShopifyAutoConfiguration.shopifyObjectMapper()` is now
  `@Bean(defaultCandidate = false) @ShopifyObjectMapper @ConditionalOnMissingBean(name = "shopifyObjectMapper")`.
  `defaultCandidate = false` means that Spring injects this bean only where the qualifier asks for it: it cannot
  become the application's mapper, and it does not make Spring Boot's Jackson auto-configuration back off. The
  class also got `@AutoConfigureAfter` Spring Boot's `JacksonAutoConfiguration`.
- Every place where the SDK takes a mapper carries the qualifier: the 68 parameters of the bean methods in
  `ShopifyAutoConfiguration`, the constructor of `RestClientImpl`, and the field `objectMapper` of the 67 classes
  with a Lombok constructor (`ShopifyOAuth`, `GraphQLClient`, `WebhookProcessor` and 64 services).
  `src/lombok.config` (new) tells Lombok to copy the qualifier from the field to the constructor parameter; without
  it a component-scanned service would get the application's mapper.
- `JacksonConfiguration` is no longer a `@Configuration` and publishes no bean, so no `@Primary` mapper. It keeps
  `objectMapper()`, which builds the mapper with the settings Task 2 chose; they are unchanged.
- A consumer replaces the mapper with `@Bean(defaultCandidate = false) @ShopifyObjectMapper ObjectMapper
  shopifyObjectMapper()`. README, section "JSON Mapping", says so.

Tests, in the new `config/ShopifyObjectMapperIsolationTest` (3 tests, in `./gradlew test`, against a MockWebServer):

| Requirement | How it is shown |
| - | - |
| Auto-configured context: the services use the SDK mapper | Every bean of `com.shopify.sdk` that has an `ObjectMapper` field (at least 68 are found) holds the bean `shopifyObjectMapper`. A product response with an unknown enum value and an unknown field, sent by the mock server, is read through `ShopifyApi.getProducts()`: status `null`, the other fields filled. |
| Component-scanned context: the same | The same two checks in a context started from `TestApplication`, where `productService` is asserted to be a scanned bean definition. |
| The application's primary `ObjectMapper` is Spring Boot's own | In both contexts: the mapper injected by type into an application bean is the bean `jacksonObjectMapper`, it is not the SDK's, it follows `spring.jackson.property-naming-strategy=SNAKE_CASE` of the test (writes `first_name`), and it does not have the SDK's enum setting. The SDK's mapper writes `firstName`: it did not pick the application's setting up. |
| A consumer can replace the SDK mapper on purpose | A context with a strict replacement bean: the services fail on the same response with `ShopifyApiException`, and the application's mapper is still `jacksonObjectMapper`. |

The integration tests of section 3.3 now run with the SDK mapper. Before the follow-up they ran with Spring
Boot's (D-open-1).

Files: `config/ShopifyObjectMapper.java` (new), `src/lombok.config` (new), `config/JacksonConfiguration.java`,
`config/ShopifyAutoConfiguration.java`, `client/rest/RestClientImpl.java`, and one import plus one annotation in
each of the 67 classes above (`auth/ShopifyOAuth.java`, `client/graphql/GraphQLClient.java`,
`webhook/WebhookProcessor.java`, and under `service/`: every class that has an `ObjectMapper` field).

### 9.4 D-open-2: `RestOrderService` deprecated, not remapped

- `RestOrderService` is `@Deprecated` with a pointer to `OrderService`. Its Javadoc states the limitation and names
  the fields that are filled: `id`, `name`, `email`, `phone`, `confirmed`, `test`, `number`.
- `ShopifyApiMockIntegrationTest` "Should successfully fetch orders via REST API" asserts those seven fields, and
  asserts explicitly that order number, total price (scalar and money bag), financial status (both fields) and
  `createdAt` are `null` although the mocked REST response carries them. A comment says that this documents the
  known limitation and that the assertions must be changed, not deleted, if the service is ever completed.
- **The limitation remains.** A caller of `RestOrderService` still gets orders without prices, statuses, dates,
  addresses and line items.

Files: `service/rest/RestOrderService.java`, `integration/ShopifyApiMockIntegrationTest.java`.

### 9.5 D-open-4: `userErrors` in the 7 remaining services

All 27 mutations now check `userErrors` and throw `ShopifyApiException` with Shopify's errors:

| Service | Mutations | Change |
| - | - | - |
| `CollectionService` | 8 | The shared extractor (create and update in both shapes, add products), `collectionDelete`, `publishablePublish`, and `collectionRemoveProducts`, which went on to read the collection whatever the mutation answered. |
| `StorefrontCartService` | 7 | Each of the seven cart mutations. |
| `ReturnService` | 6 | The shared extractor. |
| `SubscriptionService` | 3 | The shared extractor. |
| `CheckoutBrandingService`, `RefundService`, `TransactionService` | 1 each | In place. |

Tests: the new `integration/UserErrorsIntegrationTest` (16 tests) sends a refusal through the mock server for
`collectionCreate`, `collectionUpdate`, `collectionDelete`, `collectionAddProducts`, `collectionRemoveProducts`,
`publishablePublish`, `returnApproveRequest`, `returnDeclineRequest`, `returnClose`, `subscriptionContractPause`,
`subscriptionContractCancel`, `checkoutBrandingUpsert`, `refundCreate`, `orderCapture`, `cartCreate`,
`cartDiscountCodesUpdate` and `cartNoteUpdate`, and asserts `ShopifyApiException` with Shopify's message and a
single request. Every one of the 7 services has at least one test; 17 of the 27 mutations are exercised, and the
other 10 go through code that one of the 17 covers (the shared extractors) or through the same one-line check in
the cart service (`cartLinesAdd`, `cartLinesUpdate`, `cartLinesRemove`, `cartBuyerIdentityUpdate`).

Files: the seven service files under `service/` and `integration/UserErrorsIntegrationTest.java` (new).

### 9.6 Documentation

- `README.md`: new sections "JSON Mapping" and "REST Services" under Configuration; the section "Webhook
  Processing" is rewritten, because its example did not compile against the SDK (`processWebhook` returns a
  `Mono`, `WebhookEvent` has no `getData()`), and has a new part "Webhook verification"; the security example no
  longer shows a `WebhookValidator` bean and a property `shopify.webhook.secret`, neither of which exists.
- `CHANGELOG.md`: a new block "Security" (the webhook fix, named as a behaviour change, with the instruction for
  webhooks created by hand in the Shopify admin); the mapper as the first breaking change; the deprecation of
  `RestOrderService`; the `userErrors` fix now names all eleven services.
- `src/main/resources/application.properties.example`: `shopify.webhook-secret`, commented out, with its meaning.
- `TEST_SETUP.md`: the table of tests that fail on purpose is replaced by the one documented limitation, and two
  notes on the SDK mapper and on signing deliveries in tests.

### 9.7 Still open

| # | State |
| - | - |
| D-open-2 | Deprecated and documented, not fixed (section 9.4). |
| D-open-5 | Open, unchanged: a service method returns `null` from `Mono.map` when Shopify answers `null` for an object that does not exist, and the caller gets a `NullPointerException`. |
| D-open-6 | Open, unchanged: an HTTP 401, 403 or 404 on a GraphQL request surfaces as Spring's `WebClientResponseException`. |
| D-open-7 | Open, unchanged: the `@Component` on `InMemorySessionStore` always removes itself. |

### 9.8 Not verified, and risks of the follow-up

- **No real Shopify store and no real webhook delivery.** That Shopify signs an app's webhooks with the client
  secret, and admin-created webhooks with another secret, is from Shopify's documentation as I know it; I did not
  open the page in this follow-up and received no delivery.
- **Raw body and character set.** `WebhookController` takes the body as a `String` and the HMAC is computed over
  its UTF-8 bytes. If the servlet container decodes a delivery with another character set, a body with non-ASCII
  characters will not match its signature and is now rejected, where before it was processed unverified. The
  tests use ASCII bodies. This should be tried with a real delivery that contains non-ASCII text before release.
- **Rejected deliveries answer HTTP 500**, as every processing error of `WebhookController` did before. Shopify
  retries a delivery on any answer that is not 2xx. I did not change the status code.
- **Upgrade risk of the webhook fix:** an installation that receives webhooks signed with a secret other than
  `shopify.api-secret-key` rejects them from this version on, until `shopify.webhook-secret` is set. With one
  secret per application, an installation that receives both API-registered and admin-created webhooks cannot
  verify both.
- **`@Bean(defaultCandidate = false)` needs Spring Framework 6.2** (Spring Boot 3.4 or later). The SDK is built
  and tested with Spring Boot 3.5.16 only. What happens in an application on an older Spring Boot was not tried.
- **Not tested for the mapper:** an application that defines an `ObjectMapper` bean of its own (the tests cover
  Spring Boot's mapper and a deliberate replacement of the SDK's); an application that scans `com.shopify.sdk`
  and excludes `ShopifyAutoConfiguration` (it then has no `shopifyObjectMapper` bean and fails to start, because
  `JacksonConfiguration` no longer defines one).
- **SDK classes built by hand** (`new ProductService(client, mapper)`) take whatever mapper the caller passes; the
  qualifier only acts in a Spring context.
- **Request bodies of the REST client** are written by Spring's `WebClient` codecs, not by the SDK mapper. That
  was so before and is unchanged; the REST tests of section 3.3 pass with it.
- **JDK 17** and the **JaCoCo 0.80 rule**: not run, as before.
- The 8 timing-sensitive integration tests of section 7 are unchanged; they passed in every run of the follow-up.
