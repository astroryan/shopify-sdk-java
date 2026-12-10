# Changelog

All notable changes to commerce-sdk will be documented in this file. Up to version 1.x the project was the
Shopify Spring SDK, a Shopify-only library; the entries below 2.0.0 are its history.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [2.0.0] - Unreleased

A new SDK under new coordinates: one unified API for Shopify, SHOPLINE global (`*.myshopline.com`),
SHOPLINE Asia (`*.shoplineapp.com`) and Cafe24, typed platform extensions, and each platform's native API
as generated clients. [MIGRATION.md](MIGRATION.md) maps 1.x to 2.0.

**Nothing in this release was run against a real store of any platform.** All tests use mock servers,
fixtures written from the platforms' documentation, and the stored schemas.

#### Breaking changes
- **New coordinates.** `io.github.astroryan:shopify-spring-sdk` is replaced by six artifacts with one
  version: `commerce-sdk-core`, `commerce-sdk-shopify`, `commerce-sdk-shopline-global`,
  `commerce-sdk-shopline-asia`, `commerce-sdk-cafe24` and `commerce-sdk-spring-boot-starter`. The old
  artifact stays at 1.x; there is no relocation and no compatibility layer.
- **New root package** `io.github.astroryan.commerce` (was `com.shopify.sdk`). Every public class changed.
- **Spring is optional.** Only `commerce-sdk-spring-boot-starter` depends on Spring (Boot 3.4 or later).
  The core and the platform modules use Reactor Netty and Jackson directly; `WebClient` is gone.
- **Configuration keys** moved from `shopify.*` to `commerce.shopify.*` and were renamed
  (`api-key` → `client-id`, `api-secret-key` → `client-secret`); `shopify.admin-api-access-token`,
  `shopify.api-version` and others have no counterpart. An application that sets only the old keys starts
  without any bean of the SDK and gets one warning.
- **A call names its store, not a token.** The `(shop, accessToken)` parameters are gone: a store is a
  `StoreRef`, and its token is kept in a `TokenStore`, saved by the authorization flow and refreshed by
  the SDK.
- **The 69 hand-written services and 535 model classes are removed.** In their place: clients generated
  from the Admin and Storefront schemas of 2026-10 (every root field), the unified API for the common
  domains, and an untyped client for the REST Admin API. The typed REST services have no replacement.
- **One API version per release** (Shopify 2026-10). `ApiVersion` and choosing a version are gone.
- **One exception type**, `CommerceException` with `kind()`, replaces the `Shopify…Exception` classes.
- **Webhooks**: `WebhookProcessor`, `WebhookEvent` and `WebhookEventType` are replaced by
  `WebhookVerifier` / `VerifiedWebhook` and, with the starter, `WebhookHandler` beans behind one endpoint
  `POST /webhooks/{platform key}`. The statistics and health endpoints are removed.
- **The mapper**: the SDK's `ObjectMapper` is the bean `commerceObjectMapper` (was `shopifyObjectMapper`
  with `@ShopifyObjectMapper`) and is never the application's mapper. An unknown enum value is read as
  `UNKNOWN_TO_SDK` (generated types) or `UNKNOWN` (unified model), not as `null`.
- `MonitoringService`, `RateLimitService`, `RetryService` and the `@Deprecated` methods of 1.x are
  removed; see "What has no replacement" in the migration guide.

#### Added
- **Unified API** (`CommerceClient`): products, variants, inventory, orders, fulfillments, customers,
  webhook subscriptions and store information, 29 operations with the same model on four platforms;
  cursor paging (`list`, `listAll`); a capability table per platform that is answered without a request.
- **Typed platform extensions** on unified requests and entities (`ShopifyProduct`, `Cafe24Product`,
  `ShoplineAsiaCustomer`, …), and the request scope `Cafe24Shop` for multi-shop malls. An extension of
  another platform is ignored; a missing required one fails before any request.
- **Native clients generated from stored schemas**: Shopify Admin and Storefront GraphQL (2026-10);
  SHOPLINE global Admin REST (v20260901, 446 operations) and Storefront GraphQL, and a raw Admin
  GraphQL client; SHOPLINE Asia Open API and Storefront APIs (REST); Cafe24 Admin, Front and Customer
  APIs (REST, 2026-09-01). `client.unwrap(..)` hands out the native client of the same store.
