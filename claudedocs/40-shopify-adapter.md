# 40. The Shopify adapter to the unified API

Task `SH-AD` (phase B of the Shopify work), 2026-12-09. Branch `astroryan/mc-shopify`.

Read first: design `20` sections 5, 6, 7, 8; guide `27` sections 3.1 and 4; report `30` section 10 (phase A);
report `34`. The test ledger is `41-shopify-test-ledger.md`.

## 1. What is there now

- **The adapter.** `Shopify.adapter()` returns the `CommerceAdapter` of the platform; `Commerce.of(shopify.adapter())`
  gives a `CommerceClient` per store. All 29 capabilities are supported. Every unified operation is built from the
  generated Admin GraphQL operations of phase A and goes through `ShopifyAdminClient`, so the cost check, the cost
  throttle, the token refresh and the core's retry rule apply to it unchanged. The adapter adds no retry.
- **Typed extensions**, six records in `…shopify.ext`, registered through `ExtensionTypes` (`ServiceLoader`).
- **The legacy code is gone**: `service/**` (69 files), `model/**` (535), `client/**`, `config/**`, `exception/**`,
  `ratelimit/**`, `retry/**`, `monitoring/**`, `graphql/scalar`, `ShopifyApi`, `ShopifyOAuth`, `WebhookProcessor` and
  the handler classes, with their tests (ledger `41`). The `shopify` module has no Spring dependency: `core`,
  `jjwt` and Lombok (compile only) are what is left.
- **The starter's Shopify auto-configuration** is rewritten on `ShopifyApp`, `Shopify`, the adapter and the runtime's
  token store, with the prefix `commerce.shopify.*`. It keeps what review findings 6 and 7 required (no scheduling
  switched on, beans only when Shopify is configured); for finding 8 see the table at the end of section 7.
- Nothing in `core/**`, `build-logic/**`, the contract kit, the unified model or another platform was changed.

Mock-only: **no mapping in this report has been checked against a real store.** Section 9 lists what a live run
must confirm.

## 2. Capability table

Static (`ShopifyCommerceClient.CAPABILITIES`), the same for every store. "Y" = supported; "Y (limited)" = supported,
and `capabilities().of(..).note()` carries the text of the last column. No capability is unsupported, so no
operation throws `UnsupportedCapabilityException` and no contract scenario is skipped by capability.

| Capability | Support | Note the table carries |
| - | - | - |
| `PRODUCT_GET` | Y (limited) | Shows the first 250 variants and 20 images; `ShopifyProduct.moreVariants` says when there are more, `variants().list` returns all |
| `PRODUCT_LIST` | Y (limited) | At most 20 products per page, each with its first 10 variants and 3 images: one query may cost 1,000 points |
| `PRODUCT_CREATE` | Y (limited) | The currency of a variant's price is not sent: prices are in the shop's currency |
| `PRODUCT_UPDATE`, `PRODUCT_DELETE` | Y | |
| `VARIANT_LIST`, `VARIANT_GET`, `VARIANT_CREATE`, `VARIANT_UPDATE`, `VARIANT_DELETE` | Y | |
| `INVENTORY_GET` | Y (limited) | The levels of the first 50 locations |
| `INVENTORY_SET`, `INVENTORY_ADJUST` | Y (limited) | `locationId` is required |
| `LOCATION_LIST` | Y | |
| `ORDER_GET` | Y (limited) | Shows the first 100 lines; `ShopifyOrder.moreLines` says when there are more |
| `ORDER_LIST` | Y (limited) | At most 20 orders per page, each with its first 5 lines |
| `ORDER_CANCEL` | Y (limited) | No refund is made; Shopify cancels in a job, and an order whose job has not finished is returned as it is then |
| `FULFILLMENT_LIST` | Y (limited) | The first 10 fulfillments of the order |
| `FULFILLMENT_CREATE` | Y (limited) | What is fulfilled must be at one location; an order split over locations is fulfilled per location with `ShopifyAdminClient` |
| `FULFILLMENT_UPDATE_TRACKING` | Y | |
| `CUSTOMER_GET`, `CUSTOMER_DELETE` | Y | |
| `CUSTOMER_CREATE` | Y (limited) | `fullName` cannot be set: Shopify derives it from `firstName` and `lastName` |
| `CUSTOMER_UPDATE` | Y (limited) | `fullName` and `defaultAddress` cannot be changed here |
| `CUSTOMER_LIST` | Y (limited) | At most 199 customers per page |
| `WEBHOOK_LIST`, `WEBHOOK_SUBSCRIBE`, `WEBHOOK_UNSUBSCRIBE` | Y | |
| `STORE_GET` | Y | |

