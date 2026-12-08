# 02 — Service layer, clients and optimisation for Shopify API 2026-10

Task 2 of 3 for `io.github.astroryan:shopify-spring-sdk`, branch `feature/shopify-api-refresh`, done on 2026-12-08.
It builds on `claudedocs/01-spec-dto-audit.md`. I committed, pushed and published nothing.

**Nothing here was run against a real Shopify store.** Every check is against the introspected schemas
that Task 1 saved, the shopify.dev pages named below, local unit tests and a local mock server.

## 1. Result in short

- **GraphQL documents:** 150 of 272 were invalid against 2026-10. Now every document that the SDK sends is
  valid against Admin and Storefront 2026-10, and also against 2026-01, 2026-04, 2026-07 and 2027-01 (section 2).
- **Build:** `./gradlew compileJava compileTestJava` passes. `./gradlew test` passes: 85 tests, 0 failures,
  0 errors, 0 skipped, in 16 classes (was 58 tests in 9 classes). Failing tests: none.
- **Hard-coded versions:** none left. All 11 files of Task 1's table use the configured `ApiVersion`.
- **REST:** every REST endpoint the SDK calls was looked up in the 2026-10 REST reference (section 7).
  Billing stays on REST for recurring and one-time charges, because those endpoints still exist.
- **Files changed by this task:** 92 — 78 under `src/main/java` (55 service, 11 model, 5 client, 2 config,
  2 ratelimit, 1 retry, 1 auth, 1 webhook), 11 under `src/test/java` (7 new, 4 changed), `README.md`,
  `CHANGELOG.md`, `src/main/resources/application.properties.example`.
- **A commit appeared during the task that I did not make:** `fd78905` "Snapshots Shopify API 2026-10 refresh:
  dependencies and DTOs done, service layer in progress" (author Jiheon Kim, 17:56). It holds Task 1's work
  and my changes up to that moment. What I changed after it is uncommitted in the working tree.

## 2. Evidence for the GraphQL documents

### 2.1 Task 1's `queries.py`, before and after

| Run | Summary line |
| - | - |
| Before | `documents=272 withErrors=150 withDeprecations=46 unparsed=0 files=59` |
| After | `documents=279 withErrors=45 withDeprecations=41 unparsed=0 files=59` |

The 45 that `queries.py` still reports are not invalid documents that the SDK sends. They are of four kinds:

| Count | Kind | Why `queries.py` reports it |
| - | - | - |
| 26 | Document built from a Java constant (`"..." + FIELDS + "..."` or `.formatted(FIELDS)`) | The tool replaces the constant with the field name `dynamicPlaceholder`, which no type has. Every error in these 26 documents is that placeholder. |
| 15 | Document that starts with a fragment constant (`CART_FRAGMENT + """..."""`) | The tool checks the operation without the fragment and reports `unknown fragment`. |
| 2 | `StorefrontAccessTokenService` (2 mutations) | The tool picks the Storefront schema for every path that contains "storefront". These are Admin mutations and are valid in the Admin schema. Task 1's report counted them as invalid for the same reason. |
| 2 | `CollectionService` lines 93 and 103 | Intended: the `input: CollectionInput!` form of `collectionCreate`/`collectionUpdate`, sent only when the configured version is older than 2026-07 (section 2.3). |

Files of the 26: `AbandonedCheckoutService` (2), `CheckoutBrandingService` (2), `GiftCardGraphQLService` (1),
`LocationGraphQLService` (4), `MarketingService` (3), `OrderEditService` (4), `StaffMemberService` (2),
`StorefrontArticleService` (5), `StorefrontMetaobjectService` (3). Files of the 15: `StorefrontCartService` (8),
`StorefrontCollectionService` (3), `StorefrontProductService` (4). Ten of the 26 are new: I wrote the shared
selections of `AbandonedCheckoutService`, `LocationGraphQLService` and `OrderEditService` as constants.

### 2.2 A stricter validator, `queries2.py`

Because `queries.py` cannot follow constants, I wrote `queries2.py` (same parser, copied from Task 1). It adds:
constants, local `String` variables, `+`, `.formatted(..)` and `String.format(..)` are resolved; every `$variable`
must be declared, used, and of a type that fits the argument; fragments must match the type they are spread on;
the Admin schema is used for `storefrontaccesstoken`; and a cost estimate (section 8.1).

| Schema | `queries2.py` summary line | Documents with errors |
| - | - | - |
| 2026-10 before | `documents=272 withErrors=134 withDeprecations=64 unparsed=0 dynamic=1 files=59` | 134 |
| 2026-10 after | `documents=279 withErrors=2 withDeprecations=59 unparsed=0 dynamic=1 files=59` | the 2 legacy collection documents |
| 2026-07 after | `documents=279 withErrors=2 withDeprecations=59 ...` | the 2 legacy collection documents |
| 2026-04 after | `documents=279 withErrors=2 withDeprecations=58 ...` | the 2 new collection documents |
| 2026-01 after | `documents=279 withErrors=2 withDeprecations=58 ...` | the 2 new collection documents |
| 2027-01 (release candidate) after | `documents=279 withErrors=2 withDeprecations=59 ...` | the 2 legacy collection documents |

The stricter check found errors that `queries.py` cannot see, and they are fixed too: wrong variable types in
`cartDiscountCodesUpdate` and `cartNoteUpdate`, the Storefront `url` fields, `MetaobjectSEO`, `StaffMember.avatar`
and `permissions`, `MarketingActivity.channel`, `CheckoutBrandingDesignSystem.colorPalette`.

### 2.3 Documents left invalid, and documents not checked

- **Left invalid in 2026-10, on purpose (2):** `CollectionService.COLLECTION_CREATE_WITH_INPUT` and
  `COLLECTION_UPDATE_WITH_INPUT`. Shopify changed `collectionCreate` and `collectionUpdate` in 2026-07 from
  `input: CollectionInput!` to `collection: CollectionCreateInput` / `CollectionUpdateInput`. No single document is
  valid in all four supported versions, so the service picks the document by `ShopifyGraphQLClient.getApiVersion()`.
- **Built at runtime, so only partly checked (1):** `StorefrontSearchService.predictiveSearch` puts the search types
  into the document as text (`types: [%s]`). The rest of the document is checked; the values are the names of the
  SDK enum `SearchType`, which are the five values of the Storefront enum `PredictiveSearchType`.