- **Tokens**: expiring tokens and their refresh for all four platforms, one refresh at a time per store
  behind `TokenStore`; Shopify token exchange and client credentials; SHOPLINE global's signed token
  calls; SHOPLINE Asia's OAuth, staff tokens and installation tokens; Cafe24's rotating refresh tokens.
- **Rate limits per store, on by default**: Shopify's GraphQL cost bucket and REST bucket, the buckets
  of both SHOPLINE platforms, Cafe24's two layers.
- **Webhook verification for all four platforms**, with `assurance()` saying what a verification
  proves (`SIGNED_BODY`, `SHARED_KEY`, `UNSIGNED`), and SHOPLINE Asia's subscription handshake.
- **Spring Boot starter** for all four platforms: a platform is active when its module is on the
  classpath and its credentials are set; a partial configuration stops the start with the missing key.
- `CommerceListener`: one hook for calls, retries, token refreshes and ignored extensions.
- A contract test kit that runs the same scenarios against the adapter of every platform.

#### Changed
- **One retry rule for every platform**, applied only by the SDK: a throttled request is sent again
  (at most three times; not at all when the platform asks for more than 30 seconds); after an HTTP 5xx
  or a dropped connection only a read, or a Shopify mutation with an idempotency key, is sent again;
  after a timeout nothing is. A write that fails with kind `TRANSPORT` or `SERVER` may have arrived.
- A resource that does not exist: `get` completes empty (1.x ended with a `NullPointerException`).
- Nothing moves money or writes to a customer unless asked: an unset `refund` or `notifyCustomer` is "no".
- A price in another currency than the store's is refused before the write.

#### Security
- Redirects are never followed, so a store's credentials reach no other address than the one the SDK built.
- A response body is read up to a limit (64 MB by default), a webhook body up to 5 MB.
- Tokens, secrets and personal data are kept out of `toString()`, exception messages and listener events.
- A raw GraphQL document is sent again only when the document, read with the grammar of the GraphQL
  specification, is a query or a mutation whose root fields the schema documents an idempotency key for.
- The release workflow no longer prints a part of the signing key into its log, and no workflow or
  script prints a credential.

#### Build and release
- Gradle multi-module build with the included build `build-logic` (conventions and the two generators).
  Every module is compiled with `--release 17`; CI runs on JDK 17 and JDK 25.
- Each artifact is published with a sources jar and a Javadoc jar. `./gradlew verifyRelease` checks the
  six publications without uploading.
- One CI workflow and one manually started publishing workflow replace the five former workflows; the
  GitHub Packages steps, which targeted a publication that no longer existed, are removed.

## [Unreleased in 1.x] - Shopify API 2026-10 refresh

The work below was done on top of 1.2.2 before the move to 2.0 and **was never published as a 1.x
release**. It is kept as history. Where its subject still exists in 2.0 (the retry rule, webhook
verification over bytes, the separate mapper), 2.0 has it; the classes it names are those of 1.x.

### Shopify API 2026-10 refresh

Nothing in this section was run against a real Shopify store. The GraphQL documents were checked
against the introspected Admin and Storefront schemas of 2026-01 to 2026-10.

#### Requirements
- **Spring Boot 3.4 is the minimum.** The SDK's `ObjectMapper` is kept apart from the application's
  with `@Bean(defaultCandidate = false)`, which Spring Framework 6.2 introduced; Spring Boot 3.2
  and 3.3 use Framework 6.1. The SDK is built and tested with Spring Boot 3.5.16. Older versions,
  3.4 included, were not run.

#### Known issues
- `CollectionService.createCollection` with products (2026-07 and later): when the collection is
  created and adding a product then fails with a user error, the error does not carry the ID of
  the created collection, and calling again creates another collection.
- A query for a resource that does not exist (`{"data":{"product":null}}`) ends with a
  `NullPointerException` from Reactor instead of an empty result or a not-found error, in
  `ProductService`, `FulfillmentGraphQLService` and services built the same way.
- `CollectionService.removeProductsFromCollection` reads the collection right after starting the
  asynchronous removal job, so the returned collection can still hold the removed products. The
  deprecated order-cancel wrapper of `OrderService` has the same limitation.