The table matches the tests: `ShopifyContractTests.Capabilities` (the kit's `CapabilityContract`) passes, and every
scenario of every other contract class runs (section 7).

## 3. Each unified operation and the native calls behind it

"Requests" counts HTTP requests to Shopify for one call of the operation, without a token refresh or a resend by the
pipeline. A read before a write is a query; **no operation makes more than one write**, so none can stop halfway
between two writes.

| Operation | Native calls (Admin GraphQL 2026-10) | Requests |
| - | - | - |
| `products().get` | `product(id)` with variants (250), media (20), options, `priceRangeV2` for the currency | 1 |
| `products().list` | `products(first ≤ 20, after)` with 10 variants and 3 images each | 1 per page |
| `products().create` | `productSet(input)`: product, options and variants in one mutation | 1 |
| `products().update` | `productUpdate(product: {id, …})` with the fields that are set | 1 |
| `products().delete` | `productDelete(input: {id})` | 1 |
| `variants().list` | `product(id) { variants(first: 250, after) }`, following the cursor | 1 per 250 variants |
| `variants().get` | `productVariant(id)` with its product's ID and currency | 1 |
| `variants().create` | `productVariantsBulkCreate(productId, variants: [one])` | 1 |
| `variants().update` | `productVariantsBulkUpdate(productId, variants: [one])` | 1 |
| `variants().delete` | `productVariantsBulkDelete(productId, variantsIds: [one])` | 1 |
| `inventory().get` | `productVariant(id) { inventoryItem { tracked inventoryLevels(first: 50) { quantities(names: ["available"]) } } }` | 1 |
| `inventory().set` | `productVariant(id)` for the inventory item, then `inventorySetQuantities(input) @idempotent(key)` | 2 (1 read, 1 write) |
| `inventory().adjust` | `productVariant(id)`, then `inventoryAdjustQuantities(input) @idempotent(key)` | 2 (1 read, 1 write) |
| `inventory().locations` | `locations(first: 250, after)`, following the cursor | 1 per 250 |
| `orders().get` | `order(id)` with 100 lines | 1 |
| `orders().list` | `orders(first ≤ 20, after, query)` with 5 lines each; filters become Shopify search terms | 1 per page |
| `orders().cancel` | `orderCancel(orderId, restock, reason, notifyCustomer)` selecting `jobResult { done order { … } }`; when the job has not finished, `order(id)` | 1, or 2 (1 write, 1 read) |
| `fulfillments().list` | `order(id) { fulfillments(first: 10) }` | 1 |
| `fulfillments().create` | `order(id) { fulfillmentOrders(first: 5) { lineItems(first: 50) } }`, then `fulfillmentCreate(fulfillment)` | 2 (1 read, 1 write) |
| `fulfillments().updateTracking` | `fulfillmentTrackingInfoUpdate(fulfillmentId, trackingInfoInput)`; when the request leaves one of number, company and URL unset, `fulfillment(id)` first, so that the unset ones keep their values | 1, or 2 (1 read, 1 write) |
| `customers().get` | `customer(id)` | 1 |
| `customers().list` | `customers(first ≤ 199, after)` | 1 per page |
| `customers().create` | `customerCreate(input)` | 1 |
| `customers().update` | `customerUpdate(input: {id, …})` | 1 |
| `customers().delete` | `customerDelete(input: {id})` | 1 |
| `webhooks().list` | `webhookSubscriptions(first: 250, after)`, following the cursor | 1 per 250 |
| `webhooks().subscribe` | `webhookSubscriptionCreate(topic, webhookSubscription: {uri, format: JSON})` | 1 |
| `webhooks().unsubscribe` | `webhookSubscriptionDelete(id)` | 1 |
| `storeInfo().get` | `shop`, then `shopLocales` | 2 (2 reads) |
| `unwrap(ShopifyAdminClient.class)`, `unwrap(ShopifyRestClient.class)` | The native clients of the same store | 0 |

Rules of the Task, and how the adapter keeps them:

- **Unsupported before any request.** No operation is unsupported. What the adapter cannot do inside a supported
  operation fails before any request with `ValidationException` and a field name: `inventory().set` without
  `locationId`, `customers().update` with `defaultAddress`, a `fullName` that is not "first last", an unknown
  cancel reason, an `OrderQuery.status` of `UNKNOWN`.
- **No sequence of writes.** See the column above. The design's own mapping for `fulfillments().create` (read the
  fulfillment orders, then one `fulfillmentCreate`) is the only two-step write path it names, and it has one write.
