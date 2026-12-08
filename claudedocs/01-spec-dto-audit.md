# 01 — Dependency update, API version and DTO audit

Task 1 of 3 for `io.github.astroryan:shopify-spring-sdk` 1.2.2, branch `feature/shopify-api-refresh`, done on 2026-12-08.
Nothing was committed, pushed or published. The owner's uncommitted files were built on, not reverted.

## 1. Result in short

- **Latest stable Shopify API version: `2026-10`.** `ApiVersion.LATEST` now points to it and `RELEASE_CANDIDATE` to `2027-01`.
- **Build:** `./gradlew compileJava compileTestJava` passes before and after. `./gradlew test` passes before and after: 58 tests, 0 failures, 0 skipped, in 9 classes.
- **Dependencies:** Spring Boot 3.3.9 → 3.5.16, Gradle 8.10 → 9.9.3, and the other libraries in section 3. Four unused dependency declarations were removed.
- **DTOs:** 84 existing files under `model/**` were changed and 17 were added (535 model files now). No public member was deleted.
- **The service layer does not match the 2026-10 schema:** 150 of the 272 GraphQL documents in `service/**` are invalid against it (appendix B). That is Task 2's work and was not touched.
- **Not verified against a live shop.** Every check here is against the introspected schema and hand-written sample JSON. See section 8.

Files of this report:

| File | Content |
| - | - |
| `claudedocs/01-spec-dto-audit.md` | This report |
| `claudedocs/01-appendix-a-dto-by-package.md` | Every DTO package: what the mechanical pass changed and which differences remain |
| `claudedocs/01-appendix-b-graphql-documents.md` | Every invalid or deprecated GraphQL selection in `service/**`, with file and line |

## 2. API version

Source: <https://shopify.dev/docs/api/usage/versioning> (release schedule table, read 2026-12-08).

| Version | Accessible until | Status on 2026-12-08 |
| - | - | - |
| 2025-04, 2025-07, 2025-10 | 2026-04-16, 2026-07-16, 2026-10-16 | Unsupported |
| 2026-01 | 2027-01-16 | Stable |
| 2026-04 | 2027-04-16 | Stable |
| 2026-07 | 2027-07-16 | Stable |
| **2026-10** | 2027-10-16 | **Latest stable** |
| 2027-01 | 2028-01-16 | Release candidate |

Shopify answers a request for a retired version with the oldest accessible stable version, so the SDK's old default (`2025-04`) and the hard-coded `2023-10` and `2024-01` paths are served as `2026-01` today.

Change in `model/common/ApiVersion.java`: added `OCTOBER_25`, `JANUARY_26`, `APRIL_26`, `JULY_26`, `OCTOBER_26`, `JANUARY_27`; `LATEST = OCTOBER_26`; `RELEASE_CANDIDATE = JANUARY_27`. All existing constants are kept. `ShopifyProperties` and `ShopifyAuthContext` use `ApiVersion.LATEST`, so the SDK's default version moved from 2025-04 to 2026-10 with this change.

Schema used for the audit: introspection of `https://shopify.dev/admin-graphql-direct-proxy/{version}` and `https://shopify.dev/storefront-graphql-direct-proxy/{version}` for 2026-01, 2026-04, 2026-07, 2026-10 and 2027-01.