- `RestOrderService` does not map order number, totals, status and creation time of a REST order;
  the test `ShopifyApiMockIntegrationTest` asserts that these fields stay null and has to change
  with the mapper.

#### Security
- **The GraphQL client no longer repeats a mutation after an ambiguous failure.** An HTTP 5xx
  leaves open whether Shopify processed the request; before, every operation was sent again, so a
  `productCreate` answered with a 502 could create the product twice. Now a 5xx is retried only
  for a document without a mutation and for a mutation with an idempotency key (`@idempotent(key:)`
  or an `idempotencyKey:` argument with a non-blank value: inventory adjustment and usage records).
  The operation type is read from the document. HTTP 429 and `THROTTLED` are still retried for
  every operation. **Behaviour change:** a mutation without a key that is answered with a 5xx now
  fails with the `ShopifyHttpException` after one send.
- **Webhook signatures are computed over the received bytes.** `WebhookController` takes the body
  as `byte[]`, the HMAC is computed over exactly those bytes, and the JSON is parsed only after
  the check succeeded (with the charset of `Content-Type`, UTF-8 without one). Before, the body
  was decoded to a `String` and its UTF-8 bytes were hashed, which rejected a correctly signed
  body in another charset. New: `WebhookProcessor.processWebhook(byte[], Map)`,
  `verifyWebhookSignature(byte[], String)`, `ShopifyOAuth.validateWebhook(byte[], String)`. The
  methods that take a `String` remain and hash the UTF-8 bytes of that string.
- `scripts/deploy-maven-central.sh` passed the signing key, its passphrase and the Central
  password as Gradle command-line arguments and called an OSSRH task that the build does not have.
  It now hands them to Gradle as `ORG_GRADLE_PROJECT_` environment variables, runs
  `publishToMavenCentral`, and refuses to run when its `release`/`snapshot` argument does not match
  the version in `build.gradle`. `PUBLISHING.md` and `MAVEN_CENTRAL_SETUP.md` describe the Central
  Portal; the GitHub Packages instructions are gone because that configuration is commented out.
- **Webhook deliveries are now always verified.** Before, an application configured through
  `shopify.*` properties verified no delivery at all: the HMAC check was skipped when no webhook
  secret was set, and no property could set one. Any request to the webhook endpoint was
  processed. Now `WebhookProcessor` checks the HMAC-SHA256 of the raw body for every delivery,
  in constant time, and processes nothing that fails.
- **Behaviour change:** the key is `shopify.api-secret-key`, which Shopify signs the webhooks of an
  app with. Webhooks created by hand in the Shopify admin are signed with a secret of their own:
  **put that secret in the new property `shopify.webhook-secret`**, or their deliveries are
  rejected from this version on. When `shopify.webhook-secret` is set, only that secret is
  accepted. When neither secret is configured, every delivery is rejected.
- The endpoint `POST /webhooks/shopify/test` of `WebhookController`, which processed deliveries
  without verification, is removed. `WebhookProcessor.processWebhookWithoutVerification` is
  deprecated and verifies like `processWebhook`.
- `ShopifyOAuth.validateHmac` and `validateWebhook` compare signatures in constant time.
- `WebhookProcessor` finds Shopify's headers whatever their case (`X-Shopify-Hmac-SHA256`,
  lower-case names over HTTP/2). It looked them up case-sensitively.

#### Breaking changes
- **The SDK no longer publishes a `@Primary` `ObjectMapper`.** It reads and writes Shopify JSON
  with a mapper of its own, the bean `shopifyObjectMapper`, which is injected only through the
  qualifier `@ShopifyObjectMapper` and is not a default autowire candidate. The application's
  `ObjectMapper` is Spring Boot's (or the application's own) again, and `spring.jackson.*` applies
  to it. An application that relied on the SDK's mapper for its own JSON (dates as ISO strings,
  unknown properties ignored, empty strings as null) must configure its mapper itself.
  `JacksonConfiguration` is no longer a Spring configuration; it only builds the mapper.
  To replace the SDK's mapper, define `@Bean(defaultCandidate = false) @ShopifyObjectMapper`
  with the name `shopifyObjectMapper` (see README, "JSON Mapping").