- **Response extensions only from the response.** Every field of an extension is part of the one selection that reads
  the object; no operation sends a second request to fill an extension.
- **Foreign extensions** are ignored and reported through `CommerceListener.onExtensionIgnored`
  (`ProductContract`, scenario `product-create-foreign-extension`).
- **Required extension fields.** Shopify needs none, so the kit's "a missing required extension fails before any
  request" does not apply (2 scenarios skipped by the kit's own assumption, section 7).
- **No retries in the adapter**: `ShopifyAdapterWireTest.userErrorsOfAnInventoryAdjustmentReachTheCaller` and
  `MutationUserErrorsTest` assert one request per refused mutation.

### Estimated cost of the reads at their largest page

`ShopifyAdapterCostTest`. The estimate is `ShopifyQueryCost` of phase A (object 1, connection 2 + n × (1 + node));
Shopify's limit for one query is 1,000 points. The Admin client refuses a query above the limit before it sends it,
and the test asserts that every read of the adapter at its largest page is sent.

| Read | Largest page | Estimated cost |
| - | - | - |
| `products().list` | 20 products × (10 variants, 3 images) | 922 |
| `products().get` | 250 variants, 20 images | 800 |
| `variants().list` | 250 variants | 753 |
| `orders().list` | 20 orders × 5 lines | 962 |
| `orders().get` | 100 lines | 713 |
| `fulfillments().list` | 10 fulfillments × 20 lines | 453 |
| `customers().list` | 199 customers | 997 (200 would be above the limit) |

A caller's smaller `pageSize` is sent as it is; a larger one is cut to the largest page without an error
(`PagingContract`, scenario `paging-oversized-page`).

## 4. Section 5 of the design: the Shopify column

**The Shopify column of design section 5 has no "?" cell** (checked cell by cell in 5.4 to 5.10; every "?" of the section is in
one of the other three columns). Nothing was open to settle, and `20-design-multi-commerce.md` is not
edited. What the Task did have to settle are the cells that the design fills but that the 2026-10 schema or the
1,000-point limit force to be read more precisely, and the decisions that phase A left to this Task (report `30`,
section 10):