- **Not checked at all:** the query and mutation strings that callers pass to `BulkOperationService.runQuery` and
  `runMutation`, and the contents of every variable (input objects built in Java). I checked input field names by
  hand against the schema for the operations I changed, not for the ones that had no error.
- **Directives:** the introspection result has no directive list, so `@idempotent` is checked only against the
  shopify.dev page of `inventoryAdjustQuantities`.

Scripts and results are in the session scratch directory
`/private/tmp/claude-501/-Users-ryankim-Workspace-etc-ryanium-proj-ryan-shopify-connector-java/da63e61c-a974-4253-83da-ad53ee78e3b6/scratchpad/`:
`tools/queries2.py`, `tools/gql.py`, `tools/hist.py`, `tools/dto.py`, `tools/topics2.py`, `queries-before.json`,
`queries-after.json`, `q2-before.json`, `q2-<version>.json`, `topics-page.tsv`, `verify/ConnReuse.java`.
The directory belongs to this session and can disappear; copy it if Task 3 should reuse it.

Usage: `python3 -I <dir>/tools/queries2.py <repo>/src/main/java/com/shopify/sdk <task1-evidence>/schema 2026-10 <out.json> -v -c`
(`-v` prints the problems, `-c` the documents whose estimated cost is over 1,000).

## 3. Decisions that apply to many services

1. **Valid in all supported versions.** A selection or argument is used only if it exists in 2026-01, 2026-04,
   2026-07 and 2026-10. That is why `LineItem.weight` (from 2026-07), `Collection.sources` (from 2026-07),
   `WebhookSubscription.name` (from 2026-04) and `CustomerPhoneNumber.smsMarketingConsent` (from 2026-10) are
   not selected. The one operation that cannot be written for all versions is the collection pair above.
2. **Deprecated but still valid fields stay selected, and the replacement is selected next to them**, so existing
   getters keep their values. 59 documents still select a deprecated field (list in section 9). None of them is
   gone in 2027-01.
3. **Fields that no longer exist are removed from the selection.** Their DTO members stay and are `null`.
4. **List queries stay cheap.** Shopify rejects a query whose requested cost is over 1,000 points. A list node may
   cost at most 3 points if `first: 250` must still fit, so list queries got fewer of the new object fields
   (`MoneyBag`, `Count`) than the single-object queries (section 8.1). The numbers are estimates by Shopify's
   published rules, not measured.
5. **A deprecated method keeps working where it can.** Where the old signature lacks something Shopify now requires
   and it cannot be looked up, the deprecated method fails at once with `UnsupportedOperationException` and names
   the replacement. That is clearer than sending a mutation that Shopify must reject.
6. **REST-shaped DTOs are filled by the service, not retyped.** `GiftCard`, `Location`, `AppSubscription`,
   `UsageRecord`, `InventoryLevel`, `InventoryItem` have REST shapes that cannot hold the GraphQL response
   (a `MoneyV2` object where the DTO has a `BigDecimal`, for example). The services reshape the response node
   before mapping it. Retyping those DTOs would have broken more callers.

## 4. Changes per service

"Page read" means the shopify.dev page was read in this session. "Schema" means the change was checked against
the introspected 2026-10 schema only; the reference page follows the pattern
`https://shopify.dev/docs/api/admin-graphql/2026-10/{mutations|queries|objects}/{name}` and was not opened.

### 4.1 Priority areas