- **Default API version is `2026-10`** (was `2025-04`). `ApiVersion.LATEST` points to `OCTOBER_26`,
  `RELEASE_CANDIDATE` to `JANUARY_27`. Every request uses the configured version: the literal
  versions in the Storefront client (`2024-01`), the REST client (`2024-01`) and the REST endpoints
  of eight services (`2023-10`) are gone.
- **Public DTO fields changed type**, because the old type cannot hold what the API returns:

  | Field | Old type | New type |
  | - | - | - |
  | `customer.Customer.amountSpent` | `MoneyScalar` | `MoneyV2` |
  | `collection.Collection.productsCount`, `product.Collection.productsCount` | `Integer` | `Count` |
  | `b2b.Company.contactsCount`, `.locationsCount`, `.ordersCount` | `Integer` | `Count` |
  | `b2b.CompanyLocation.ordersCount` | `Integer` | `Count` |
  | `shipping.DeliveryProfile.productVariantsCount` | `Integer` | `Count` |
  | `market.MarketWebPresence.defaultLocale` | `String` | `ShopLocale` |
  | `market.MarketWebPresence.alternateLocales` | `List<String>` | `List<ShopLocale>` |
  | `payment.ShopifyPaymentsAccount.balance` | `Balance` | `List<MoneyV2>` |
  | `refund.Refund.transactions` | `List<RefundTransaction>` | `Connection<RefundTransaction>` |
  | `order.Order.shippingLines` | `List<ShippingLine>` | `Connection<ShippingLine>` |
  | `order.OrderLineItem.weight` | `Double` | `Weight` |
  | `shipping.ShippingLine.discountedPrice`, `.originalPrice` | `MoneyScalar` | `MoneyV2` |
  | `metaobject.MetaobjectFieldDefinition.type` | `String` | `MetafieldDefinitionType` |
  | `webhook.WebhookSubscription.apiVersion` | `String` | `WebhookSubscriptionApiVersion` |

- `metafield.MetafieldType` is written and read as Shopify's value (`single_line_text_field`),
  not as the constant name.
- DTOs with `@AllArgsConstructor` that gained fields have a longer constructor, among them
  `Customer`, `Order`, `OrderLineItem`, `Product`, `WebhookSubscription`, `Market`,
  `MarketingActivity`, `Shop`, `ShopPlan`, `ShopifyPaymentsAccount`, `Publication`,
  `ReturnLineItem`, `ReturnLineItemInput`, `CustomerPaymentInstrument` and the storefront `Article`.
- The `ObjectMapper` of the SDK no longer applies a snake_case naming strategy. REST request classes
  carry `@JsonNaming` themselves.
- `RestClientImpl` needs a `ShopifyAuthContext` to know the API version; the two-argument
  constructor is deprecated and uses `ApiVersion.LATEST`. REST endpoints are passed without the
  `/admin/api/{version}` prefix.
- Fields that the 2026-10 schema does not have are no longer selected, so their DTO members stay
  `null`: for example `Order.financialStatus`, `.fulfillmentStatus`, `.orderNumber`
  (use `displayFinancialStatus`, `displayFulfillmentStatus`, `number`), `Customer.ordersCount`
  (`numberOfOrders`), `OrderLineItem.giftCard` (`isGiftCard`), `Menu.itemsCount`, `Theme.previewable`,
  `Page.bodyHtml`, `Article.contentHtml`, the `seo` of blogs, articles and pages, and `updatedAt`
  of markets, catalogs, price lists, returns and segments.
- `GraphQLClient` passes the original error on when its retries run out; it no longer wraps it in
  Reactor's "Retries exhausted" exception.

#### Deprecated, with replacement
- `OrderService.cancelOrder(shop, token, orderId, String reason, notifyCustomer, refund)`:
  use `cancelOrder(shop, token, orderId, OrderCancelReason, restock, notifyCustomer, refund, staffNote)`,
  which returns the cancel job.
- `InventoryService.adjustInventoryQuantity`, `bulkAdjustInventory`: use `adjustInventoryQuantities`
  (`inventoryAdjustQuantities` with an idempotency key). `getInventoryLevels`: use
  `getInventoryLevelsAtLocation`.
- `MetafieldService.deleteMetafield(shop, token, metafieldId)`: use
  `deleteMetafield(shop, token, ownerId, namespace, key)` (`metafieldsDelete`).