The REST Admin API is still documented with `/admin/api/2026-10/` paths, and its page says: "The REST Admin API is a legacy API as of October 1, 2024. Starting April 1, 2025, all new public apps must be built exclusively with the GraphQL Admin API." (<https://shopify.dev/docs/api/admin-rest>). Whether each REST resource the SDK calls still exists was not checked.

## 3. Dependencies

Versions were read from Maven Central `maven-metadata.xml` and `services.gradle.org/versions` on 2026-12-08.

### Updated

| Dependency | Old | New | Note |
| - | - | - | - |
| Spring Boot plugin and BOM | 3.3.9 | 3.5.16 | Newest 3.x. |
| `io.spring.dependency-management` | 1.1.4 | 1.1.7 | |
| `com.vanniktech.maven.publish` | 0.28.0 | 0.37.0 | `SonatypeHost` no longer exists; the build now calls `publishToMavenCentral()`. See risk R6. |
| Gradle wrapper | 8.10 | 9.9.3 | vanniktech 0.37.0 does not load on Gradle 8.10. `gradlew`, `gradlew.bat`, the wrapper jar and properties were regenerated. |
| Jackson (`jackson-databind`, `jackson-datatype-jsr310`) | 2.16.0 (explicit BOM and versions) | 2.21.4 (resolved) | The explicit `jackson-bom` platform and version pins were removed; the Spring Boot BOM decides. |
| `slf4j-api` | 2.0.9 | 2.0.18 (resolved) | Version pin removed; the Spring Boot BOM decides. |
| `graphql-java` | 21.3 | 26.2 | Not imported anywhere in `src`. See "kept although unused". |
| `graphql-java-extended-scalars` | 21.0 | 24.1 | Not imported anywhere in `src`. |
| OkHttp (`okhttp`, `mockwebserver`) | 4.12.0 | 5.5.1 | Major version, taken because the `okhttp3` and `okhttp3.mockwebserver` packages are unchanged and tests pass. Main code does not import OkHttp; only tests use MockWebServer. See risk R5. |
| jjwt (`api`, `impl`, `jackson`) | 0.12.3 | 0.13.0 | |
| BouncyCastle `bcprov-jdk18on` | 1.76 | 1.87 | Not imported anywhere in `src`. |
| `commons-lang3` | 3.13.0 | 3.22.0 | Not imported anywhere in `src`. |
| Lombok | BOM-managed | 1.18.48 | Set with the BOM property `lombok.version`. |
| JUnit Jupiter / Platform | 5.10.1 / 1.10.1 | 5.14.5 / 1.14.5 | Set with `junit-jupiter.version`, so all JUnit artifacts stay aligned. |
| Mockito (`core`, `junit-jupiter`) | 5.7.0 | 5.25.0 | Set with `mockito.version`. |
| Awaitility | 4.2.0 | 4.4.0 | Set with `awaitility.version`. Not imported anywhere in `src`. |

Other `build.gradle` changes that the Gradle upgrade forced:

- `integrationTest` now sets `testClassesDirs` and `classpath`. Gradle 9 no longer wires a custom `Test` task to the test source set; without this the task ended with `NO-SOURCE` and a successful build.
- `testRuntimeOnly 'org.junit.platform:junit-platform-launcher'` added (Gradle 9 does not add the launcher by itself).
- `exceptionFormat 'full'` → `exceptionFormat = 'full'`, and `artifacts { archives javadocJar }` → `assemble` depends on `javadocJar`. Both old forms are errors in Gradle 10.

### Removed

| Dependency | Why |
| - | - |
| `io.leangen.graphql:spqr:0.12.0` (`api`) | No class from `io.leangen` is used in `src/main` or `src/test`. Last release was in January 2024. |
| `com.github.javafaker:javafaker:1.0.2` (`testImplementation`) | No test uses `Faker`. Last release was in 2020. |
| `org.yaml:snakeyaml:2.2` (`api` and `resolutionStrategy.force`) | No source uses SnakeYAML. The pin existed for javafaker, which wanted SnakeYAML's android variant. Spring Boot still brings its own managed SnakeYAML. |
| `org.skyscreamer:jsonassert:1.5.1` (explicit line) | No test uses `JSONAssert`, and `spring-boot-starter-test` already brings it. |

Removing `spqr` and `snakeyaml` from `api` changes what consumers of the SDK get transitively. A consumer that used SPQR through this SDK must now declare it.

### Kept although unused in `src`

`graphql-java`, `graphql-java-extended-scalars`, `okhttp` (main code), `bcprov-jdk18on`, `commons-lang3` and `awaitility` are not imported by any source file. The task asked for newer versions of them, so they were updated and not removed. Recommendation for the owner: remove them from `api` in a release that announces it, because they only enlarge the consumer's classpath.

### Deferred major upgrades

| Upgrade | Newest | Why it was not taken |
| - | - | - |
| Spring Boot 4 | 4.2.0 | The task keeps the 3.x line. A new major brings a new Spring Framework and Jackson generation, and this SDK exposes Spring and Jackson types (`ObjectMapper` beans, `WebClient`, annotations on every DTO) in its public API. What exactly breaks was not tried. |
| Jackson 3 | not looked up | Named by the task as a forced public API change; it belongs with Spring Boot 4. Jackson 2 stays, at the version the Spring Boot 3.5 BOM selects. |
| JUnit 6 | 6.1.3 | A major release. Spring Boot 3.5 manages JUnit 5, and JUnit 6 was not tried with it. |
| jsonassert 2.0 | 2.0-rc1 | Release candidate only. |

## 4. Build and test results

Local JDK: OpenJDK 23.0.1. The compile target stays Java 17. The build was not run on a JDK 17.

| Step | Baseline (before any change, Gradle 8.10) | Final (Gradle 9.9.3, `--rerun-tasks`) |
| - | - | - |
| `./gradlew compileJava compileTestJava` | BUILD SUCCESSFUL | BUILD SUCCESSFUL |
| `./gradlew test` | BUILD SUCCESSFUL: 58 tests, 0 failed, 0 skipped | BUILD SUCCESSFUL: 58 tests, 0 failed, 0 skipped |
| `./gradlew integrationTest` | not run before the change | BUILD SUCCESSFUL: 5 tests, 1 passed, 4 skipped |

Failing tests: none, before or after.

Test classes in `test`: `ShopifyOAuthTest` (8), `ShopifyGraphQLClientTest` (2), `RateLimitServiceTest` (9), `BillingServiceTest` (6), `OrderServiceTest` (4), `ProductServiceTest` (6), `InMemorySessionStoreTest` (10), `SessionManagerTest` (6), `WebhookProcessorTest` (7).

`integrationTest` (tag `integration`, MockWebServer, no external service): `MockWebServer Basic Tests` 1 passed; `Shopify API Mock Integration Tests` 4 skipped. The first run of `test` on Gradle 8.10 was reported `UP-TO-DATE`, so the baseline numbers come from a second run with `--rerun-tasks`.

New compiler warnings after the update: `@MockBean` is deprecated for removal (Spring Boot 3.4+) in `ShopifyApiMockIntegrationTest.java:69` and `:72`. One Gradle deprecation remains and comes from a plugin, not from `build.gradle`: `Configuration.setVisible(boolean)` (removal planned for Gradle 11).

Additional checks that are not part of the repository (scratch programs run against the compiled classes):

- 24 assertions that read hand-written JSON in the shape of 2026-10 responses into the changed DTOs with a strict `ObjectMapper` (the one `ShopifyAutoConfiguration` builds): all pass.
- All 65 `*Connection` DTOs read `{"edges":[{"cursor":"c","node":{}}]}`: before the fix 2 returned no edges and 1 threw; now 64 keep their edges and 1 (`shipping/DeliveryLocationConnection`) has no `getEdges()` to check.

## 5. DTO audit

### 5.1 Method and numbers

A script paired each Java type under `model/**` with the schema type of the same name and compared members, JSON names, types, deprecations and enum values in all four supported versions. Before the changes: 562 Java types (518 files), 418 paired, 140 without a schema type of that name, 4 whose schema type is gone in 2026-10. Findings: 342 members that are in no supported version, 58 members that Shopify marks deprecated, 95 type differences.

Rules applied:

1. A member that Shopify marks deprecated in 2026-10 gets `@Deprecated` with Shopify's reason: 48 members.
2. A member that is in none of 2026-01 to 2026-10 gets `@Deprecated` with a note, and is not deleted: 75 members. On input types these also get `@JsonInclude(NON_NULL)` (13 members), so a field that Shopify does not define is only sent when the caller sets it. That Shopify rejects such a field when it is sent as null was not tried against a shop.
3. Enum values that 2026-10 has and the Java enum lacks are added: 18 values in 10 enums.
4. Wrong types and wrong JSON names were corrected by hand where the current type cannot hold what Shopify returns (section 5.2 and 5.3).
5. Files with snake_case JSON names are REST payloads (22 files). They were not compared mechanically. Where a GraphQL service also uses such a DTO, GraphQL names were added as `@JsonAlias`, so REST keeps working.

**No public member was deleted.** The task allows deleting members that are gone from every supported version, but 5 of them are still used by tests and a service (section 6.3), and deleting the rest would break callers' builders and constructors for no functional gain. They are marked instead, and section 6.5 lists them for removal in the next major version.

After the changes the same script reports 9 unannotated deprecated members (all in REST-shaped files or on types handled by hand), 225 members not in the schema and left unmarked, and 83 type differences. Appendix A lists each one. They are almost all of three kinds: REST-shaped files, Java classes that flatten a GraphQL union or interface, and fields typed as `JsonNode` or as an SDK class with another name.

### 5.2 Public fields whose Java type changed (these break callers)

Each of these could not be deserialised from a 2026-10 response with its old type.

| DTO field | Old type | New type | Schema type |
| - | - | - | - |
| `customer.Customer.amountSpent` | `MoneyScalar` | `MoneyV2` | `MoneyV2!` |
| `collection.Collection.productsCount` | `Integer` | `Count` | `Count` |
| `product.Collection.productsCount` | `Integer` | `Count` | `Count` |
| `b2b.Company.contactsCount`, `.locationsCount`, `.ordersCount` | `Integer` | `Count` | `Count` |
| `b2b.CompanyLocation.ordersCount` | `Integer` | `Count` | `Count` |
| `shipping.DeliveryProfile.productVariantsCount` | `Integer` | `Count` | `Count` |
| `market.MarketWebPresence.defaultLocale` | `String` | `ShopLocale` | `ShopLocale!` |
| `market.MarketWebPresence.alternateLocales` | `List<String>` | `List<ShopLocale>` | `[ShopLocale!]!` |
| `payment.ShopifyPaymentsAccount.balance` | `Balance` | `List<MoneyV2>` | `[MoneyV2!]!` |
| `refund.Refund.transactions` | `List<RefundTransaction>` | `Connection<RefundTransaction>` | `OrderTransactionConnection!` |
| `order.Order.shippingLines` | `List<ShippingLine>` | `Connection<ShippingLine>` | `ShippingLineConnection!` |
| `order.OrderLineItem.weight` | `Double` | `Weight` | `Weight` (field exists from 2026-04) |
| `shipping.ShippingLine.discountedPrice`, `.originalPrice` | `MoneyScalar` | `MoneyV2` | `MoneyV2!` (deprecated) |
| `metaobject.MetaobjectFieldDefinition.type` | `String` | `MetafieldDefinitionType` | `MetafieldDefinitionType!` |
| `webhook.WebhookSubscription.apiVersion` | `String` | `WebhookSubscriptionApiVersion` | `ApiVersion!` |

Other changes that callers can notice:

- `metafield.MetafieldType` is now written and read as Shopify's value (`single_line_text_field`), not as the constant name (`SINGLE_LINE_TEXT_FIELD`). Reading still accepts the constant name. An unknown type is read as `null`; before, every real metafield failed because Shopify never sends the constant name.
- Classes with `@AllArgsConstructor` that gained fields have a longer constructor: `Customer`, `Order`, `OrderLineItem`, `TaxLine`, `Product`, `WebhookSubscription`, `WebhookSubscriptionInput`, `DiscountCodeBasicInput`, `InventoryItem`, `InventoryLevel`, `Metafield`, `AppSubscription`, `shipping.ShippingLine`. Main and test sources still compile, so nothing in `src` calls these constructors.
- `billing.AppSubscription.isActive()` and its five sibling methods now compare the status without regard to case. GraphQL returns `ACTIVE`; the methods compared with `active` and were always false for GraphQL data.

### 5.3 Changes by domain package (hand-made; the mechanical ones are in appendix A)

**product** (product and variant model, options)
- `Product`: added `variantsCount` (`Count`), `options` (`List<ProductOption>`), `variants` (`Connection<ProductVariant>`), `category` (`TaxonomyCategory`). `totalVariants` is marked deprecated.
- New: `ProductVariant`, `ProductOption`, `ProductOptionValue`, `SelectedOption`, `ProductVariantInventoryPolicy`. The model had no Admin variant or option DTO. `ProductVariant.barcode` is marked deprecated (Shopify deprecates it from 2026-10 in favour of `barcodes`).
- `ProductStatus`: added `UNLISTED`.
- `product.Collection`: `productsCount` retyped; `storefrontId` deprecated; `publishedAt`, `availablePublicationCount`, `onlineStoreUrl`, `onlineStorePreviewUrl` marked as not in the schema.
- `product.CollectionConnection`: `edges` was never filled when reading JSON; fixed with `@JsonSetter("edges")` like `OrderConnection`.

**inventory**
- `InventoryItem` (REST-shaped, also filled from GraphQL): GraphQL names accepted as aliases for `createdAt`, `updatedAt`, `requiresShipping`, `countryCodeOfOrigin`, `provinceCodeOfOrigin`, `harmonizedSystemCode`, `duplicateSkuCount`; added `unitCost` (`MoneyV2`), the GraphQL counterpart of REST `cost`.
- `InventoryLevel` (REST-shaped, also filled from GraphQL): added `id` and `quantities` (`List<InventoryQuantity>`); alias for `updatedAt`. The GraphQL type has no `available`; quantities are named.
- New: `InventoryQuantity`.
- Not changed: `InventoryItem.countryHarmonizedSystemCodes` is an array in REST and a connection in GraphQL.

**fulfillment** (fulfillment orders)
- `FulfillmentStatus`: `PENDING` and `OPEN` marked deprecated.
- `FulfillmentOrder` keeps its `JsonNode` fields; they can hold what Shopify returns. Its fields are valid in 2026-10.
- `Fulfillment` is a REST DTO and was left as it is.

**checkout**
- `abandonedcheckout.AbandonedCheckout`: `totalPrice` and `currencyCode` marked as not in the schema; added `totalPriceSet`.
- Checkout branding: `CheckoutBrandingColorScheme.background/foreground/accent`, `CheckoutBrandingDesignSystem(Input).colorPalette` and the four fields of `CheckoutBrandingFontGroupInput` are marked as not in the schema (the inputs also `NON_NULL`). The replacement shapes (`CheckoutBrandingCornerRadiusVariables`, `customFontGroup`/`shopifyFontGroup`, colour schemes) were not modelled.

**customer** (marketing consent)
- `Customer`: `email`, `phone`, `emailMarketingConsent`, `smsMarketingConsent`, `addresses` marked deprecated; `ordersCount` marked as removed; added `numberOfOrders` (`Long`), `defaultEmailAddress`, `defaultPhoneNumber`; `amountSpent` retyped.
- New: `CustomerEmailAddress`, `CustomerPhoneNumber`, `CustomerSmsMarketingConsent`, `CustomerMarketingConsentState`.
- SMS consent across versions: `CustomerPhoneNumber.smsMarketingConsent` exists only from 2026-10. Shopify marks the flat `CustomerPhoneNumber.marketing*` fields deprecated in every supported version, although in 2026-01 to 2026-07 they are the only way to read SMS consent from that type. Both shapes are modelled and the notes say so.
- `CustomerInput.addresses` and `CustomerSmsMarketingConsentInput.consentCollectedFrom` are not input fields in any supported version: marked and `NON_NULL`.
- `CustomerPaymentMethod.revokeUrl` and `.isDefault` marked as not in the schema.

**discount**
- `DiscountCodeBasicInput`: `customerSelection` is not an input field in any supported version: marked and `NON_NULL`; added `context` with the new `DiscountContextInput`.
- `DiscountCodeNode`: `code`, `usageLimit`, `asyncUsageCount`, `updatedAt` marked as not in the schema (they live on `codeDiscount`).
- `PriceRule` and `DiscountCode` are REST DTOs and were left. The GraphQL `PriceRule` types exist in 2026-01 to 2026-07 and are gone in 2026-10.

**metafield**
- `MetafieldType`: JSON form fixed (see 5.2); 76 documented types added (identifier, link, language, the missing reference types, measurement types and their list forms), from <https://shopify.dev/docs/apps/build/custom-data/metafields/list-of-data-types>.
- `Metafield` (REST-shaped, also filled from GraphQL): aliases for `createdAt` and `updatedAt`; added `ownerType`, `compareDigest`, `jsonValue`; `description` marked deprecated.
- New: `MetafieldDefinitionType`, used by `metaobject.MetaobjectFieldDefinition.type`.

**webhook** (subscriptions and topics)
- `WebhookSubscription`: added `uri`, `filter`, `name` (from 2026-04); `callbackUrl` and `endpoint` marked deprecated; `privateMetafieldNamespaces` marked as removed; `apiVersion` retyped.
- `WebhookSubscriptionInput`: added `uri`, `filter`, `name` (`NON_NULL`, because it does not exist in 2026-01); `callbackUrl` and `privateMetafieldNamespaces` are not input fields in any supported version: marked and `NON_NULL`.
- New: `WebhookSubscriptionApiVersion`.
- Topics are in `com.shopify.sdk.webhook.WebhookEventType`, outside `model/**`, so it was audited and not changed: see section 6.

**order**
- `Order`: `financialStatus`, `fulfillmentStatus`, `orderNumber`, `currentSubtotalPrice`, `currentTotalTax` marked as not in the schema; `totalPrice`, `subtotalPrice`, `totalShippingPrice`, `totalTax` marked deprecated; added `displayFinancialStatus`, `displayFulfillmentStatus`, `number`, `currentSubtotalPriceSet`, `currentTotalTaxSet`, `currentTotalPriceSet`, `totalPriceSet`, `subtotalPriceSet`, `totalShippingPriceSet`, `totalTaxSet`; `shippingLines` retyped.
- New: `OrderDisplayFinancialStatus`, `OrderDisplayFulfillmentStatus`.
- `OrderLineItem` (the Admin type is `LineItem`): `giftCard`, `originalTotalPrice`, `discountedTotalPrice` marked as not in the schema; `fulfillmentStatus`, `fulfillableQuantity`, `originalUnitPrice`, `discountedUnitPrice`, `totalDiscount` marked deprecated; added `isGiftCard` and the five `*Set` fields; `weight` retyped.
- `OrderLineItemConnection`: `edges` was never filled when reading JSON; fixed.
- `order.ShippingLine` (REST names, used by the GraphQL `Order`): GraphQL names accepted as aliases for `originalPriceSet`, `carrierIdentifier`, `discountedPriceSet`, `taxLines`, `deliveryCategory`.
- `TaxLine`: `price` marked deprecated; added `priceSet`.
- `OrderCancelReason`: added `DECLINED`, `STAFF`.
- `OrderFinancialStatus` and `OrderFulfillmentStatus` were left: they have no Admin enum of that name.

**Other packages** (appendix A has the members)
- **b2b**: three `Count` retypes; `CompanyContact.roles` not in schema; `CompanyLocation.taxExemptions` deprecated.
- **billing**: `AppSubscription` accepts the GraphQL names `createdAt`, `trialDays`, `returnUrl`, `lineItems`, gained `currentPeriodEnd`, and its status methods ignore case. `AppSubscriptionConnection` threw `ClassCastException` when read from JSON; fixed.
- **collection**: `CollectionRuleColumn` +5 values, `CollectionSortOrder` +`MOST_RELEVANT`; `ruleSet` deprecated; `publishedAt` not in schema.
- **market**: `Market.enabled`, `.primary`, `.regions`, `.webPresence` deprecated; `updatedAt` not in schema; `MarketWebPresence` retyped.
- **marketing**: `MarketingActivityStatusBadgeType` +`CRITICAL`; `MarketingTactic.DIRECT` not a value; three fields deprecated.
- **onlinestore**: `MenuItemType` +`METAOBJECT`, `CUSTOMER_ACCOUNT_PAGE` and `ACCOUNT` not a value; `ThemeRole` +`ARCHIVED`, `LOCKED`, `MOBILE` (deprecated); `Article.contentHtml`/`.seo`, `Blog.commentable`/`.feedburnerUrl`/`.seo`, `Page.bodyHtml`/`.seo`, `Menu.itemsCount` and four `ArticleAuthor` fields not in schema.
- **payment**: `DisputeStatus` +`PREVENTED`, `CHARGE_REFUNDED` deprecated; `balance` retyped; `chargeStatementDescriptor` deprecated.
- **returns**: `ReturnStatus` +`CANCELED` (`CANCELLED` was never a value), `ReturnReason` +`UNKNOWN`; `ReturnInput.notifyCustomer` and `ReturnLineItemInput.returnReason` are not input fields: marked and `NON_NULL`; `ReturnLineItem.returnReason` deprecated.
- **shipping**: `DeliveryProfile.active`, `.hasUnparsedRates`, `DeliveryMethodDefinition.methodDefinitionType` not in schema; `ShippingLine` gained `originalPriceSet` and `discountedPriceSet`.
- **shop**: `Shop.billingAddress`, `ShopPlan.displayName` and five `ShopFeatures` fields deprecated; `ShopFeatures.multiLocation` not in schema.
- **storefront** (compared with the Storefront schema): 10 files, deprecations and members not in the schema; `SearchType.COLLECTION` and `.QUERY` are not values.
- **businessentity, deliverypromise, pricelist, publication, staff, storecredit, validation**: one to four members each marked.

### 5.4 Corrections of the mechanical pass

Pairing by name was wrong in these places, and they were handled by hand:

- `refund.RefundShippingInput.amount` was first marked as not in the schema. The class is used as `RefundInput.shipping`, which is the schema's `ShippingRefundInput` and has `amount`. The mark was removed.
- `billing.AppSubscriptionConnection.appSubscriptionEdges` is a private holder, not a JSON field. The mark was removed.
- `order.OrderFinancialStatus`, `order.OrderFulfillmentStatus` and `order.OrderLineItem` were paired with Storefront types; `storefront.product.ProductFilter` models the `Filter` object, not the `ProductFilter` input. None of these got mechanical marks.
- `id` on `DiscountCodeBasic` and `DiscountAutomaticBasic`, `__typename`, and members that belong to the implementations of an interface (`CartDiscountAllocation.title/code`, `MarketRegion.code`, `Catalog.updatedAt`) were not marked.

### 5.5 Deprecation notes whose replacement the DTO does not have

These members carry Shopify's "use X" reason, and the DTO has no field `X` yet. Task 2 should add the field together with the query change: `CompanyLocation.taxSettings`, `collection.Collection.sources`, `Market.status`, `Market.webPresences`, `MarketingActivity.marketingChannelType`, `MarketingActivity.statusBadgeTypeV2`, `MarketingEvent.marketingChannelType`, `ShopifyPaymentsAccount.chargeStatementDescriptors`, `ProductVariant.barcodes`, `ReturnLineItem.returnReasonDefinition`, `Shop.shopAddress`, `ShopPlan.publicDisplayName`, storefront `Article.authorV2`, storefront `ProductOption.optionValues`, and `Publication.name`/`.app` (replacements are on `Catalog` and `AppCatalog`).

## 6. Task 2 must handle (service layer, queries, clients)

### 6.1 Hard-coded API versions

| File | Lines | Version |
| - | - | - |
| `client/StorefrontGraphQLClient.java` | 25 | `2024-01` |
| `client/rest/RestClientImpl.java` | 115, 117 | `/api/2024-01` |
| `service/billing/BillingService.java` | 215, 229, 242, 255, 260, 274, 287 | `/admin/api/2023-10` |
| `service/discount/DiscountService.java` | 12 places from 28 to 191 | `/admin/api/2023-10` |
| `service/draftorder/DraftOrderService.java` | 8 places from 24 to 129 | `/admin/api/2023-10` |
| `service/fulfillment/FulfillmentService.java` | 8 places from 23 to 129 | `/admin/api/2023-10` |
| `service/giftcard/GiftCardService.java` | 7 places from 24 to 120 | `/admin/api/2023-10` |
| `service/inventory/InventoryService.java` | 229, 246, 263, 284, 305 | `/admin/api/2023-10` |
| `service/location/LocationService.java` | 23, 39, 54 | `/admin/api/2023-10` |
| `service/metafield/MetafieldService.java` | 7 places from 212 to 299 | `/admin/api/2023-10` |
| `service/scripttag/ScriptTagService.java` | 7 places from 26 to 148 | `/admin/api/2023-10` |

The task description named only the first three files; the other eight have the same problem.

### 6.2 GraphQL documents that are invalid in 2026-10

272 documents in 59 files were parsed and checked: 150 have at least one error, 46 select deprecated fields, none failed to parse. Appendix B has every error with file and line. Services with errors, most errors first:

| Service | Documents | Invalid | Errors |
| - | - | - | - |
| `order/OrderService` | 4 | 4 | 18 |
| `onlinestore/BlogService` | 7 | 6 | 15 |
| `shipping/ShippingService` | 6 | 6 | 13 |
| `mobileplatform/MobilePlatformAppService` | 5 | 4 | 12 |
| `customer/CustomerService` | 12 | 8 | 11 |
| `returns/ReturnService` | 8 | 8 | 10 |
| `abandonedcheckout/AbandonedCheckoutService`, `bulk/BulkOperationService`, `collection/CollectionService`, `location/LocationGraphQLService`, `orderedit/OrderEditService`, `storefront/StorefrontCartService`, `validation/ValidationService` | 4 to 9 each | 3 to 8 each | 8 each |
| `b2b/CompanyService`, `deliverypromise/DeliveryPromiseService`, `inventory/InventoryService` | | | 7 each |
| 32 more services | | | 1 to 6 each |

Services whose documents have no error: `app`, `discount/DiscountGraphQLService`, `file`, `invoice`, `publication`, `refund`, `storefront/StorefrontCustomerService`, `subscription`, `tag`, `transaction`, `translation`.

The ones that the priority DTO areas depend on:

- **Product** (`ProductService`:144, :199): `productCreate` and `productUpdate` no longer take `input`. They take `product` (`ProductCreateInput`, `ProductUpdateInput`); variants go through `productVariantsBulkCreate`/`productVariantsBulkUpdate` or `productSet`. The model has no DTO for these inputs. Queries select the deprecated `totalVariants`; `variantsCount { count }`, `options` and `variants` are now on the DTO and are not selected yet.
- **Inventory** (`InventoryService`:25, :63, :100, :119): `QueryRoot.inventoryLevels`, `inventoryAdjustQuantity` and `inventoryBulkAdjustQuantityAtLocation` do not exist. Use `inventoryItem.inventoryLevels`, `inventoryAdjustQuantities` or `inventorySetQuantities`. `countryHarmonizedSystemCodes` is a connection.
- **Order** (`OrderService`:38, :152, :213, :251): `financialStatus`, `fulfillmentStatus`, `orderNumber`, `currentSubtotalPrice`, `currentTotalTax`, `LineItem.giftCard`, `.originalTotalPrice`, `.discountedTotalPrice` do not exist; `LineItem.weight` needs a selection; `orderCancel` has no `refund` argument, requires `restock`, and its payload has no `order`.
- **Customer** (`CustomerService`, 8 documents): `ordersCount` does not exist (`numberOfOrders`); `customerMerge`, `customerAddressCreate/Update/Delete` payloads and arguments changed; `CustomerPaymentMethod.revokeUrl` does not exist.
- **Fulfillment orders** (`FulfillmentGraphQLService`:27, :39): `assignedLocation`, `destination`, `lineItems`, `fulfillments` are selected without sub-fields. `fulfillmentCreateV2` and `fulfillmentTrackingInfoUpdateV2` are deprecated.
- **Webhooks** (`WebhookSubscriptionService`:29): `apiVersion` needs `{ handle displayName supported }`; all five documents select the deprecated `callbackUrl`; select `uri`.
- **Metafields** (`MetafieldService`): 2 errors and 5 deprecated selections.
- **Checkout** (`CheckoutBrandingService`): 2 errors in 2 documents; `AbandonedCheckoutService`: 8 errors.

### 6.3 Code that uses members now marked `@Deprecated`

| Member | Used in |
| - | - |
| `SearchType.COLLECTION`, `SearchType.QUERY` (not Storefront values) | `service/storefront/StorefrontSearchService.java:139` |
| `Order.financialStatus`, `.fulfillmentStatus`, `.orderNumber`, `.totalPrice`; `Customer.email` | tests only, see section 7 |

Main and test sources compile with the 15 retyped fields of section 5.2, so no code in `src` depends on their old types.

### 6.4 Problems outside `model/**` that the DTO audit showed

- **Two `ObjectMapper` beans with different rules.** `JacksonConfiguration.objectMapper()` is `@Primary`, uses `SNAKE_CASE` naming and ignores unknown properties. `ShopifyAutoConfiguration.shopifyObjectMapper()` is a plain mapper that fails on unknown properties. Under the snake_case mapper a GraphQL DTO field without `@JsonProperty` is read from a snake_case name, so a field such as `AbandonedCheckout.abandonedCheckoutUrl` stays empty. `AbandonedCheckout` and `MetaobjectFieldDefinition` are written that way; how many other DTOs are was not counted. Which mapper each service gets was not traced.
- **Unknown enum values.** Neither mapper enables `READ_UNKNOWN_ENUM_VALUES_AS_NULL`. Enums without a tolerant `@JsonCreator` fail on a value that Shopify adds in a later version. 10 enums were missing values today.
- **Webhook topics** (`webhook/WebhookEventType.java`, 75 constants; the 2026-10 `WebhookSubscriptionTopic` has 234): `FULFILLMENT_SERVICES_CREATE`, `FULFILLMENT_SERVICES_UPDATE`, `FULFILLMENT_SERVICES_DELETE` and `DOMAINS_DELETE` are not topics in 2026-10. 163 topics are missing. No topic is deprecated in 2026-10.
- **REST-shaped DTOs used by GraphQL services**, left as they are apart from the aliases above: `giftcard.GiftCard` with `GiftCardGraphQLService` (for example `balance` is `BigDecimal`, the schema has `MoneyV2`), `location.Location` with `LocationGraphQLService`, `billing.AppSubscriptionLineItem.plan` (`String`, the schema has the object `AppPlanV2`), `billing.UsageRecord`.
- **Java types without a schema type of the same name** (141) were not compared. Their likely counterparts exist in 2026-10 under other names: `CustomerAddress` → `MailingAddress`, `onlinestore.Theme` → `OnlineStoreTheme`, `payment.Payout` → `ShopifyPaymentsPayout`, `payment.PaymentDispute` → `ShopifyPaymentsDispute`, `transaction.Transaction` → `OrderTransaction`, `shipping.CarrierService` → `DeliveryCarrierService`, `customer.CustomerSegment` → `Segment`, `subscription.SubscriptionContractStatus` → `SubscriptionContractSubscriptionStatus`, `discount.DiscountValueInput` → `DiscountCustomerGetsValueInput`, `analytics.ShopifyqlResponse` → `ShopifyqlQueryResponse`.
- **Inputs that are not `NON_NULL`.** Only removed input fields and `WebhookSubscriptionInput.name` were guarded. Any other input field that exists in 2026-10 and not in the version a caller configures is still sent as `null`.
- **Documentation not updated** (outside the files this task may edit): `README.md`, `CHANGELOG.md`, `PUBLISHING.md`, `MAVEN_CENTRAL_SETUP.md`, `TEST_SETUP.md`. They were not read for stale version or publishing instructions.

### 6.5 Members to delete in the next major version

All members marked "Not a field of …", "Not a value of …" or "Removed by Shopify" (75 by the mechanical pass, plus `OrderLineItem.giftCard`, `.originalTotalPrice`, `.discountedTotalPrice`) are in no supported API version. They can be deleted once the services and tests in 6.3 and 7 stop using them.

## 7. Task 3 must handle (tests and fixtures)

| What | Where | Why |
| - | - | - |
| Uses `Order.totalPrice`, `.financialStatus`, `.fulfillmentStatus`, `Customer.email` | `service/order/OrderServiceTest.java:67`, `:95`, `:96`, `:97` | Removed or deprecated fields; the test data should use `displayFinancialStatus`, `displayFulfillmentStatus`, `totalPriceSet`, `defaultEmailAddress`. |
| Uses `Order.orderNumber`, `.totalPrice`, `.financialStatus` | `integration/ShopifyApiIntegrationTest.java:225`–`228`, `integration/ShopifyApiMockIntegrationTest.java:159`–`162` | Same. |
| `ApiVersion.JANUARY_24` | `config/MockWebServerTestConfiguration.java:60`, `config/ShopifyTestConfiguration.java:52`, `integration/SimplifiedShopifyIntegrationTest.java:60`, `:85` | A retired version. |
| `/api/2024-01` in a mocked path | `config/MockWebServerTestConfiguration.java:218` | Must follow the version Task 2 configures. |
| `"2024-01"` as webhook API version | `webhook/WebhookProcessorTest.java:64`, `:98` | A retired version. |
| `@MockBean` | `integration/ShopifyApiMockIntegrationTest.java:69`, `:72` | Deprecated for removal since Spring Boot 3.4; use `@MockitoBean`. |
| 4 skipped tests | `Shopify API Mock Integration Tests` | Skipped in the final run; not checked why, and not run before the change. |
| No DTO deserialisation tests | — | The 58 tests passed before and after although 150 documents and many DTOs do not match the API, so they do not exercise the wire format. The scratch checks of section 4 are the cases to turn into tests: the changed DTOs, the three repaired connections, `MetafieldType`, the `NON_NULL` inputs. |
| `integrationTest` task | `build.gradle` | It needed explicit wiring on Gradle 9. A new custom `Test` task needs the same two lines. |
| Fixtures | `src/test/resources` | Holds only `application-test.properties` and the Mockito `MockMaker` file; JSON fixtures are inline strings in the tests above. |

`ShopifyApiIntegrationTest`, `SimpleApiIntegrationTest` and `SimplifiedShopifyIntegrationTest` were not run on their own and not read, so whether they need a real shop is not established. The JaCoCo rule (minimum 0.80) was not run.

## 8. Not verified, and open risks

Not verified:

- **No call to a real shop.** Schema introspection shows shapes, not behaviour: access scopes, rate limits, what a mutation really accepts, and how Shopify falls forward from a retired version were not exercised.
- **Sample JSON was written by hand** from the schema for the scratch checks. It is not recorded Shopify output.
- **REST DTOs** (22 files) were not compared with the REST reference.
- **141 Java types** without a schema type of the same name were not compared (6.4).
- **Storefront DTOs** got only the mechanical pass.
- **Argument values and variable contents** of the GraphQL documents were not checked, only names and required arguments.
- **JDK 17.** The build ran on JDK 23 with target 17.
- **Publishing** with vanniktech 0.37.0 was not run. Only `assemble` and `generatePomFileForMavenPublication` were run.
- **CI workflows** under `.github` were not read; they may pin a Gradle or Java version.
- Whether **graphql-java 26.2** runs on Java 17 was not checked; nothing in `src` loads it.

Open risks:

- **R1 — 15 retyped public fields** (5.2) break source compatibility for SDK users. They were unusable against a current API, but the version number should say so (a major or at least minor bump with changelog).
- **R2 — default API version jumped from 2025-04 to 2026-10** through `ApiVersion.LATEST` while 150 documents are invalid in 2026-10. Until Task 2 is done, the services with invalid documents fail at Shopify with a schema error. Requests for 2025-04 were already answered by 2026-01 through fall-forward, and the DTO members marked "not in schema" are absent there too; the documents themselves were only checked against 2026-10.
- **R3 — `MetafieldType` JSON form changed.** Anything that stored or compared the old constant-name form sees a different string when writing.
- **R4 — pairing by name** produced at least two wrong marks that were caught (5.4). Others may remain among the 75 "not in schema" marks; each is a `@Deprecated` annotation, so the cost of a wrong one is a warning, not a behaviour change. The 13 `NON_NULL` inputs do change behaviour: such a field is no longer sent when it is null.
- **R5 — OkHttp 5 and graphql-java 26 are major upgrades of `api` dependencies.** Consumers get them and their own transitive dependencies, which were not compared with those of the old versions. The SDK's main code imports neither.
- **R6 — publishing.** Snapshots used the S01 OSSRH host; `publishToMavenCentral()` now sends snapshots and releases through the Central Portal. Credentials and the `PUBLISHING.md` steps may need to change.
- **R7 — Gradle 9.** Contributors and CI need a JDK that Gradle 9.9.3 supports to run the build.

## 9. How the evidence was produced

All scripts are outside the repository, in the session scratch directory `/private/tmp/claude-501/-Users-ryankim-Workspace-etc-ryanium-proj-ryan-shopify-connector-java/1d564e62-b432-483f-9337-bbb25b2007f4/scratchpad/`:

| File under that directory | Purpose |
| - | - |
| `schema/admin-*.json`, `schema/storefront-*.json` | Introspection results for five versions |
| `tools/audit.py`, `audit.json`, `audit-after.json` | DTO comparison before and after |
| `tools/apply.py`, `changes.json`, `tools/inputs_fix.py`, `inputs.json` | The mechanical pass and its record |
| `tools/edits1.json` … `edits6.json`, `tools/retype.py` | The exact text replacements of the hand-made type changes |
| `tools/queries.py`, `queries.json` | GraphQL document check (appendix B) |
| `tools/topics.py`, `tools/refs.py`, `tools/notes.py`, `tools/connections.py` | Webhook topics, users of marked members, note check, connection survey |
| `verify/DtoCheck.java`, `verify/ConnCheck.java` | The scratch deserialisation checks of section 4 |

That directory belongs to this session and can disappear. If Task 2 or Task 3 should reuse the scripts, copy them into the repository first.