| Service | What changed | Why | Reference |
| - | - | - | - |
| `product/ProductService` | `productCreate`/`productUpdate` take `product: ProductCreateInput!` / `ProductUpdateInput!`. `collectionsToLeave` is not sent on create, `giftCard` not on update. `variantsCount { count precision }` selected next to `totalVariants`. | `input: ProductInput!` no longer exists. | Schema; [productCreate](https://shopify.dev/docs/api/admin-graphql/2026-10/mutations/productCreate), [productUpdate](https://shopify.dev/docs/api/admin-graphql/2026-10/mutations/productUpdate) |
| `product/ProductInput` | Null fields are not sent. `description` is deprecated and never sent. | It is not a field of either input type; Shopify rejects an unknown input field even when it is null. | Schema |
| `inventory/InventoryService` | New `adjustInventoryQuantities` (`inventoryAdjustQuantities` with `@idempotent(key:)` and a random key; `changeFromQuantity` always sent). New `getInventoryLevelsAtLocation` (`location.inventoryLevels`). `getInventoryItem` reads `countryHarmonizedSystemCodes` as a connection, selects `unitCost`, and no longer selects 50 inventory levels that the DTO cannot hold. REST: `updateInventoryItem` uses PUT; `adjustInventoryLevel` sends `available_adjustment`. | `inventoryAdjustQuantity`, `inventoryBulkAdjustQuantityAtLocation` and `QueryRoot.inventoryLevels` are gone. The idempotency key is required from 2026-04 and the mutation returns an error when `changeFromQuantity` is absent. | Pages read: [inventoryAdjustQuantities](https://shopify.dev/docs/api/admin-graphql/2026-10/mutations/inventoryAdjustQuantities), [InventoryChangeInput](https://shopify.dev/docs/api/admin-graphql/2026-10/input-objects/InventoryChangeInput), [REST InventoryLevel](https://shopify.dev/docs/api/admin-rest/2026-10/resources/inventorylevel) |
| `order/OrderService` | Queries select `displayFinancialStatus`, `displayFulfillmentStatus`, `number`, `isGiftCard`; `getOrder` also the `*Set` money fields. New `cancelOrder(…, OrderCancelReason, restock, notifyCustomer, refund, staffNote)` returns the job; errors come from `orderCancelUserErrors`. | `financialStatus`, `fulfillmentStatus`, `orderNumber`, `currentSubtotalPrice`, `currentTotalTax`, `LineItem.giftCard`, `.originalTotalPrice`, `.discountedTotalPrice` are gone. `orderCancel` requires `reason` and `restock`, has no `refund`, and returns no order. | Page read: [orderCancel](https://shopify.dev/docs/api/admin-graphql/2026-10/mutations/orderCancel) |
| `customer/CustomerService` | `numberOfOrders`, `defaultEmailAddress`, `defaultPhoneNumber` selected. `customerMerge` reads `resultingCustomerId`. Address mutations read `address` and take `customerId`. Payment methods: no `revokeUrl`; PayPal selects `paypalAccountEmail`. Segments: no `updatedAt`. | Fields and arguments changed as listed in appendix B of Task 1. | Schema; [customerAddressUpdate](https://shopify.dev/docs/api/admin-graphql/2026-10/mutations/customerAddressUpdate), [customerMerge](https://shopify.dev/docs/api/admin-graphql/2026-10/mutations/customerMerge) |
| `fulfillment/FulfillmentGraphQLService` | `fulfillmentCreate` and `fulfillmentTrackingInfoUpdate` replace the `V2` mutations. Fulfillment order queries select sub-fields of `assignedLocation`, `destination`, `lineItems`, `fulfillments`. | The `V2` mutations are deprecated ("Use fulfillmentCreate instead"); objects need a selection. | Pages read: [fulfillmentCreate](https://shopify.dev/docs/api/admin-graphql/2026-10/mutations/fulfillmentCreate), [fulfillmentTrackingInfoUpdate](https://shopify.dev/docs/api/admin-graphql/2026-10/mutations/fulfillmentTrackingInfoUpdate) |
| `webhook/WebhookSubscriptionService` | `uri` selected next to `callbackUrl`; `apiVersion { handle displayName supported }`. An input `callbackUrl` is sent as `uri`. | `apiVersion` is an object; `WebhookSubscriptionInput` has no `callbackUrl`. | Schema; [webhookSubscriptionCreate](https://shopify.dev/docs/api/admin-graphql/2026-10/mutations/webhookSubscriptionCreate) |
| `metafield/MetafieldService` | `metafieldsDelete` (owner, namespace, key) replaces `metafieldDelete`. The query uses one `... on HasMetafields` fragment instead of four per owner type, and returns the nodes (it returned the edges as metafields). `MetafieldInput.description` is not sent. REST update uses PUT. | `metafieldDelete` is gone; `MetafieldsSetInput` has no `description`. | Schema; [metafieldsDelete](https://shopify.dev/docs/api/admin-graphql/2026-10/mutations/metafieldsDelete) |
| `checkout/CheckoutBrandingService` | `designSystem.colorPalette` removed from the selection. | Not a field of `CheckoutBrandingDesignSystem`. `checkoutBranding` and `checkoutBrandingUpsert` are deprecated in favour of `checkoutAndAccountsConfiguration`; they are valid in every version checked and were kept (section 12, R4). | Schema |
| `abandonedcheckout/AbandonedCheckoutService` | `totalPriceSet`, sub-selections for `abandonedCheckoutPayload`; argument `abandonedCheckoutId`. | `totalPrice`, `currencyCode` are gone; the argument was renamed. | Schema |

### 4.2 Other Admin services

| Service | What changed | Why |
| - | - | - |
| `analytics/AnalyticsService` | Query selects `tableData { columns rows }` and `parseErrors`; the service maps rows and errors to the DTO shape. | `TableResponse` and `PolarisVizResponse` no longer exist; `parseErrors` is a list of strings; rows are JSON. How `rows` is shaped (objects by column name, or arrays) is not in the schema; the mapping accepts both. |
| `b2b/CompanyService` | `contactsCount`, `locationsCount`, `ordersCount` select `{ count precision }`. The company list has no `ordersCount`. | `Count` is an object. Three of them per node would put `first: 250` over 1,000 points. |
| `billing/BillingService` | `allSubscriptions` replaces `appSubscriptions`; `appUsageRecord` replaces `usageRecord`; usage records are created with an idempotency key; `createAppSubscription` builds `AppSubscriptionLineItemInput` and returns `confirmationUrl`. Pages read: [appSubscriptionCreate](https://shopify.dev/docs/api/admin-graphql/2026-10/mutations/appSubscriptionCreate), [appUsageRecordCreate](https://shopify.dev/docs/api/admin-graphql/2026-10/mutations/appUsageRecordCreate). | The line items were sent in a REST shape that the mutation cannot accept, and the confirmation URL, which the merchant needs, was dropped. The client retries a failed request, so a usage charge needs the key. Prices are sent in USD, as `createUsageRecord` already did: `AppSubscriptionInput` has no currency. |
| `bulk/BulkOperationService` | Export queries use `displayFinancialStatus`, `originalUnitPriceSet`, `inventoryItem.measurement.weight`, `defaultEmailAddress.marketingState`, `amountSpent`, `numberOfOrders`. Polling reads `bulkOperation(id:)`; new `getOperation`. | Removed fields. `currentBulkOperation` is deprecated and returns only the latest query operation, so polling a mutation operation never matched. |
| `businessentity/BusinessEntityService` | New `getBusinessEntities(shop, token)`; `address` has a selection; `primaryContactEmail` removed. | `businessEntities` is a plain list without arguments. |
| `carttransform/CartTransformService` | New `createCartTransformByHandle`. | `cartTransformCreate` takes `functionHandle`, not `functionId`. |
| `catalog/CatalogService` | `priceList { id name currency }`, `publication { id }`; `updatedAt` removed. | Objects need a selection; `Catalog.updatedAt` does not exist. |
| `collection/CollectionService` | `productsCount { count precision }`; `publishedAt` removed; create and update by version (section 2.3). From 2026-07: products of a new collection are added with `collectionAddProducts`; an input with a rule set is rejected. | See R1 in section 12. |
| `dataprivacy/DataPrivacyService` | New `dataSaleOptOutByEmail`. | `dataSaleOptOut` takes `email`. |
| `deliverypromise/DeliveryPromiseService` | `deliveryPromiseProvider(locationId:)`; new `upsertDeliveryPromiseProviderForLocation`; `title` removed. | Arguments changed; no `DeliveryPromiseProviderUpsertInput`. |
| `giftcard/GiftCardGraphQLService` | `giftCardUpdate(id:, input:)`; `giftCardSendNotificationToRecipient(id:)`; responses are mapped to the REST-shaped `GiftCard`. | Arguments changed. Before, no response could be mapped: `balance` is an object and the DTO holds a number. |
| `location/LocationGraphQLService` | `address` has a selection; activate, deactivate and delete read their own user error fields; responses are mapped to the REST-shaped `Location`. | `userErrors` does not exist on those three payloads. |
| `market/MarketService` | `status`, `webPresences`, locale sub-selections, `... on MarketRegionCountry { code }`; `updatedAt` removed. | `ShopLocale` is an object; `MarketRegion` is an interface. |
| `marketing/MarketingService` | `channel` removed; `statusBadgeTypeV2` added. | `MarketingActivity.channel` does not exist. |
| `metaobject/MetaobjectService` | Sub-selections for `capabilities` and `validations`. | Objects need a selection. |
| `mobileplatform/MobilePlatformAppService` | Fields are selected per union member, with aliases to the DTO names (`universalLinksAppId: appId`, `androidPackageName: applicationId`). | `MobilePlatformApplication` is a union; the old field names do not exist. `appStoreAppUrl` and `iosBundleId` have no counterpart. |
| `onlinestore/BlogService` | Removed `commentable`, `feedburnerUrl`, `seo`, `contentHtml`, author details; new `getArticles` without query. | Fields are gone; `Blog.articles` has no `query` argument. |
| `onlinestore/NavigationService` | `getMenuByHandle` searches `menus(query: "handle:…")` and picks the exact match; `itemsCount` removed. | `menu` takes only an ID. Whether the `handle` filter is honoured was not verified; the exact match in the service makes the result right either way for shops with up to 250 menus. |
| `onlinestore/PageService`, `ThemeService` | Removed `bodyHtml`, `seo`, `previewable`; `themeUpdate` takes `OnlineStoreThemeInput`. | Fields and the input type are gone. |
| `orderedit/OrderEditService` | Sub-selections for `originalOrder`, `addedLineItems`, `subtotalPriceSet`. | Objects need a selection. |
| `payment/PaymentService` | `balance { amount currencyCode }`; `chargeStatementDescriptors` added. | `balance` is a list of `MoneyV2`. |
| `pricelist/PriceListService` | Removed `catalogContextRule`, `updatedAt`. | Not fields of `PriceList`. |
| `publication/PublicationService` | `catalog { id title }` added. | Replacement of the deprecated `name`. |
| `returns/ReturnService` | `returnCreate(returnInput:)`; `declineNote`; `fulfillmentLineItem` only on `ReturnLineItem`; `returnReasonDefinition`; `updatedAt` removed; new `getReturnsForOrder`. | The Admin API has no shop-wide `returns` query. `ReturnInput` has no `notifyCustomer`; its line items take `returnReasonDefinitionId`. A `returnReason` set by the caller is dropped with a warning in the log. |
| `savedsearch/SavedSearchService` | `filters { key value }`. | Object needs a selection. |
| `shipping/ShippingService` | `DeliveryCarrierServiceCreateInput` / `UpdateInput` (ID inside the input; `active` and `supportsServiceDiscovery` always sent on create); `deletedId`; `productVariantsCount { count precision }`; removed `carrierServiceType`, `active`, `hasUnparsedRates`, `methodDefinitionType`. | Types, payload field and fields changed. `supportsServiceDiscovery` is sent as `true`; the method has no parameter for it. |
| `shop/ShopService` | `publicDisplayName`, `shopAddress` added; `features.multiLocation` removed. | Replacements; the field does not exist. |
| `staff/StaffMemberService` | `avatar { url altText }`; removed `accountOwner`, `permissions`. | Object needs a selection; the fields do not exist on `StaffMember`. |
| `storecredit/StoreCreditService` | `storeCreditAccounts(first: 1)`. | `Customer.storeCreditAccount` does not exist. A customer has one account per currency; the method returns the first. |
| `taxonomy/TaxonomyService` | `node(id:) { ... on TaxonomyCategory }`. | `Taxonomy.category` does not exist. |
| `validation/ValidationService` | `shopifyFunction { id app { title } }`, mapped to `functionId` and `appName`; `merchantCode`, `status` removed. | Not fields of `Validation`. |
| `discount/DiscountService`, `draftorder/DraftOrderService`, `giftcard/GiftCardService`, `location/LocationService`, `scripttag/ScriptTagService`, `fulfillment/FulfillmentService`, `rest/*` | REST only: section 7. | |

### 4.3 Storefront services

| Service | What changed | Why |
| - | - | - |
| `StorefrontArticleService` | `url: onlineStoreUrl` (alias, so the DTO field `url` keeps its value); `authorV2` added. | `Blog.url` and `Article.url` do not exist. |
| `StorefrontCartService` | `$discountCodes: [String!]!`, `$note: String!`; a null list is sent as empty, a null note as `""`. | The arguments are required. |
| `StorefrontMetaobjectService` | `seo { title { value } description { value } }`, mapped to the DTO. | `MetaobjectSEO` holds metaobject fields. |
| `StorefrontSearchService` | `url: onlineStoreUrl` for articles and pages. `SearchType` use is correct and was not changed (section 5). | `url` does not exist. |
| `StorefrontShopService` | Brand images read `image { url altText }`, mapped to the DTO. | `Brand.logo` is a `MediaImage`. |

Services without a change: `app`, `discount/DiscountGraphQLService`, `file`, `invoice`, `refund`, `subscription`,
`tag`, `transaction`, `translation`, `proxy`, `storefrontaccesstoken`, `StorefrontCollectionService`,
`StorefrontCustomerService`, `StorefrontProductService`.

## 5. Section 6.4 of Task 1's report

| Item | Decision |
| - | - |
| Two `ObjectMapper` beans | Both are now the same mapper (`ShopifyAutoConfiguration.shopifyObjectMapper()` returns the one of `JacksonConfiguration`). The snake_case naming strategy is gone: it left every multi-word GraphQL field without `@JsonProperty` empty (33 model classes have such fields). The 11 REST request classes inside services that relied on it carry `@JsonNaming(SnakeCaseStrategy)`. Unknown properties are ignored. |
| Unknown enum values | `READ_UNKNOWN_ENUM_VALUES_AS_NULL` is enabled: an enum value from a later API version is read as `null`. |
| Webhook topics | `WebhookEventType` gained 156 topics; it now has 227 of the 234 values of the 2026-10 enum. The four constants that are not topics are `@Deprecated`, none was removed. **Seven values were not added** because the 2026-10 reference page of `WebhookSubscriptionTopic` (read in this session, 227 values) does not list them, so their topic strings are unknown: `CHECKOUT_AND_ACCOUNTS_CONFIGURATIONS_UPDATE`, `MACHINE_TRANSLATION_BATCH_COMPLETED`, `PUBLICATIONS_DELETE`, `SUBSCRIPTION_CONTRACT_CALCULATIONS_FAIL`, `SUBSCRIPTION_CONTRACT_CALCULATIONS_SUCCEED`, `TAX_PARTNERS_UPDATE`, `TAX_SUMMARIES_CREATE`. The topic strings of the 71 existing constants all match the page. |
| `SearchType` in `StorefrontSearchService` | The service was right and Task 1's marks were wrong. The enum is used for `predictiveSearch(types:)`, whose type is `PredictiveSearchType` with exactly the values `PRODUCT`, `COLLECTION`, `ARTICLE`, `PAGE`, `QUERY`. Task 1 compared it with the Storefront enum `SearchType`. I removed the two `@Deprecated` marks. |
| REST-shaped DTOs in GraphQL services | Mapped in the services (section 3, point 6). |
| Inputs that are not `NON_NULL` | Not changed. See R5. |
| 141 Java types without a schema type of the same name | Not compared as a whole; the ones my changes touch were checked. |

Section 5.5 of Task 1 (replacement fields missing on DTOs): added where the query changed —
`Market.status`, `Market.webPresences`, `MarketingActivity.marketingChannelType`, `.statusBadgeTypeV2`,
`ShopifyPaymentsAccount.chargeStatementDescriptors`, `ReturnLineItem.returnReasonDefinition`, `Shop.shopAddress`,
`ShopPlan.publicDisplayName`, storefront `Article.authorV2`, `Publication.catalog` (its title replaces `name`).
Not added: `Collection.sources` (exists only from 2026-07), `CompanyLocation.taxSettings`,
`MarketingEvent.marketingChannelType`, `ProductVariant.barcodes`, storefront `ProductOption.optionValues`
(no query that selects them was changed).

### Model files changed (each one needed by a service fix)

| File | Change |
| - | - |
| `customer/CustomerPaymentInstrument` | + `paypalAccountEmail` |
| `market/Market` | + `status`, `webPresences` |
| `marketing/MarketingActivity` | + `marketingChannelType`, `statusBadgeTypeV2` |
| `payment/ShopifyPaymentsAccount` | + `chargeStatementDescriptors` |
| `publication/Publication` | + `catalog` |
| `returns/ReturnLineItem` | + `returnReasonDefinition` |
| `returns/ReturnLineItemInput` | + `returnReasonDefinitionId` |
| `shop/Shop`, `shop/ShopPlan` | + `shopAddress`, + `publicDisplayName` |
| `storefront/article/Article` | + `authorV2` |
| `storefront/search/SearchType` | removed two wrong `@Deprecated` marks |

All ten classes with new fields have `@AllArgsConstructor`, so their constructor grew.

## 6. Deprecated public methods and their replacements

| Deprecated | Replacement | What the deprecated method does now |
| - | - | - |
| `OrderService.cancelOrder(shop, token, orderId, String reason, Boolean notifyCustomer, Boolean refund)` | `cancelOrder(shop, token, orderId, OrderCancelReason, boolean restock, Boolean notifyCustomer, Boolean refund, String staffNote)` | Cancels without restock, then reads the order. A reason that is not an enum value is sent as `OTHER` with the text as staff note. The order may not show the cancellation yet. |
| `InventoryService.adjustInventoryQuantity(…, inventoryLevelId, quantityName, delta)` | `adjustInventoryQuantities(shop, token, quantityName, reason, List<InventoryChange>)` | Reads item and location of the level, then adjusts with reason `correction`. |
| `InventoryService.bulkAdjustInventory(…)` | same | Adjusts with reason `correction`; all adjustments must share one quantity name. |
| `InventoryService.getInventoryLevels(…, List<String> locationIds, first, after)` | `getInventoryLevelsAtLocation(shop, token, locationId, first, after)` | Reads each location in turn; a cursor is accepted for a single location only. |
| `MetafieldService.deleteMetafield(shop, token, metafieldId)` | `deleteMetafield(shop, token, ownerId, namespace, key)` | Reads the identifier of the metafield, then deletes. |
| `CustomerService.updateCustomerAddress(shop, token, addressId, address)` | `updateCustomerAddress(shop, token, customerId, addressId, address)` | Fails without calling Shopify. |
| `CustomerService.deleteCustomerAddress(shop, token, addressId)` | `deleteCustomerAddress(shop, token, customerId, addressId)` | Fails without calling Shopify. |
| `ReturnService.getReturns(shop, token, first, after, query)` | `getReturnsForOrder(shop, token, orderId, first, after, query)` | Fails without calling Shopify. |
| `BlogService.getArticles(…, String query)` | `getArticles(shop, token, blogId, first, after)` | Works when `query` is null, fails otherwise. |
| `BusinessEntityService.getBusinessEntities(shop, token, first, after)` | `getBusinessEntities(shop, token)` | Returns all entities as one page. |
| `CartTransformService.createCartTransform(shop, token, functionId, blockOnFailure)` | `createCartTransformByHandle(…)` | Reads the handle of the function, then creates. |
| `DataPrivacyService.dataSaleOptOut(shop, token, customerId)` | `dataSaleOptOutByEmail(shop, token, email)` | Reads the customer's email address, then opts out. |
| `DeliveryPromiseService.upsertDeliveryPromiseProvider(shop, token, title, active)` | `upsertDeliveryPromiseProviderForLocation(shop, token, locationId, active)` | Fails without calling Shopify. |
| `GiftCardGraphQLService.sendNotification(shop, token, id, email)` | `sendNotification(shop, token, id)` | Sends to the recipient stored on the gift card; `email` is ignored. |
| `BillingService.activateRecurringCharge` | `getRecurringCharge` | Reads the charge. |
| `BillingService.createApplicationCredit` | Partner API `appCreditCreate` (not in this SDK) | Unchanged call. |
| `FulfillmentService.createFulfillment`, `RestOrderService.createFulfillment` | `FulfillmentGraphQLService.createFulfillment` | Fail without calling Shopify. |
| `FulfillmentService.updateFulfillment` | `updateTrackingInfo` | Calls `updateTrackingInfo`. |
| `FulfillmentService.completeFulfillment`, `openFulfillment` | none | Fail without calling Shopify. |
| `LocationService.updateLocation` | `LocationGraphQLService.updateLocation` | Fails without calling Shopify. |
| `DiscountService.lookupDiscountCode`, `ScriptTagService.getScriptTagCount` | `DiscountGraphQLService`; none | Unchanged calls. |
| class `RestProductService` | `ProductService` | Unchanged calls. |
| `RestClientImpl(HttpClientConfig, ObjectMapper)` | constructor with `ShopifyAuthContext` | Uses `ApiVersion.LATEST`. |
| `ProductInput.description`, `MetafieldService.MetafieldInput.description` | `descriptionHtml`; none | Not sent. |
| `WebhookEventType.FULFILLMENT_SERVICES_CREATE`, `_UPDATE`, `_DELETE`, `DOMAINS_DELETE` | `DOMAINS_DESTROY` for the last | Unchanged. |

## 7. REST endpoints in API version 2026-10

Source: the REST Admin reference pages for 2026-10, read on 2026-12-08, for example
<https://shopify.dev/docs/api/admin-rest/2026-10/resources/recurringapplicationcharge>. Every page carries the notice
"The REST Admin API is a legacy API as of October 1, 2024. Starting April 1, 2025, all new public apps must be built
exclusively with the GraphQL Admin API." No page gives a removal date. "Documented" below means the endpoint is on
the 2026-10 page; that Shopify answers it was not tried.

| Service | Endpoint | Status on the 2026-10 page | What I did |
| - | - | - | - |
| `BillingService` | POST, GET, DELETE `recurring_application_charges` | Documented | Version prefix removed |
| | POST `recurring_application_charges/{id}/activate.json` | Not documented | Deprecated; reads the charge |
| | POST, GET `application_charges` | Documented | Version prefix removed |
| | POST `application_credits.json` | Not documented; page: "Creating application credits through this resource is being deprecated" | Deprecated; call kept |
| `DiscountService` | `price_rules` create, read, update, delete; `discount_codes` create, read, update, delete; `batch.json` | Documented; the page recommends the GraphQL discount types | Updates sent with PUT (were POST) |
| | GET `discount_codes/lookup.json` | Documented as deprecated | Deprecated |
| `DraftOrderService` | create, read, update, delete, count, `send_invoice` | Documented | Update sent with PUT (was POST) |
| | `draft_orders/{id}/complete.json` | Documented as PUT | Sent with PUT (was POST) |
| `FulfillmentService` | GET `orders/{id}/fulfillments(.json, /{id}.json)` | Documented | Version prefix removed |
| | POST `orders/{id}/fulfillments.json`, update of a fulfillment, `complete.json`, `open.json` | Not documented | Deprecated (section 6) |
| | `cancel.json`, `update_tracking.json` | Documented as POST `fulfillments/{id}/…`, not under `orders/{id}` | Path corrected; `update_tracking` sends `tracking_info { number company url }` and `notify_customer` |
| `GiftCardService` | all `gift_cards` endpoints | **Unknown**: the page `…/2026-10/resources/giftcard` and its `latest` form return 404 | Version prefix removed; update sent with PUT. Use `GiftCardGraphQLService` until this is clarified (R3). |
| `InventoryService` | GET `inventory_items.json`, GET and PUT `inventory_items/{id}.json`, GET `inventory_levels.json`, POST `set.json`, POST `adjust.json` | Documented | Update sent with PUT (was POST); `adjust` sends `available_adjustment` (was `quantity_adjustment`); empty filters are not sent |
| `LocationService` | GET `locations.json`, `locations/{id}.json` | Documented | Version prefix removed |
| | update of a location | Not documented (the resource is read-only) | Deprecated; fails |
| `MetafieldService` | resource and shop metafields: create, read, update, delete | Documented | Update sent with PUT (was POST) |
| `ScriptTagService` | create, read, update, delete | Documented, with the note that script tags only work with vintage themes | Version prefix removed |
| | GET `script_tags/count.json` | Documented as deprecated | Deprecated |
| `rest/RestProductService` | `products` create, read, update, delete, count | Documented; "Listing, creating, updating, and deleting products is deprecated as of REST API 2024-04." | Class deprecated |
| `rest/RestOrderService` | `orders` create, read, update, cancel, close, open, count; GET fulfillments | Documented | None |
| | POST `orders/{id}/fulfillments.json` | Not documented | Deprecated; fails |

A bug that the version change exposed: the eight services passed `/admin/api/2023-10/…` to a client that already
added `/admin/api/2024-01`, so their URLs had two prefixes. They now pass the path after the version.

Not fixed, found on the way: `DiscountService.createBatchDiscountCodes` expects `discount_codes` in the response,
but the endpoint returns a creation job; `RestProductService` and `RestOrderService` map REST JSON to the GraphQL
DTOs, so only single-word fields are filled.

## 8. Optimisations

| # | Change | Reason and measurement |
| - | - | - |
| 1 | `HttpClientConfig` builds one `HttpClient`, one connector and one `ExchangeStrategies` (codecs) in its constructor. `createWebClient` reuses them. | Before, every request built a new `HttpClient`, connector and codec set. Measured with `verify/ConnReuse.java` (500 sequential POSTs to a local JDK HTTP server, plain HTTP, three rounds): 390–560 µs per request with the old construction, 220–270 µs now, 185–195 µs with a single `WebClient`. **Connection reuse did not change**: the old code also reused connections, because all clients shared one `ConnectionProvider` (1–2 TCP connections per 500 requests before and after). My first assumption that each call opened a new pool was wrong, and the measurement showed it. The gain is client-side CPU and allocation only; against network latency to Shopify it is small. |
| 2 | `GraphQLClient.execute(url, …)`, used by the Storefront client, sends through the shared client. | It built `WebClient.builder().baseUrl(url).build()` per call, which uses Reactor Netty's global pool and none of the SDK's timeouts or compression. |
| 3 | A throttled GraphQL request is retried, up to 3 times, after the time the cost data gives: `(requestedQueryCost − currentlyAvailable) / restoreRate` seconds, or 1 second when `extensions.cost` is missing. | Shopify reports an empty bucket as `200 OK` with error code `THROTTLED` ([response codes](https://shopify.dev/docs/api/usage/response-codes), page read). The client treated it as a final error. Whether a throttled response carries `extensions.cost` is not documented; the 1 second fallback is the backoff the [limits page](https://shopify.dev/docs/api/usage/limits) recommends. |
| 4 | HTTP 429: the client waits for `Retry-After` (seconds, sent as a decimal such as `2.0`), for GraphQL and REST. REST retries only 429, up to 3 times. | The GraphQL client ignored the header and waited 1, 2, 4 seconds. The REST client did not retry at all. A 429 means the request was not processed, so sending it again is safe for writes too; other REST errors are still not retried. |
| 5 | `RetryService`: the delay of `calculateDelay` is the delay used; `Retry-After` is parsed as a decimal; `ShopifyHttpException` is retried by status code. | `calculateDelay` was only logged, the real delay came from `Retry.backoff`. `Long.parseLong("2.0")` failed. The exception type the SDK itself throws for 429 was never retried. |
| 6 | `RateLimitService`: bucket size and restore rate come from `throttleStatus`; the REST call limit header is found whatever its case. | The limiter cut `currentlyAvailable` to the configured 1,000 and refilled at the configured rate, while the documented standard bucket is 2,000 points at 100 per second ([rate limits](https://shopify.dev/docs/apps/build/apis/graphql-admin/rate-limits), page read). HTTP/2 delivers header names in lower case. |
| 7 | Smaller selections where the result could not hold the data: `getInventoryItem` (50 inventory levels), `getAppSubscriptions` (10 usage records per line item), `getMetafields` (four fragments → one), `LocationGraphQLService` (`fulfillmentService`, inventory flags), inventory level items (seven fields → `id`). | The DTOs have no field for them, so they were paid for in query cost and thrown away. |
| 8 | `ShopifyOAuth.exchangeCodeForTokenAsync` returns a `Mono`; the blocking method calls it. | The only `block()` in main code. It throws when called on a reactive thread. |
| 9 | Usage records and inventory adjustments carry an idempotency key. | The client retries on 429, 5xx and throttling; without a key a retry can charge or adjust twice. |

`ObjectMapper`: no per-call construction existed in services or clients. The two beans are now one configuration (section 5).

Not done, on purpose: `RateLimitService` is still not called by the clients. It holds one bucket for the whole
application, and Shopify's limits are per shop and app, so feeding it from the responses of many shops would make
it wrong. The clients react to what Shopify answers (points 3 and 4). No cache, no new configuration option.
`shopify.api-version` now also accepts `"2026-10"`: the README documented that form, and binding it failed
(`ShopifyPropertiesBindingTest`).

### 8.1 Estimated query cost

Estimate by the rules on the rate limits page (scalar 0, object 1, connection 2 + `first` × node, mutation 10),
with `$first` taken as 250. Admin documents over 1,000 points at `first: 250`:

| Document | At 250 | At 50 | Note |
| - | - | - | - |
| `BillingService.getAppSubscriptions` | 1,503 | 303 | Was higher (usage records). Default `first` is 10. |
| `MarketingService.listMarketingActivities`, `…ByStatus` | 1,502 | 302 | Not changed; node costs 6. Fits up to `first: 166`. |
| `PriceListService.getPrices` | 1,003 | 203 | Not changed; fits up to `first: 249`. |

The other 14 documents over 1,000 are Storefront documents, where these Admin rules do not apply.
`OrderService.getOrder` selects `lineItems(first: 250)`; with one `MoneyBag` per line item it would exceed 1,000,
so line items keep the deprecated scalar prices and have no `*Set` fields.

## 9. Deprecated selections that remain (59 documents)

Kept so that existing DTO getters keep their values; all are valid in 2026-01 to 2027-01.

- `Customer.email`, `.phone`, `.addresses`, `.emailMarketingConsent`, `.smsMarketingConsent`; `MailingAddress.countryCode`; the flat `CustomerPhoneNumber.marketing*` fields (their replacement exists only from 2026-10).
- `Order.totalPrice`, `.subtotalPrice`, `.totalShippingPrice`, `.totalTax`; `LineItem.originalUnitPrice`, `.discountedUnitPrice`, `.totalDiscount`, `.fulfillmentStatus`, `.fulfillableQuantity`.
- `Product.totalVariants`; `Collection.ruleSet`; `collectionAddProducts`, `collectionRemoveProducts`.
- `Market.enabled`, `.primary`, `.regions`, `.webPresence`; `MarketingActivity.statusBadgeType`; `Metafield.description`.
- `Publication.name`, `.app`; `ShopifyPaymentsAccount.chargeStatementDescriptor`; `ShopifyPaymentsPayout.gross`; `ShopPlan.displayName`; `Shop.billingAddress`; `ReturnLineItem.returnReason`; `WebhookSubscription.callbackUrl`.
- `checkoutBranding`, `checkoutBrandingUpsert`; `currentBulkOperation` (`getCurrentOperation` only).
- Storefront: `Article.author`, `CartCost.totalTaxAmount`, `ProductOption.values`, `Localization.market`, `Country.market`.

## 10. Build and test results

Local JDK: OpenJDK 23.0.1, compile target 17. Gradle 9.9.3.

| Command | Result |
| - | - |
| `./gradlew compileJava compileTestJava --rerun-tasks` | BUILD SUCCESSFUL. Warnings: `@MockBean` deprecated for removal in `ShopifyApiMockIntegrationTest.java:69` and `:72` (as after Task 1). |
| `./gradlew test --rerun-tasks` | BUILD SUCCESSFUL: 85 tests, 0 failures, 0 errors, 0 skipped. Failing tests: none. |
| `./gradlew integrationTest --rerun-tasks` | BUILD SUCCESSFUL: 5 tests, 1 passed, 4 skipped, as after Task 1. |

Tests per class: `ShopifyOAuthTest` 8, `ShopifyGraphQLClientTest` 2, `StorefrontGraphQLClientTest` 1 (new),
`GraphQLClientTest` 6 (new), `RestClientImplTest` 3 (new), `JacksonConfigurationTest` 4 (new),
`ShopifyPropertiesBindingTest` 3 (new), `RateLimitServiceTest` 11 (+2), `RetryServiceTest` 3 (new),
`BillingServiceTest` 6, `InventoryServiceTest` 4 (new), `OrderServiceTest` 5 (+1), `ProductServiceTest` 6,
`InMemorySessionStoreTest` 10, `SessionManagerTest` 6, `WebhookProcessorTest` 7.

Three existing tests failed after the service changes and were corrected, because their mock responses had shapes
that Shopify does not return: `BillingServiceTest` "Should create app subscription successfully" and "Should create
usage record successfully" (REST-shaped mock data for GraphQL payloads) and `OrderServiceTest` "Should cancel order
successfully" (an `order` in the `orderCancel` payload). They now use the 2026-10 payload shapes and also assert the
request.

What the new tests prove, on a local mock server or with mocks: the version in Admin, Storefront and REST URLs;
that a second request reuses the connection; retry after `THROTTLED` and after 429 with the right wait; no retry
for other GraphQL errors or REST 5xx; the mapper reads camelCase GraphQL fields, unknown enum values and unknown
fields, and writes REST request classes in snake_case; `shopify.api-version` binding; the `inventoryAdjustQuantities`
request (directive, key, `changeFromQuantity: null`); the `productCreate` variables; the `orderCancel` variables.

## 11. Task 3 must handle

| What | Where | Why |
| - | - | - |
| Version in URLs | `config/MockWebServerTestConfiguration.java:60`, `:218`, `config/ShopifyTestConfiguration.java:52`, `integration/SimplifiedShopifyIntegrationTest.java:60`, `:85` | They use `ApiVersion.JANUARY_24` and a literal `/admin/api/2024-01`. `MockWebServerTestConfiguration` replaces `RestClient` with an anonymous class that builds its own URL, so the integration tests do not exercise `RestClientImpl`. Use the real client with a 2026 version. |
| REST paths | any mock dispatcher that matches `/admin/api/2023-10/…` | Services now send `/admin/api/{configured}/…` with one prefix. |
| New request shapes that need a wire-level test | `productCreate`/`productUpdate` (`product`), `inventoryAdjustQuantities` (directive, key, `changeFromQuantity`), `orderCancel` (two requests in the deprecated method), `fulfillmentCreate`, `metafieldsDelete` (lookup then delete), `returnCreate` (`returnInput`), `collectionCreate` for a version before and after 2026-07, `appSubscriptionCreate` line items, `appUsageRecordCreate` with key | Unit tests cover four of them with mocks; none is covered through the HTTP client. |
| Response mapping of REST-shaped DTOs | `GiftCardGraphQLService`, `LocationGraphQLService`, `BillingService.getAppSubscriptions`, `ValidationService`, `AnalyticsService`, `StorefrontShopService`, `StorefrontMetaobjectService`, `MobilePlatformAppService` (aliases) | The mapping code has no test. `AnalyticsService` needs a recorded `shopifyqlQuery` response to settle the shape of `rows`. |
| Throttle handling end to end | `GraphQLClient`, `RestClientImpl` | Covered against a local mock server only. Still open: a throttled response without `extensions.cost`; 429 without `Retry-After`; `MAX_COST_EXCEEDED` (must not be retried, and is not); `INTERNAL_SERVER_ERROR` in a 200 response (not retried today). |
| Deprecated methods that fail fast | section 6 | Assert the exception and that no request is sent. |
| Test data with removed fields | `OrderServiceTest.java` (`financialStatus`, `fulfillmentStatus`, `totalPrice`, `email` in mock data), integration tests of Task 1's section 7 | They pass because the mock data still has the old fields. Real responses have `displayFinancialStatus` and the `*Set` fields. |
| `@MockBean`, the 4 skipped integration tests, DTO deserialisation tests | as in Task 1's section 7 | Not touched. |
| Spring Boot 3 auto-configuration registration | `src/main/resources/META-INF/spring.factories` | See R2. A test that starts a context without component scanning of `com.shopify.sdk` would show whether the SDK configures itself. |

## 12. Not verified, and open risks

Not verified:

- **No call to a real shop.** Access scopes, real query cost, what each mutation accepts beyond field names, and
  the behaviour of every deprecated-method fallback are untested against Shopify.
- **Input contents.** Only names and types of arguments and of the inputs I rewrote were checked. Enum values in
  variables (for example the quantity `name` and `reason` strings) are the caller's.
- **Reference pages.** I read the pages marked "page read" in section 4, the REST pages of section 7, the rate limit
  and response code pages and the `WebhookSubscriptionTopic` page. For the other replaced operations the evidence is
  the introspected schema, not the page.
- **`@idempotent` on 2026-01.** The page says the directive is optional from 2026-01 and required from 2026-04.
  The introspection has no directives, so this rests on the page.
- **The cost numbers** are estimates. The performance numbers are from one machine, on loopback.
- **JDK 17**: the build ran on JDK 23 with target 17.
- **The gift card REST endpoints**: their reference page was not found.

Open risks:

- **R1 — Collections from 2026-07.** `createCollection` and `updateCollection` reject an input with a rule set
  (and, for update, with products), because the new `sources` model is not in the SDK: about 120 schema types.
  Rule-based collections cannot be created through the SDK on 2026-07 and later until that is modelled. On 2026-01
  and 2026-04 the old shape is sent and nothing changes. `collectionAddProducts` and `collectionRemoveProducts` are
  deprecated in favour of `collectionUpdate` with inclusions.
- **R2 — Auto-configuration is registered only in `META-INF/spring.factories`.** Spring Boot 3 reads
  `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` and ignores the
  `EnableAutoConfiguration` key of `spring.factories`. I did not test it, and the file is outside what this task may
  edit. If it is as I read it, the SDK is configured only in applications that scan `com.shopify.sdk` or import
  `ShopifyAutoConfiguration`.
- **R3 — REST is legacy.** All REST services still work only as long as Shopify keeps the endpoints. The gift card
  page is already missing.
- **R4 — Deprecated operations kept:** `checkoutBranding`/`checkoutBrandingUpsert`, `currentBulkOperation`,
  `collectionAddProducts`/`collectionRemoveProducts`, and the fields of section 9. They are valid up to 2027-01.
- **R5 — Null input fields.** Input DTOs that are not `NON_NULL`, and the REST request classes, send `null` for
  fields the caller did not set. On an update that can clear values. I kept the behaviour; it deserves a decision.
- **R6 — The `ObjectMapper` change is breaking** for applications that used the SDK's `@Primary` mapper for their
  own snake_case JSON, and for anyone who relied on unknown properties failing.
- **R7 — Retries are now longer in the worst case.** A request that stays throttled waits up to three times, each
  up to 30 seconds. `RetryService` no longer adds jitter to a `Retry-After` wait.
- **R8 — Currency of app charges.** `createAppSubscription` and `createUsageRecord` send USD when the input has
  no currency; `AppSubscriptionInput` has none.
- **R9 — Behaviour changes in fixed methods** that were wrong before and are listed in the changelog:
  `getMetafields` returns nodes, REST updates use PUT, `adjustInventoryLevel` sends `available_adjustment`,
  `getMenuByHandle` returns an empty `Mono` when no menu matches, `GraphQLClient` passes the original error on
  when retries run out.
- **R10 — The snapshot commit `fd78905`** was made while this task was running. It contains intermediate states of
  some files; the working tree is the final state.