- `CustomerService.updateCustomerAddress` and `deleteCustomerAddress` without a customer ID: use the
  overloads that take the customer ID. The old ones fail without calling Shopify.
- `ReturnService.getReturns`: use `getReturnsForOrder`. `BlogService.getArticles` with a query: use
  the overload without it. `BusinessEntityService.getBusinessEntities(first, after)`: use
  `getBusinessEntities(shop, token)`. `CartTransformService.createCartTransform(functionId)`: use
  `createCartTransformByHandle`. `DataPrivacyService.dataSaleOptOut(customerId)`: use
  `dataSaleOptOutByEmail`. `DeliveryPromiseService.upsertDeliveryPromiseProvider(title, active)`: use
  `upsertDeliveryPromiseProviderForLocation`. `GiftCardGraphQLService.sendNotification(id, email)`:
  use `sendNotification(id)`.
- REST: `BillingService.activateRecurringCharge` (Shopify activates a charge on approval) and
  `createApplicationCredit`; `FulfillmentService.createFulfillment`, `updateFulfillment`,
  `completeFulfillment`, `openFulfillment`; `RestOrderService.createFulfillment`;
  `LocationService.updateLocation`; `DiscountService.lookupDiscountCode`;
  `ScriptTagService.getScriptTagCount`; the class `RestProductService`.
- The class `RestOrderService`: use `OrderService`. It maps REST JSON to the GraphQL-shaped
  `Order` and fills only `id`, `name`, `email`, `phone`, `confirmed`, `test` and `number`; order
  number, prices, statuses, dates, addresses and line items stay `null`. This is not fixed.
- `WebhookEventType.FULFILLMENT_SERVICES_CREATE`, `_UPDATE`, `_DELETE` and `DOMAINS_DELETE` are not
  topics of 2026-10.

#### Added
- `shopify.webhook-secret` (see "Security") and the qualifier `@ShopifyObjectMapper`.
- `shopify.api-version` accepts `"2026-10"` as well as the constant name.
- `ShopifyOAuth.exchangeCodeForTokenAsync`, `BulkOperationService.getOperation`,
  `ShopifyGraphQLClient.getApiVersion`.
- 156 webhook topics of the 2026-10 `WebhookSubscriptionTopic` enum in `WebhookEventType`.
- Replacement fields on DTOs: `Market.status`, `Market.webPresences`,
  `MarketingActivity.marketingChannelType`, `.statusBadgeTypeV2`, `Shop.shopAddress`,
  `ShopPlan.publicDisplayName`, `ShopifyPaymentsAccount.chargeStatementDescriptors`,
  `Publication.catalog`, `ReturnLineItem.returnReasonDefinition`,
  `ReturnLineItemInput.returnReasonDefinitionId`, `CustomerPaymentInstrument.paypalAccountEmail`,
  storefront `Article.authorV2`.

#### Changed
- All GraphQL documents of the services match the 2026-10 schema. Replaced operations:
  `productCreate`/`productUpdate` (`product:` argument), `inventoryAdjustQuantities`,
  `orderCancel`, `fulfillmentCreate`, `fulfillmentTrackingInfoUpdate`, `metafieldsDelete`,
  `collectionCreate`/`collectionUpdate` (`collection:` argument from 2026-07),
  `returnCreate` (`returnInput:`), `cartTransformCreate` (`functionHandle:`),
  `carrierServiceCreate`/`carrierServiceUpdate` (new input types), `giftCardUpdate`,
  `giftCardSendNotificationToRecipient`, `customerAddressUpdate`/`Delete`, `customerMerge`,
  `dataSaleOptOut`, `deliveryPromiseProviderUpsert`, `shopifyqlQuery`,
  `allSubscriptions`, `appUsageRecordCreate` (payload `appUsageRecord`, idempotency key).
- A throttled GraphQL request (`THROTTLED`) is sent again after the time `extensions.cost` gives;
  an HTTP 429 after the time of `Retry-After`, for GraphQL and REST.
- `RetryService` waits for `Retry-After` and retries `ShopifyHttpException`; `RateLimitService`
  takes bucket size and restore rate from the GraphQL throttle status.
- Unknown properties and unknown enum values in responses no longer fail deserialisation.
- `HttpClientConfig` builds its HTTP connector and codecs once; the Storefront client uses the
  shared client with its timeouts.