| Cell or decision | Design says | Settled as | Why |
| - | - | - | - |
| 5.10 `PRODUCT_CREATE` | Y | Y, with **`productSet`** instead of `productCreate` | `ProductCreateInput` of 2026-10 takes no variants. `productCreate` followed by `productVariantsBulkCreate` would be two writes that can stop halfway; `productSet` creates product, options and variants in one mutation |
| 5.4 variant `price` | `price` | `price` (a `Money` scalar without currency) with the currency of `product.priceRangeV2.minVariantPrice.currencyCode`, read in the same selection | A variant has no currency field. On write the currency is not sent (capability note) |
| 5.4 variant `barcode` | `barcode` | `barcode`, read and written, although `ProductVariant.barcode` is deprecated in 2026-10 | The replacement (`inventoryItem` fields) is not in `ProductVariantsBulkInput` for every case; the deprecated field still works in 2026-10. To be revisited at the next version |
| 5.4 `images` | `media` | `media(first)` with `MediaImage.image { url altText }`; other media kinds are left out | Only images have a URL of an image |
| 5.4 `variants`, `images` of a product; 5.6 `lines` of an order | the connection | Cut: 250 variants and 20 images on `get`, 10 and 3 per product on `list`; 100 lines on `get`, 5 per order on `list`. `ShopifyProduct.moreVariants` and `ShopifyOrder.moreLines` say when more exist | The 1,000-point limit (section 3) |
| 5.6 `paymentStatus` | `displayFinancialStatus` | The seven matching names map one to one; **`EXPIRED` → `VOIDED`**; a value the SDK does not know → `UNKNOWN`. The raw name is in `ShopifyOrder.displayFinancialStatus` | An expired authorization can no longer be captured, which is what `VOIDED` means to a caller |
| 5.6 `fulfillmentStatus` | `displayFulfillmentStatus` | `FULFILLED`, `PARTIALLY_FULFILLED` one to one; `UNFULFILLED`, `OPEN`, `PENDING_FULFILLMENT`, `IN_PROGRESS`, `ON_HOLD`, `SCHEDULED`, `REQUEST_DECLINED` → `UNFULFILLED`; `RESTOCKED`, `FULFILLMENT_NOT_REQUIRED` and unknown values → `UNKNOWN`. The raw name is in `ShopifyOrder.displayFulfillmentStatus` | Nothing has shipped in the seven; the two others say nothing about shipping |
| 5.7 fulfillment status | — | `SUCCESS` → `FULFILLED`, everything else → `UNKNOWN`; the raw `status` and `displayStatus` are in `ShopifyFulfillment` | The unified enum has no cancelled or failed fulfillment |
| 5.4 `status` | `status` | `ACTIVE`, `DRAFT`, `ARCHIVED` one to one; `UNLISTED` (new in 2026) and unknown values → `UNKNOWN` | |
| 5.6 `orders().cancel` | `ORDER_CANCEL` Y | `orderCancel` returns a job, not the order. The adapter selects `jobResult { done order }` and returns that order when it is cancelled; otherwise it reads the order once and returns it as it is | Phase A decision: no polling in the adapter |
| 5.6 cancel reason | — | `CancelOrder.reason` is the name of an `OrderCancelReason` in any case (`CUSTOMER`, `DECLINED`, `FRAUD`, `INVENTORY`, `STAFF`, `OTHER`); none → `OTHER`; another text fails before any request | `reason` is required by `orderCancel` |
| 5.6 order list filters | — | Search terms `created_at:>='…'`, `created_at:<='…'`, `updated_at:>=`, `updated_at:<=`, `status:open\|closed\|cancelled`, joined by a space | The `orders` connection filters only through `query` |
| 5.5 `set`, `adjust` | with an idempotency key | Quantity name `available`, reason `correction`. The key is `ShopifyInventory.idempotencyKey` when the caller gives one, otherwise a random UUID per call | A caller that repeats a call after an unknown outcome must pass its own key; a new call gets a new key |
| 5.8 `email`, `phone` | `defaultEmailAddress`, `defaultPhoneNumber` | As designed on read (`Customer.email` and `phone` are deprecated in 2026-10). On write `CustomerInput.email` and `phone` | The input type still has the two fields |
| 5.8 `defaultAddress` on create | — | `CustomerInput.addresses` with the one address (deprecated in 2026-10 but the only way in one write); on update it is refused | A second write (`customerAddressCreate`) could stop halfway |
| 5.9 webhook topics | `orders/create`, … | `WebhookSubscription.platformTopic` is the Admin enum name (`ORDERS_CREATE`); deliveries carry `orders/create` (`ShopifyWebhookVerifier`) | The API names a topic by its enum, the delivery by its header |
| 5.10 page sizes | — | `ShopifyPageLimits`: products 20, orders 20, customers 199, other lists 250 | Section 3 |
| Not found | — | A query that answers `null` completes empty for `get`. A mutation's user error with the code `NOT_FOUND` or ending in `DOES_NOT_EXIST`, or without a code and a message that says "does not exist" or "not found", becomes `CommerceException` of kind `NOT_FOUND` | The kit's `ErrorContract`; the messages are from the documentation (section 9) |

## 5. Extension classes

All are records in `io.github.astroryan.commerce.shopify.ext`, registered by `ShopifyExtensionTypes`. **No field of any
extension is required.** "R" = filled by the adapter on read, "W" = taken on write.

| Class (extends) | Field | R / W | Meaning |
| - | - | - | - |
| `ShopifyProduct` (`ProductExtension`) | `productType` | R W | |
| | `templateSuffix` | R W | |
| | `seoTitle`, `seoDescription` | R W | `seo { title description }` |
| | `category` | R W | The taxonomy category ID |
| | `legacyResourceId` | R | The numeric ID of REST and of webhooks |
| | `onlineStoreUrl` | R | |
| | `moreVariants` | R | True when the product has more variants than the response shows |
| `ShopifyVariant` (`VariantExtension`) | `tracked` | R W | `inventoryItem.tracked` |
| | `inventoryItemId` | R | For native inventory calls |
| | `title` | R | Shopify's own title of the variant |
| `ShopifyInventory` (`InventoryExtension`) | `idempotencyKey` | W | The key of `@idempotent` for `set` and `adjust` |
| | `inventoryItemId` | R | |
| `ShopifyOrder` (`OrderExtension`) | `displayFinancialStatus`, `displayFulfillmentStatus` | R | The raw names |
| | `sourceName`, `tags`, `note` | R | |
| | `presentmentCurrency` | R | |
| | `moreLines` | R | True when the order has more lines than the response shows |
| `ShopifyFulfillment` (`FulfillmentExtension`) | `status`, `displayStatus` | R | The raw names |
| `ShopifyCustomer` (`CustomerExtension`) | `tags`, `note` | R W | |
| | `numberOfOrders`, `amountSpent` | R | |