- Bulk operation polling reads the operation by ID (`bulkOperation(id:)`).

#### Fixed
- **Auto-configuration is registered for Spring Boot 3**, in
  `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`. Spring Boot 3
  does not read the `EnableAutoConfiguration` key of `spring.factories`, so the SDK was only
  configured in applications that scanned `com.shopify.sdk`. The SDK now starts in any application
  that has it on the classpath and sets `shopify.api-key` or `shopify.admin-api-access-token`, or
  `shopify.enabled=true`; the whole configuration is then validated (`shopify.api-key`,
  `shopify.api-secret-key` and `shopify.host-name` are required). Without any of these, or with
  `shopify.enabled=false`, no SDK bean is registered and the application starts, so the model
  classes can be used without credentials.
- **The SDK no longer enables `@Scheduled` processing for the whole application.**
  `@EnableScheduling` is removed from `ShopifyAutoConfiguration`; `InMemorySessionStore` cleans up
  on a scheduler of its own (daemon thread `shopify-session-cleanup`) that is shut down with the
  context. An application that relied on the SDK to run its own `@Scheduled` methods must add
  `@EnableScheduling` itself.
- `RateLimiter.acquire` could wait forever. A request for more tokens than the bucket holds is
  rejected at once, and waiting ends at a deadline (`RateLimitConfig.maxWaitTime`, or the new
  `acquire(int, Duration)`), also when a throttle update lowers the capacity while a request
  waits. Both fail with the new `RateLimitPermitException`.
- `RetryService` applies the maximum delay after the jitter; a saturated backoff could exceed it.
- `ShopifyGraphQLClient.storefrontQuery` sent its requests to `/api/{version}/graphql/graphql`;
  it now sends them to `/api/{version}/graphql.json`.
- `userErrors` of a mutation are reported as `ShopifyApiException` in the eleven services that
  dropped them, so that the call ended with a `NullPointerException` or a parse error: billing,
  discounts, metafields, webhook subscriptions, collections, returns, refunds, order capture,
  subscription contracts, checkout branding and the Storefront cart.
- In an auto-configured application the SDK read Shopify responses with Spring Boot's
  `ObjectMapper`, which fails on an enum value it does not know. It now always reads with its own
  mapper (see "Breaking changes").
- REST responses: a numeric `id` is read into the `ID` type, and the lowercase `status` of a REST
  fulfillment into `FulfillmentStatus`. Both failed the whole response before.

#### Dependencies
- Spring Boot 3.3.9 → 3.5.16, Gradle wrapper 8.10 → 9.9.3, `io.spring.dependency-management`
  1.1.4 → 1.1.7, `com.vanniktech.maven.publish` 0.28.0 → 0.37.0.
- Jackson 2.16.0 → 2.21.4 and `slf4j-api` 2.0.9 → 2.0.18 (both now from the Spring Boot BOM),
  OkHttp and MockWebServer 4.12.0 → 5.5.1, `graphql-java` 21.3 → 26.2,
  `graphql-java-extended-scalars` 21.0 → 24.1, jjwt 0.12.3 → 0.13.0, BouncyCastle 1.76 → 1.87,
  `commons-lang3` 3.13.0 → 3.22.0, Lombok 1.18.48, JUnit 5.14.5, Mockito 5.25.0, Awaitility 4.4.0.
- Removed: `io.leangen.graphql:spqr`, `org.yaml:snakeyaml` (both were `api` dependencies, so
  consumers no longer get them through the SDK), `javafaker`, the explicit `jsonassert`.

### Added
- Advanced webhook processing with event validation
- Comprehensive monitoring and metrics integration
- Enhanced error handling with detailed exception types
- Thread-safe session management for multi-store support

### Changed
- Improved reactive programming patterns with WebFlux
- Enhanced authentication flow with JWT validation
- Better rate limiting with exponential backoff strategies

### Fixed
- Memory optimization for large bulk operations
- Connection pooling for better performance under load

## [1.1.0] - 2025-07-11

### Added
- **API Version Update**: Updated to Shopify Admin API version 2025-07
- **Comprehensive Testing**: Complete test coverage for all core services
  - Unit tests for service classes with MockWebServer
  - Integration tests with real Shopify store (optional)
  - Test fixtures and utilities for consistent testing
- **GitHub Packages Publishing**: Complete CI/CD pipeline for automated publishing
  - Automated release workflows with GitHub Actions
  - Manual workflow dispatch for on-demand publishing
  - Publication verification and testing procedures
- **Enhanced Documentation**: Comprehensive guides and examples
  - Detailed README with usage examples
  - Publishing guide with step-by-step instructions
  - API reference documentation
- **Developer Experience Improvements**:
  - Mock server support for testing without live stores
  - Test setup guides and configuration examples
  - Comprehensive error handling examples

### Changed
- **Test Structure**: Reorganized test directory for better maintainability
  - Separated unit tests from integration tests
  - Added test tags for selective test execution
  - Improved test naming conventions and organization
- **Error Handling**: Enhanced error handling across all service classes
  - More descriptive exception messages
  - Better error categorization (rate limits, validation, etc.)
  - Improved retry logic with exponential backoff
- **Documentation**: Updated all documentation to reflect API version 2025-07
  - Corrected API endpoints and GraphQL schema references
  - Updated examples with current best practices
  - Added security and performance guidelines

### Fixed
- **Package Structure**: Resolved package structure inconsistencies in test files
  - Aligned test package structure with main source
  - Fixed import statements and package declarations
- **Dependency Resolution**: Fixed GraphQL extended scalars dependency issues
  - Resolved version conflicts with transitive dependencies
  - Optimized dependency management with proper exclusions
  - Updated to compatible versions of all major dependencies

### Security
- **Secure Token Handling**: Improved security practices for access tokens
  - Enhanced OAuth flow with state validation
  - Secure storage recommendations for production deployments
  - JWT validation and verification improvements

## [1.0.0] - 2025-07-10

### Added
- **Initial Release**: Complete implementation of Shopify Spring SDK
- **Core E-Commerce Features**:
  - **Products & Collections**: Full product catalog management
    - Product CRUD operations with variants and images
    - Collection management and product associations
    - SEO optimization and metadata handling
  - **Orders & Fulfillment**: Complete order lifecycle management
    - Order creation, updates, and cancellation
    - Fulfillment tracking and shipping integration
    - Refund processing and financial management
  - **Customer Management**: Comprehensive customer data handling
    - Customer profiles and contact information
    - Customer segmentation and lifecycle tracking
    - Address management and preferences
  - **Inventory Management**: Multi-location inventory tracking
    - Real-time inventory updates and adjustments
    - Location-based inventory distribution
    - Stock level monitoring and alerts

- **Financial Operations**:
  - **Billing & Payments**: Advanced billing system integration
    - App subscription management and billing cycles
    - Usage-based charging and metered billing
    - Payment processing and transaction handling
  - **Discounts & Promotions**: Complete discount management
    - Price rules and automatic discounts
    - Coupon code generation and validation
    - Promotional campaign management

- **Store Operations**:
  - **Shipping & Fulfillment**: Comprehensive shipping solutions
    - Multiple shipping rate calculations
    - Fulfillment service integrations
    - Delivery tracking and notifications
  - **Online Store Management**: Complete storefront control
    - Theme management and customization
    - Page and blog content management
    - Navigation and SEO optimization

- **Advanced Features**:
  - **B2B & Markets**: International commerce support
    - Multi-currency and localization
    - B2B wholesale pricing and catalogs
    - Market-specific configurations
  - **Metafields & Metaobjects**: Flexible data structures
    - Custom field definitions and validation
    - Complex data relationships
    - Extended product and order attributes
  - **Webhooks & Events**: Real-time event processing
    - Comprehensive webhook subscription management
    - Event validation and processing
    - Retry mechanisms for failed deliveries
  - **Bulk Operations**: Large-scale data processing
    - Bulk data imports and exports
    - Background job processing
    - Progress tracking and error handling

- **Technical Infrastructure**:
  - **OAuth Authentication**: Complete OAuth 2.0 implementation
    - Secure token exchange and validation
    - Multi-store authentication support
    - Session management and persistence
  - **Automatic Retry Mechanisms**: Intelligent error handling
    - Rate limit detection and backoff strategies
    - Transient error recovery
    - Configurable retry policies
  - **Custom GraphQL Scalars**: Shopify-specific data types
    - Money scalar with currency support
    - DateTime handling with timezone awareness
    - ID type validation and conversion
  - **Spring Boot Auto-Configuration**: Seamless integration
    - Automatic bean configuration and wiring
    - Configuration property validation
    - Environment-specific configurations