`ShopifyVariant`, `ShopifyInventory` and `ShopifyFulfillment` are not in the design's list (section 8 below).

## 6. A caller's example

```java
CommerceRuntime runtime = CommerceRuntime.builder().build();
Shopify shopify = Shopify.create(ShopifyApp.builder().clientId("…").clientSecret("…").build(), runtime);
Commerce commerce = Commerce.of(shopify.adapter());

StoreRef store = StoreRef.of(Platform.SHOPIFY, "acme.myshopify.com");
CommerceClient client = commerce.client(store);

// Create a product with a Shopify extension: one productSet mutation
Product product = client.products().create(CreateProduct.builder()
        .title("Snowboard")
        .status(ProductStatus.DRAFT)
        .variant(CreateVariant.builder().sku("SB-1").price(Money.of("699.95", "USD"))
            .extension(ShopifyVariant.tracked(true)).build())
        .extension(ShopifyProduct.builder().productType("Snowboards").seoTitle("The snowboard").build())
        .build())
    .block();

// List open orders page by page (at most 20 per page on Shopify)
String cursor = null;
do {
    Page<Order> page = client.orders().list(OrderQuery.builder()
        .status(OrderStatus.OPEN).pageSize(20).cursor(cursor).build()).block();
    for (Order order : page.items()) {
        // Read the extension from the response
        boolean cut = order.extension(ShopifyOrder.class).map(ShopifyOrder::moreLines).orElse(false);
        String rawStatus = order.extension(ShopifyOrder.class).map(ShopifyOrder::displayFinancialStatus).orElse(null);
    }
    cursor = page.nextCursor();
} while (cursor != null);
// or: client.orders().listAll(query) as a Flux

// Drop to the native client from a unified object: everything the 2026-10 schema has
ShopifyAdminClient admin = client.unwrap(ShopifyAdminClient.class);
var metafields = admin.execute(AdminQueries.product(product.id())
    .select(p -> p.id().metafields(10, m -> m.namespace().key().value()))).block();
```

## 7. Contract results and test counts

Mock mode, through the kit's `MockContractBackend` on a mock server; 34 fixture scenarios under
`shopify/src/test/resources/contract/`.

**Every fixture is written by hand** in the shape of the adapter's selection, from the 2026-10 schema file of the
repository and Shopify's reference pages; none is a recording of a real response. Each scenario's `source.txt` says so
and names the page and the date (2026-12-09).