- **Developer Experience**:
  - **Comprehensive Documentation**: Complete usage guides
    - Quick start tutorials and examples
    - API reference documentation
    - Best practices and security guidelines
  - **Type Safety**: Full type safety with Jackson serialization
    - Strongly typed models and responses
    - Validation annotations and constraints
    - Error-safe deserialization
  - **Testing Support**: Complete testing infrastructure
    - Mock server implementations
    - Test utilities and fixtures
    - Integration testing guidelines

### Technical Specifications
- **Java Compatibility**: Java 17+ support with modern language features
- **Spring Framework**: Spring Boot 3.2.0+ with reactive programming support
- **Build System**: Gradle 8.0+ with modern build practices
- **API Compatibility**: Shopify Admin GraphQL API 2024-10 (initial version)
- **Dependencies**:
  - Spring WebFlux for reactive programming
  - Jackson for JSON serialization/deserialization
  - OkHttp for HTTP client operations
  - JUnit 5 for testing framework
  - Mockito for mocking and testing
  - WireMock for HTTP service virtualization

### Quality Assurance
- **Test Coverage**: 80%+ code coverage requirement
- **Code Quality**: SonarQube integration with quality gates
- **Security**: OWASP dependency check and vulnerability scanning
- **Performance**: Load testing and performance benchmarking
- **Documentation**: Complete API documentation with examples

### Deployment & Distribution
- **GitHub Packages**: Maven repository hosted on GitHub Packages
- **Semantic Versioning**: Strict adherence to SemVer specifications
- **Release Process**: Automated CI/CD with GitHub Actions
- **Artifact Signing**: GPG signing for release artifacts
- **License**: MIT License for open-source compatibility

## [0.9.0-beta.2] - 2025-07-05

### Added
- Beta testing framework with mock Shopify responses
- Comprehensive integration tests for major workflows
- Performance benchmarking and optimization

### Fixed
- Memory leaks in WebFlux streaming operations
- Connection pooling issues under high load
- OAuth token refresh race conditions

## [0.9.0-beta.1] - 2025-07-01

### Added
- Beta release with core functionality
- Product and order management services
- Basic authentication and webhook support

### Known Issues
- Limited test coverage for edge cases
- Performance optimization needed for bulk operations
- Documentation requires completion

## [0.8.0-alpha.3] - 2025-06-25

### Added
- GraphQL client implementation with custom scalars
- Spring Boot auto-configuration
- Basic service layer architecture

### Changed
- Refactored client architecture for better separation of concerns
- Improved error handling and exception hierarchy

## [0.8.0-alpha.2] - 2025-06-20

### Added
- OAuth authentication flow implementation
- Basic product service with CRUD operations
- Project structure and build configuration

### Fixed
- Dependency version conflicts
- Package structure organization

## [0.8.0-alpha.1] - 2025-06-15

### Added
- Initial project setup and structure
- Basic Gradle configuration
- Core model classes for Shopify entities
- Initial GraphQL client implementation

---

## Development Guidelines

### Version Numbering
- **Major (X.0.0)**: Breaking API changes, architectural changes
- **Minor (X.Y.0)**: New features, backward-compatible additions
- **Patch (X.Y.Z)**: Bug fixes, documentation updates, minor improvements

### Release Process
See [PUBLISHING.md](PUBLISHING.md). The notes of a GitHub release are the section of this file for its version.

### Changelog Guidelines
- **Added**: New features and functionality
- **Changed**: Changes in existing functionality
- **Deprecated**: Soon-to-be removed features (with migration path)
- **Removed**: Features removed in this version
- **Fixed**: Bug fixes and error corrections
- **Security**: Security vulnerability fixes and improvements

### Contributing
- All changes must include appropriate changelog entries
- Breaking changes require migration documentation
- New features require comprehensive testing and documentation
- Security fixes follow responsible disclosure practices

---

**Note**: This changelog is written by hand; no workflow changes it. For detailed commit history, see the [Git log](https://github.com/astroryan/shopify-sdk-java/commits).