| Contract class | Nested class of `ShopifyContractTests` | Scenarios | Passed | Skipped |
| - | - | - | - | - |
| `ProductContract` | `Products` | 5 | 4 | 1 (kit's assumption, below) |
| `VariantContract` | `Variants` | 3 | 3 | 0 |
| `InventoryContract` | `Inventory` | 4 | 4 | 0 |
| `OrderContract` | `Orders` | 8 | 8 | 0 |
| `FulfillmentContract` | `Fulfillments` | 3 | 2 | 1 (kit's assumption, below) |
| `CustomerContract` | `Customers` | 3 | 3 | 0 |
| `WebhookSubscriptionContract` | `Webhooks` | 1 | 1 | 0 |
| `StoreContract` | `Store` | 2 | 2 | 0 |
| `PagingContract` | `Paging` | 3 | 3 | 0 |
| `ErrorContract` | `Errors` | 5 | 5 | 0 |
| `CapabilityContract` | `Capabilities` | 2 | 2 | 0 |
| **Sum** | | **39** | **37** | **2** |

Skipped by capability: **0** (every capability is supported). Skipped by the kit's own assumption: **2**, both
`aMissingRequiredExtensionFailsBeforeAnyRequest` (`ProductContract`, `FulfillmentContract`): Shopify requires no
extension field. `WebhookReceiveContract` (3 scenarios) passes in `ShopifyWebhookReceiveContractTest` since phase A.

### The whole build

`./gradlew clean build integrationTest --rerun-tasks` on 2026-12-09, at the commit before this report:
`BUILD SUCCESSFUL`, 93 tasks executed, no failure and no error in any module.

| Module, task | Tests | Skipped | Before this Task | |
| - | - | - | - | - |
| `core` `test` | 256 | 2 | 256, 2 skipped | unchanged |
| `build-logic` `test` | 38 | 0 | 38 | unchanged |
| `build-logic/openapi-client-test` `test` | 8 | 0 | 8 | unchanged |
| `shopline-global` `test` | 80 | 0 | 80 | unchanged |
| `shopline-asia` `test` | 62 | 0 | 62 | unchanged |
| `cafe24` `test` | 57 | 0 | 57 | unchanged |
| `shopify` `test` | **144** | 2 | 117 legacy + 55 of phase A | 55 of phase A, 39 contract scenarios, 33 new (below), 17 kept session tests |
| `shopify` `integrationTest` | **0** | 0 | 125 legacy | all accounted for in ledger `41`; section 8, item 8 |
| `spring-boot-starter` `test` | **22** | 0 | 18 | 18 kept on the new types, 1 new webhook case, 3 scheduling cases moved in from `shopify` |
| every other `integrationTest` | 0 | 0 | 0 | unchanged |

The 2 skipped tests of `shopify` are the kit's two assumption skips above. The 33 new tests of the module:
`ShopifyReplayTest` 12, `ShopifyAdapterWireTest` 14, `ShopifyAdapterCostTest` 3, `MutationUserErrorsTest` 2 (578
mutations, 594 user error fields), and 2 added to `ShopifyAdminClientTest`.

No test was weakened or skipped to get this result. Two tests assert less than their legacy form, both in the
starter's `WebhookControllerTest` and both described in ledger `41` (the last table): the route through Spring MVC,
and the decoding of a body in a declared non-UTF-8 charset.

`git grep -n -E "shopify\.(service|model|client|config|exception|ratelimit|retry|monitoring)\b|ShopifyApi\b|ShopifyOAuth\b|WebhookProcessor" -- "*.java" "*.gradle"`
finds nothing. `git grep org.springframework -- shopify` finds nothing. The same search finds the deleted names in
`README.md` and `CHANGELOG.md` only (section 10, item 5).

### Review fixes of `05-review-fixes.md` that are Shopify's to hold

| Finding | Behaviour | Held by |
| - | - | - |
| 1 | A mutation is sent again only when Shopify did not process it (429, `THROTTLED`) or it carries an idempotency key with a value | `ShopifyReplayTest`, `ShopifyAdminClientTest` |
| 2 | A webhook is verified over the bytes received, and nothing reads it before | `ShopifyWebhookReceiveContractTest`, starter `WebhookControllerTest` |
| 3, 4 | The deploy script: not Shopify code, untouched | — |
| (no number) | A refused mutation fails with its user errors | `MutationUserErrorsTest`, `ShopifyAdapterWireTest` |
| 6 | The SDK does not enable scheduling; the session store has its own cleanup thread, stopped with the context | starter `ShopifySessionSchedulingTest`, `SessionCleanupSchedulingTest` |
| 7 | The auto-configuration registers beans only when Shopify is configured or switched on, and a partial configuration stops the start with the missing property names | starter `ShopifyAutoConfigurationRegistrationTest` |
| 8 | Spring Boot 3.4 was the floor because the SDK's mapper bean needed `@Bean(defaultCandidate = false)`. The SDK now defines no `ObjectMapper` bean at all, so that need is gone; the application's mapper stays Spring Boot's own. Whether the documented floor can be lowered is the owner's (the starter was run on the repository's Spring Boot version only) | starter `ShopifyAutoConfigurationRegistrationTest.keepsTheSdkMapperApartFromTheApplicationsMapper` |
| 9, 12, 13 | Throttle and retry timing | `core` since T1a; on Shopify's responses `ShopifyThrottleTest`, `ShopifyReplayTest` |

## 8. Deviations from the design

| # | Design | Built | Reason |
| - | - | - | - |
| 1 | The adapter in `…shopify.adapter` (9.2, `SH-AD` row) | Package-private classes in the root package `…shopify` (`ShopifyAdapter`, `ShopifyCommerceClient`, `Shopify*Operations`, `ShopifyMapping`, `ShopifyPageLimits`) | The adapter needs `Shopify`'s package-private parts and is reached only through `Shopify.adapter()`; nothing of it is public |
| 2 | `productCreate` for `PRODUCT_CREATE` | `productSet` | Section 4, first row |
| 3 | Extension classes for product, order, customer | Also `ShopifyVariant`, `ShopifyInventory`, `ShopifyFulfillment` | `tracked` and the inventory item ID belong to a variant; the idempotency key belongs to an inventory request; the raw fulfillment status would otherwise be lost |
| 4 | 7.4: "one row per existing test class" in the ledger | One row per test | The Task asked for every test |
| 5 | 7.4 counts 160 unit tests | 117 legacy unit tests in the module at the start of this Task | 117 and 125 are what the result files showed; the Task text names the same numbers |
| 6 | 7.3: `WebhookControllerTest` through Spring MVC | The controller's method is called with the bytes | Section 10, item 1 |
| 7 | `shopify.webhook-secret`, `shopify.host-name`, `shopify.api-version`, `shopify.admin-api-access-token`, … | `commerce.shopify.enabled`, `client-id`, `client-secret`, `scopes`, `redirect-uri`, `client-credentials`, `webhook-secret`, and `commerce.shopify.webhook.enabled` for the endpoint | `ShopifyApp` takes these; the version is fixed per release; tokens are in the `TokenStore` |
| 8 | Integration tests stay tagged `integration` | The `shopify` module has no test with that tag any more; its mock-server tests run in `test` | The legacy integration tests started a Spring context, which the module no longer has. `integrationTest` of the module runs 0 tests |
| 9 | `JwtTokenValidator`, `SessionManager` "unchanged" | The Spring annotations are removed; `JwtTokenValidator` takes `ShopifyApp`; failures are `CommerceException` (`AUTHENTICATION`, `PERMISSION`) instead of `ShopifyApiException`; `InMemorySessionStore.init()` and `destroy()` are called by the starter's bean definition | The legacy exception and config classes are deleted |

## 9. Confirm with a live store

Class: **W** = a wrong guess changes what is written to the store; **R** = it changes what a caller reads;
**E** = it changes an error or a limit only.

| # | What | Class | Where |
| - | - | - | - |
| 1 | `productSet` with one variant and no options needs the default option `Title` / `Default Title` as the adapter sends it, and creates exactly one variant | W | `ShopifyProductOperations.create`, fixture `product-create-get-delete` |
| 2 | `productSet` accepts `inventoryItem.tracked`, `sku`, `barcode`, `price`, `compareAtPrice` on a variant as sent | W | same |
| 3 | `productVariantsBulkCreate` on a product that has only the default variant: adds a second variant, or replaces the default one (strategy argument) | W | `ShopifyVariantOperations.create`, fixture `variant-create-delete` |
| 4 | `inventorySetQuantities` and `inventoryAdjustQuantities` with name `available`, reason `correction`, without `changeFromQuantity`, and `@idempotent(key:)`: accepted, and a repeat with the same key changes nothing | W | `ShopifyInventoryOperations` |
| 5 | `quantityAfterChange` of the `available` change is the new available quantity at that location | R | `ShopifyInventoryOperations.adjust` |
| 6 | `orderCancel` with `restock`, `reason`, `notifyCustomer` and without `refundMethod` cancels without a refund; `jobResult` is filled in the mutation's own response when the job is quick | W | `ShopifyOrderOperations.cancel` |
| 7 | `fulfillmentCreate` with `lineItemsByFulfillmentOrder: [{fulfillmentOrderId}]` and no line list fulfils everything that remains of that fulfillment order | W | `ShopifyFulfillmentOperations.create` |
| 8 | `fulfillmentTrackingInfoUpdate` replaces the whole tracking info (so that the adapter's read of the unset fields is needed) | W | `ShopifyFulfillmentOperations.updateTracking` |
| 9 | `customerCreate` with the deprecated `addresses` sets the default address | W | `ShopifyCustomerOperations.create` |
| 10 | `webhookSubscriptionCreate(topic, webhookSubscription: {uri, format})` for an HTTPS address in 2026-10 | W | `ShopifyStoreOperations.subscribe` |
| 11 | The search syntax of the order filters, with quotes around an ISO-8601 instant, and that `orders` without `status:` returns open orders only (Shopify's default) while the unified list without a status means all | R | `ShopifyOrderOperations.search`. **If the default is "open only", the adapter must send `status:any` when no status is given** |
| 12 | The currency of a variant's price equals `priceRangeV2.minVariantPrice.currencyCode` (shop currency) | R | `ShopifyMapping.currency` |
| 13 | A product, order or customer that does not exist: `null` on read; the user error code or message of `productUpdate`, `productDelete`, `customerUpdate`, `customerDelete`, `orderCancel`, `webhookSubscriptionDelete` | E | `ShopifyCommerceClient.execute`, fixtures `error-*` |
| 14 | The real requested cost of each read of section 3 against the estimate; the limit of 1,000 | E | `ShopifyAdapterCostTest`, `ShopifyQueryCost` |
| 15 | `shopLocales` is readable with the scopes an app normally has (`read_locales`); without it `storeInfo().get` fails | E | `ShopifyStoreOperations.get` |
| 16 | `displayFulfillmentStatus` values of real orders, to check the mapping table of section 4 | R | `ShopifyMapping` |
| 17 | A delivery of each of the 13 unified webhook topics carries the header value the verifier maps | R | `ShopifyWebhookVerifier` (phase A) |

## 10. Needed from the starter Task (`ST`)

The Task wrote `starter/shopify/**` and `starter/webhook/**` only.

1. **`spring-boot-starter/build.gradle`: a test dependency on Spring MVC**
   (`testImplementation 'org.springframework.boot:spring-boot-starter-web'`). Until phase B the starter's tests got
   Spring MVC and the servlet API through the `shopify` module's `api` dependency on the web starter, which is now
   removed. `WebhookControllerTest` therefore calls the controller's method instead of going through `MockMvc`; the
   binding of `@RequestBody byte[]` is not exercised. With the dependency the test can go back to `MockMvc`
   unchanged in its assertions. The `compileOnly 'jakarta.servlet:jakarta.servlet-api'` and Lombok lines of that file
   are still used (Lombok by `ShopifyProperties`); the servlet line is not used by the Shopify classes any more.
2. **The common `CommerceRuntime` bean.** `ShopifyAutoConfiguration.commerceRuntime` is `@ConditionalOnMissingBean`:
   it takes the application's `TokenStore` bean if there is one and every `CommerceListener` bean. When `ST` defines
   the common runtime it must be ordered before the platform configurations (`@AutoConfiguration(before = …)` or the
   platform classes `after` it), and this method can then go. A `Commerce` bean from all `CommerceAdapter` beans is
   `ST`'s too; the Shopify configuration exposes `shopifyCommerceAdapter`.
3. **The activation condition.** `ShopifyConfiguredCondition` is Shopify's own; the design wants one class used with
   four prefixes. Its rule: `commerce.<key>.enabled=false` never, `=true` always (and validate), unset → active when
   `client-id` or `client-secret` has a value.
4. **The webhook endpoint.** `starter/webhook/WebhookController` is Shopify's endpoint at `POST /webhooks/shopify` on
   the new verifier, with `WebhookHandler` (new, same package) as the callback, not registered by the
   auto-configuration and guarded by `commerce.shopify.webhook.enabled=true`, as before. It already answers
   `replyBody()` as `text/plain` when a verifier gives one, 401 for a refused delivery and 500 when a handler fails.
   For the unified endpoint, `ST` can generalise it over the `WebhookVerifier` of each platform.
5. **Files outside this Task's ownership that still describe the legacy API**:
   `spring-boot-starter/src/main/resources/application.properties.example` (the `shopify.*` properties),
   `spring-boot-starter/src/main/resources/META-INF/spring.factories` (the pre-Boot-3 registration; the imports file
   is what Boot 3 reads), and the root `README.md` and `CHANGELOG.md` (`ShopifyApi`, `WebhookProcessor`, the
   deleted services and deprecated methods, the property names).

## 11. Open questions for the owner

1. **Section 9, item 11** is the one mapping that may be wrong in a way a caller would notice at once: whether an
   unfiltered order list must send `status:any`. It needs one request against a store, or the owner's knowledge.
2. **The changelog entry for 2.0** (design 7.2: "every deprecated method … listed in the changelog with the native
   operation to call") is not written: `CHANGELOG.md` is not this Task's file. Who writes it?
3. **Page sizes.** 20 products or orders per page is small for a full export. The alternative is a list that shows
   no variants or lines at all and costs 1 point per node (250 per page); the unified model would then return
   products without variants from `list`. Keep the present trade-off?
4. **`ProductVariant.barcode` and `CustomerInput.addresses`** are deprecated in 2026-10 and used. Acceptable until
   the next API version, when the generator will show whether they are gone?
5. **`shopify.webhook.enabled` → `commerce.shopify.webhook.enabled`** and the other renamed properties break existing
   configurations without a message. Should the starter log a hint when it sees a legacy `shopify.*` property?
6. **Lombok** stays in the `shopify` module for five session and session-token classes. Remove it by writing them
   out (about 400 lines), or leave it?
