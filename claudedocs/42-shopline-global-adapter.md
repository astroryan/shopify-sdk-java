# 42 — SHOPLINE global: the adapter to the unified API, and the Storefront client (phase B)

Written on 2026-12-09 on branch `astroryan/mc-shopline-global`, on top of `275b3bb`. It covers the rows `SG-AD` and
`SG-GEN` step 2 of design section 9.2 (`20-design-multi-commerce.md`). Phase A is report `31`.

**Nothing here was checked against a real store.** Every HTTP test uses MockWebServer; the fixtures are the
examples of the stored specification where it has one, and written by hand where it has none (section 6.3).

## 1. What was built

| Part | Where | Size |
| - | - | - |
| Adapter: the 29 unified operations on the generated Admin REST client | `shopline-global/…/shoplineglobal/adapter/` (17 classes; one is public, `ShoplineGlobalAdapter`) | 29 of 29 supported |
| Extension classes | `…/shoplineglobal/ext/` (5 records and `ShoplineGlobalExtensionTypes`, named in `META-INF/services`) | section 4 |
| `ShoplineGlobal.adapter()` | the entry class; one adapter per entry | — |
| Storefront GraphQL client (`SG-GEN` step 2) | generated into `…/shoplineglobal/storefront/v20260901/` by `commerce.graphql-client`; `ShoplineGlobalStorefront` in `…/graphql/`; `ShoplineGlobal.storefront(store, token)` | 317 types, 61 queries, 52 mutations |
| Starter | `spring-boot-starter/…/starter/shoplineglobal/`: `ShoplineGlobalAutoConfiguration`, `ShoplineGlobalProperties` | 3 beans |
| Contract kit | `shopline-global/src/test/…/contract/` and `src/test/resources/contract/` | 34 scenario directories, 105 request and response pairs |

The adapter uses Admin REST only. Admin GraphQL stays the raw client of phase A; the Storefront client is native
only and no part of the adapter.

## 2. The capability table

All 29 are supported. `client.capabilities()` answers from a constant (`ShoplineGlobalCapabilities.TABLE`).

| Capability | Support | Note of `describe` |
| - | - | - |
| `PRODUCT_GET`, `_LIST`, `_CREATE`, `_UPDATE`, `_DELETE` | Y | — |
| `VARIANT_LIST`, `_GET`, `_CREATE`, `_UPDATE`, `_DELETE` | Y | — |
| `INVENTORY_GET`, `_SET`, `_ADJUST`, `LOCATION_LIST` | Y | — |
| `ORDER_GET`, `ORDER_CANCEL` | Y | — |
| `ORDER_LIST` | Y² | "the status filter takes OPEN and CANCELLED: SHOPLINE global has no closed state for an order, so CLOSED cannot be filtered" |
| `FULFILLMENT_LIST`, `_CREATE`, `_UPDATE_TRACKING` | Y | — |
| `CUSTOMER_GET`, `_LIST`, `_CREATE`, `_UPDATE`, `_DELETE` | Y | — |
| `WEBHOOK_LIST`, `_SUBSCRIBE`, `_UNSUBSCRIBE` | Y | — |
| `STORE_GET` | Y | — |

No capability requires an extension. The one restricted case, `orders().list` with `status = CLOSED` (or
`UNKNOWN`), fails with `UnsupportedCapabilityException` naming `status`, before any request.

What is refused with a `ValidationException` before any request, because SHOPLINE global cannot take the value
(each is asserted in `ShoplineGlobalAdapterTest.whatShoplineGlobalCannotTakeIsRefusedBeforeAnyRequest`):

| Operation | Refused value | Why |
| - | - | - |
| `products().create` | `ShoplineGlobalProduct.standardCategoryId` | The create body has no such field; the update body has |
| `products().create`, `update` | `status = UNKNOWN` | No platform value |
| `products().create` | more than 5 options | "Maximum size: 5" |
| `products().create`, `variants().create`, `update` | a price whose currency is not the store's | A price is sent without a currency. This one is refused after the store was read, before the write |
| `variants().create`, `update` | an option value whose name is not an option of the product | `option1` to `option5` are positions |
| `inventory().set`, `adjust` | no `locationId`; no quantity or delta | Required by the platform (design 5.5) |
| `fulfillments().create`, `updateTracking` | a tracking company or URL without a number; on update no number at all | `tracking_number` is required in `tracking_info_list` |
| `fulfillments().create` | an order line ID that is not a whole number; a line without a quantity | The body types `line_items[].id` as an integer |
| `fulfillments().updateTracking` | `notifyCustomer = true` | The body has no notification |
| `customers().create`, `update` | `fullName` without `firstName` and `lastName` | Only the two names are stored |
| `customers().update` | `defaultAddress` | Section 7, deviation 10 |
| `webhooks().subscribe` | `WebhookTopic.UNKNOWN` | No platform topic |
| `webhooks().unsubscribe` | an ID that is not a whole number | The path types it as an integer |

## 3. Each unified operation and its native calls

Paths are after `/admin/openapi/v20260901`. "Shop" is `GET /merchants/shop.json`, the read of the store's
currency: it is sent **once per store and entry object**, before the first operation that needs a currency, and
kept (`ShoplineGlobalAdapter`). The table counts it as "+ shop once". No operation writes more than once, and
none is emulated by a sequence of writes: where there are two requests, the first is a read.

| Operation | Native calls, in order (`api.<tag>().<method>`) | Requests |
| - | - | - |
| `products().get` | `product().getAProduct` `GET /products/{id}.json`; 404 → empty | 1 + shop once |
| `products().list` | `product().getProductsWithResponse` `GET /products/products.json?limit&page_info`; cursor from the `link` header | 1 per page + shop once |
| `products().create` | `product().createAProduct` `POST /products/products.json` | 1 + shop once |
| `products().update` | `product().updateAProduct` `PUT /products/{id}.json`, set fields only | 1 + shop once |
| `products().delete` | `product().deleteAProduct` `DELETE /products/{id}.json` | 1 |
| `variants().list` | `product().getAProduct`: the variants of the product response | 1 + shop once |
| `variants().get` | `product().getAProduct`, then the variant with that ID; no product or no such variant → empty | 1 + shop once |
| `variants().create` | `product().getAProduct` (option names), then `productVariant().createAVariant` `POST /products/{id}/variants.json` | 2 + shop once |
| `variants().update` | `product().getAProduct` (option names; the variant must be one of the product), then `productVariant().updateAVariant` `PUT /products/variants/{variant_id}.json` | 2 + shop once |
| `variants().delete` | `productVariant().deleteAVariant` `DELETE /products/{id}/variants/{variant_id}.json` | 1 |
| `inventory().get` | `productVariant().getAProductVariant` `GET /products/variants/{variant_id}.json` (for `inventory_item_id`, `inventory_tracker`), then `inventory().getInventoryQuantities` `GET /inventory_levels.json?inventory_item_ids=` | 2 |
| `inventory().set` | `getAProductVariant`, then `inventory().setTheInventoryQuantity` `POST /inventory_levels/set.json` | 2 |
| `inventory().adjust` | `getAProductVariant`, then `inventory().adjustTheInventoryQuantity` `POST /inventory_levels/adjust.json` | 2 |
| `inventory().locations` | `location().getLocations` `GET /locations/list.json` | 1 |
| `orders().get` | `orderManagement().getOrders` `GET /orders.json?ids={id}&status=any`; an empty list → empty | 1 |
| `orders().list` | `orderManagement().getOrdersWithResponse` `GET /orders.json?status&created_at_min&created_at_max&updated_at_min&updated_at_max&limit`, or `?page_info&limit` with a cursor | 1 per page |
| `orders().cancel` | `orderManagement().cancelOrder` `POST /orders/{id}/cancel.json` | 1 |
| `fulfillments().list` | `shippingAndFulfillment().queryAllFulfillmentsForAnOrder` `GET /orders/{id}/fulfillments.json` | 1 |
| `fulfillments().create` | `shippingAndFulfillment().createAFulfillmentBasedOnAnOrder` `POST /orders/{id}/fulfillments.json` | 1 |
| `fulfillments().updateTracking` | `shippingAndFulfillment().updateTrackingNumber` `POST /orders/{id}/fulfillments/{fulfillment_id}/update_tracking.json` | 1 |
| `customers().get` | `customerInformation().getACustomer` `GET /customers/v2/{id}.json`; 404 or `{"customer": {}}` → empty | 1 |
| `customers().list` | `customerInformation().getCustomersWithResponse` `GET /v2/customers.json?limit&page_info` | 1 per page |
| `customers().create` | `customerInformation().createACustomer` `POST /customers.json` | 1 |
| `customers().update` | `customerInformation().updateACustomer` `PUT /customers/{id}.json`, set fields only | 1 |
| `customers().delete` | `customerInformation().deleteCustomerInformation` `DELETE /customers/{id}.json` | 1 |
| `webhooks().list` | `webhook().getAListOfSubscribedWebhooks` `GET /webhooks.json` | 1 |
| `webhooks().subscribe` | `webhook().subscribeToAWebhook` `POST /webhooks.json` with `api_version = v20260901` | 1 |
| `webhooks().unsubscribe` | `webhook().unsubscribeFromAWebhook` `DELETE /{id}/webhooks.json` | 1 |
| `storeInfo().get` | `store().queryStoreInformation` `GET /merchants/shop.json` | 1 |

The three costs that are not one request, and why:

- **The store's currency (shop, once).** A product and a variant of SHOPLINE global carry `price` as a text
  without a currency, and `Money` needs one. The order carries its own `currency`, so order operations never
  read the store. A failed read is not kept: the next operation asks again. A merchant who changes the store's
  currency needs a new `ShoplineGlobal`.
- **Variants through the product.** A variant has `option1` to `option5` (values) and no option names; only the
  product names them. The design's field table wants `OptionValue(name, value)`, so variants are read from
  `GET /products/{id}.json`, which has both in one response, and a variant is written after the product was read
  (the names decide which `optionN` a value goes to). `getVariantsForAProduct` and `getAProductVariant` are not
  used for variant reads.
- **Inventory through the variant.** Levels are addressed by `inventory_item_id`, which the variant names.

Paging: the page size is reduced to the largest `limit` the specification documents (`ShoplineGlobalPagingLimits`:
products 50, orders 100, customers 250) and sent only when the caller names one. The unified cursor is the
`page_info` of the `link` header's `rel="next"`; a request with a cursor carries `page_info` and `limit` and no
filter.

Retry: the adapter adds none. No write is sent again after a 5xx; the Javadoc of each writing operation says how
to find out whether it was processed.

## 4. Extension classes

Records in `io.github.astroryan.commerce.shoplineglobal.ext`. **No field is required on any request.** "Read
only" fields have no builder method and are never sent. The extension is always present on an entity read from
SHOPLINE global, filled from the same response.

| Class (entity) | Read and write | Read only |
| - | - | - |
| `ShoplineGlobalProduct` (product) | `subtitle`, `spu`, `productCategory`, `standardCategoryId` (update only; refused on create) | `path`, `rawStatus` |
| `ShoplineGlobalVariant` (variant) | `inventoryTracker`, `inventoryPolicy` (`deny`, `continue`) | `inventoryItemId` |
| `ShoplineGlobalOrder` (order) | — | `note`, `buyerNote`, `poNumber`, `companyId`, `companyLocationId`, `rawStatus`, `financialStatus`, `fulfillmentStatus` |
| `ShoplineGlobalFulfillment` (fulfillment) | — | `name`, `rawStatus`, `shipmentStatus` |
| `ShoplineGlobalCustomer` (customer) | `note`, `tags` (one text with commas), `acceptsMarketing` | `state`, `ordersCount`, `totalSpent`, `currency` |

No extension class for order lines, inventory levels and the request scope: extensions of other platforms on
those requests are reported to the listener, nothing else. In the SDK's JSON form the key is `shopline-global`,
and `platform` is not written (`aUnifiedProductWithItsExtensionsSurvivesTheSdksJsonForm`).

## 5. A caller's example

Everything from `Commerce.of` on is the test `ShoplineGlobalAdapterTest.theCallersExampleOfTheReport`, call for
call, so it compiles and runs against a mock server (there with a timeout on every `block`).

```java
CommerceRuntime runtime = CommerceRuntime.builder().build();
ShoplineGlobal shoplineGlobal = ShoplineGlobal.create(ShoplineGlobalApp.builder()
        .appKey(appKey).appSecret(appSecret).scopes("write_products", "read_orders").build(), runtime);
Commerce commerce = Commerce.of(shoplineGlobal.adapter());
CommerceClient client = commerce.client(StoreRef.of(Platform.SHOPLINE_GLOBAL, "acme"));   // acme.myshopline.com

// Create a product with the SHOPLINE global extensions. Prices are in the store's currency.
Product created = client.products().create(CreateProduct.builder()
        .title("Linen shirt")
        .descriptionHtml("<p>Washed linen.</p>")
        .status(ProductStatus.DRAFT)
        .options(List.of(new ProductOption("Size", List.of("M"))))
        .variant(CreateVariant.builder().sku("LS-01").price(Money.of("39.00", "USD"))
                .optionValues(List.of(new OptionValue("Size", "M")))
                .extension(ShoplineGlobalVariant.builder().inventoryPolicy("continue").build()).build())
        .extension(ShoplineGlobalProduct.builder().subtitle("Summer 2027").spu("LS").build())
        .build()).block();

// List orders page by page (at most 100 a page); or client.orders().listAll(query) as one stream.
OrderQuery query = OrderQuery.builder().createdAfter(since).pageSize(100).build();
List<Order> orders = new ArrayList<>();
Page<Order> page = client.orders().list(query).block();
orders.addAll(page.items());
while (page.hasNext()) {
    page = client.orders().list(query.withCursor(page.nextCursor())).block();
    orders.addAll(page.items());
}

// Read the extension from a response.
Order order = orders.get(0);
String purchaseOrder = order.extension(ShoplineGlobalOrder.class).map(ShoplineGlobalOrder::poNumber).orElse(null);
String itemId = created.variants().get(0).extension(ShoplineGlobalVariant.class).orElseThrow().inventoryItemId();

// Drop to a native call from a unified object: its store and its ID are the platform's own.
ShoplineGlobalAdminApi api = commerce.client(order.store()).unwrap(ShoplineGlobalAdminApi.class);
GetRefundsAssociatedWithAnOrderResponse refunds = api.orderManagement().getRefundsAssociatedWithAnOrder(
        GetRefundsAssociatedWithAnOrderRequest.builder().orderId(order.id()).build()).block();
```

`unwrap` also returns `ShoplineGlobalAdminGraphQl` (raw). The Storefront client needs a Storefront token and
comes from the entry class: `shoplineGlobal.storefront(store, token).execute(StorefrontQueries.shop())`.

## 6. Evidence

### 6.1 The contract kit in mock mode

Twelve contract classes, 42 scenarios: **40 run and pass, 2 skipped, 0 failed.** No scenario is skipped by a
capability, because no capability is unsupported; the two skipped are the kit's own assumption "requires no
extension here" (`aMissingRequiredExtensionFailsBeforeAnyRequest` of products and of fulfillments), which is
correct for a platform without a required extension.

| Contract class | Subclass | Scenarios | Run | Skipped |
| - | - | - | - | - |
| `ProductContract` | `ShoplineGlobalContractTest.Products` | 5 | 4 | 1 (no required extension) |
| `VariantContract` | `.Variants` | 3 | 3 | 0 |
| `InventoryContract` | `.Inventory` | 4 | 4 | 0 |
| `OrderContract` | `.Orders` | 8 | 8 | 0 |
| `FulfillmentContract` | `.Fulfillments` | 3 | 2 | 1 (no required extension) |
| `CustomerContract` | `.Customers` | 3 | 3 | 0 |
| `WebhookSubscriptionContract` | `.WebhookSubscriptions` | 1 | 1 | 0 |
| `WebhookReceiveContract` | `ShoplineGlobalWebhookVerifierTest` (phase A) | 3 | 3 | 0 |
| `StoreContract` | `.Store` | 2 | 2 | 0 |
| `PagingContract` | `.Paging` | 3 | 3 | 0 |
| `ErrorContract` | `.Errors` | 5 | 5 | 0 |
| `CapabilityContract` | `.CapabilityTable` | 2 | 2 | 0 |

All five order filter scenarios end with the filter applied (`createdAfter`, `createdBefore`, `updatedAfter`,
`updatedBefore`, `status`), none with a refusal. The capability table of section 2 is what
`CapabilityContract` reads: 29 supported, of which one with a note.

### 6.2 Other tests of phase B

| Test class | Tests | What |
| - | - | - |
| `ShoplineGlobalAdapterTest` | 11 | The currency is read once and kept, and asked for again after a failed read; the refusals of section 2; the order mapper on discounts, price sets and the B2B fields; the cursor request; inventory of a variant of another product; registration with `Commerce`, `unwrap`; the SDK's JSON form; the caller's example |
| `adapter.ShoplineGlobalStatusesTest` | 3 | Every documented status value and one unknown per table; times, amounts, tags, limits |
| `graphql.GeneratedStorefrontValidationTest` | 2 | 61 queries and 52 mutations with every optional argument, and 215 selection classes with every field, validated by graphql-java against `spec/storefront-v20260901.json` |
| `ShoplineGlobalStorefrontTest` | 4 | A generated query with the Storefront token; a connection page by page; a query is sent again after a 502 and a mutation is not; another platform's store is refused |
| starter `ShoplineGlobalAutoConfigurationTest` | 3 | No bean without `app-key`; binding and the three beans; an application's own app bean wins |

### 6.3 Where the fixtures come from

Each scenario directory has a `source.txt` with one line per response. Of the 105 responses:

- **From an example of the stored specification** (`spec/openapi-v20260901.json`), cut to the scenario and with
  masked or personal values replaced: the store, products (create, get, update, list), variants (get, create,
  update), inventory levels (get, set, adjust), locations, orders (the one example of `get-orders`), customers
  (get, list, create, update, delete), webhooks (subscribe, list, unsubscribe), the fulfillment that "create a
  fulfillment" returns.
- **Written by hand from the response schema**, because the specification has no example: the order of
  `cancel-order`; the list of `query-all-fulfillments-for-an-order` (its first entry is the fulfillment inside the
  `get-orders` example); the fulfillment of `update-tracking-number`.
- **Written by hand without a schema**: every "not found" answer (HTTP 404 with `{"errors": "…"}` for a product
  and a customer; `{"orders": []}` for an order); the `page_info` values of the `link` headers.

### 6.4 The full build

`./gradlew clean build integrationTest --rerun-tasks` on the last commit of the code: **BUILD SUCCESSFUL in 1m
58s**, 95 tasks executed, no failed test. It ran twice in this Task (once before the example test was added),
both times successfully. Counts from the result files:

| Module, task | Before (`275b3bb`) | After | Skipped | Failed |
| - | - | - | - | - |
| `core` `test` | 256 | 256 | 2 | 0 |
| `shopify` `test` / `integrationTest` | 172 / 125 | 172 / 125 | 0 | 0 |
| `shopline-asia` `test` | 62 | 62 | 0 | 0 |
| `cafe24` `test` | 57 | 57 | 0 | 0 |
| `build-logic` `test` | 38 | 38 | 0 | 0 |
| `openapi-client-test` `test` | 8 | 8 | 0 | 0 |
| `shopline-global` `test` | 80 | **139** | 2 | 0 |
| `spring-boot-starter` `test` | 18 | **21** | 0 | 0 |

- `shopline-global` +59: 39 contract scenarios (37 run, 2 skipped as in 6.1; the three of
  `WebhookReceiveContract` were already counted in phase A), `ShoplineGlobalAdapterTest` 11,
  `ShoplineGlobalStatusesTest` 3, `GeneratedStorefrontValidationTest` 2, `ShoplineGlobalStorefrontTest` 4.
- `spring-boot-starter` +3: `ShoplineGlobalAutoConfigurationTest`. No other file of the starter was touched.
- No phase A test was changed. The module now has 4,135 class files and a jar of 5.39 MB (4.44 MB before the
  Storefront client); `generateGraphQlStorefront` took 0.3 s.

## 7. Deviations from the design and the guide

| # | Design or guide says | Built | Why |
| - | - | - | - |
| 1 | Adapter classes package-private in the module's root package (guide 4.4, rule 8) | Package `shoplineglobal.adapter` as design 9.2 names it; `ShoplineGlobalAdapter` is public with a public constructor ("made by `ShoplineGlobal.adapter()`"), the other 16 classes are package-private | The two texts cannot both hold: a class in `adapter/` that the entry class constructs must be public. The root package keeps only the entry and the app |
| 2 | Variant `price` = `price` (5.4) | `Money(price, the store's currency)`; the store is read once per store (section 3) | The platform sends no currency with a product price. The guide (4.4) names the shop currency as the per-store state an adapter keeps; the design says it only for Cafe24 |
| 3 | `VARIANT_LIST`, `VARIANT_GET` by the variant operations (report 31, 10.2) | Read from the product | Only the product has the option names the unified variant needs (section 3) |
| 4 | Extensions: `ShoplineGlobalProduct`, `ShoplineGlobalOrder`, `ShoplineGlobalCustomer` (5.4, 5.6, 5.8) | Also `ShoplineGlobalVariant` and `ShoplineGlobalFulfillment`; `rawStatus` on the product | The variant extension carries `inventory_item_id` (needed to drop to the native inventory calls) and the stock tracking switch; the fulfillment one carries the raw status, as rule 5 of the guide asks (a cancelled shipment reads as `UNKNOWN`) |
| 5 | `ShoplineGlobalOrder`: `orderNote`, `buyerNote`, `marketRegionCountryCode`, `poNumber`, `companyLocationId`, raw statuses (5.6) | `note`, `buyerNote`, `poNumber`, `companyId`, `companyLocationId`, three raw statuses | The file's field is `note`; the order of `get-orders` has no market region; `company` is `{id, location_id, tax_registration_id}` |
| 6 | Order `total` = `total_price`, `shippingTotal` = `total_shipping_price` (5.6) | `current_total_price`; `total_shipping_price_set.shop_money` | Neither assumed field exists (report 31) |
| 7 | Order line `total`: "?" (5.6) | Unit price × quantity − `discount_allocations[].amount`, all from the same response | No total field on a line. `null` when the price or the quantity is missing |
| 8 | Order `status` = `status` (5.6) | Also: an order without `status` that has `cancelled_at` is `CANCELLED` | The order that `cancel-order` returns has no `status` field in its schema |
| 9 | `ORDER_LIST`: Y (5.10) | Y² : `CLOSED` cannot be filtered. Without a status filter the request says `status=any` | The filter has `open`, `cancelled`, `any`; the default of the platform is not documented |
| 10 | `customers().update` changes what is set (5.8) | `defaultAddress` on update is refused | The update body takes `addresses[]` without saying whether it replaces or adds; an attempt could add an address per call. The native `customerAddress()` operations are explicit |
| 11 | `fullName` = first and last name joined (5.8) | On write, `fullName` alone is refused; next to the two names it is not sent | No field for the whole name, and a common field is never dropped silently |
| 12 | Tracking = `tracking_number`, `tracking_company`, `tracking_url` (5.7) | Sent as `tracking_info_list` with one entry; read from the list first, then from the single fields | The single request fields are deprecated since `v20250601` |
| 13 | Product `options` with their values (5.4) | Only the option names are sent; the values are the ones the variants use | The create body's option has `name`, `values_images`, `values_colors` and no `values` |
| 14 | `LOCATION_LIST` is a reading `POST` (report 34, section 5) | `GET /locations/list.json` (`location().getLocations`) | Both exist on that path; the `GET` is replay-safe by itself, so no operation was marked and `ShoplineGlobalRules` is unchanged |
| 15 | One subclass per contract class (guide 4.3) | Eleven static nested classes of `ShoplineGlobalContractTest`, one per contract class | Eleven files of ten identical lines otherwise; JUnit and Gradle report each as its own class |
| 16 | Storefront: "`ShopifyGraphQl` is the model" (guide 3.1) | `ShoplineGlobalStorefront` (`execute`, `paginate`, `raw`) does not turn user errors into an exception | The schema has no interface for them (section 8) |
| 17 | Starter: "the entry class as a bean on a shared `CommerceRuntime`" (guide 4.5) | The beans exist only when `commerce.shopline-global.app-key` is set, and need a `CommerceRuntime` bean, which this Task does not define | Section 10 |

Not a deviation, but said because the Task asks: **no operation is emulated by several writes.**

## 8. The Storefront client (`SG-GEN` step 2)

- `shopline-global/build.gradle` applies `commerce.graphql-client` with `scalars = [Decimal, Double →
  BigDecimal]`, no `userErrorInterface` and no idempotency option. `generateGraphQlStorefront`: 317 types, 61
  queries, 52 mutations in 319 files; the four runtime classes come from the core.
- `ShoplineGlobal.storefront(store, storefrontAccessToken)` → `ShoplineGlobalStorefront`: `POST
  /storefront/graph/v20260901/graphql.json` with `Authorization: Bearer <Storefront token>` (the page
  "Storefront API overview"), its own pipeline without throttle and without the token store. Errors are decoded
  by `ShoplineGlobalErrorDecoder.graphQl`, as for Admin GraphQL.
- **The documents validate against the stored schema**: 113 operations and 215 selection classes (239 objects, 1
  interface, 3 unions, less the two root types and 13 plain connections with their edges).
- What the stored file lacks is in `spec/PROVENANCE.md`: no `directives` key and 23 type references without a
  `kind` (both repaired in memory by the validation test only; the generator reads a reference by its name), no
  error interface, no idempotency.
- A refused mutation is **not** an exception: `CartUserError`, `CheckoutUserError`, `CustomerUserError` and five
  more are unrelated object types, so the plugin cannot select them by an interface. The caller selects
  `userErrors` (or `customerUserErrors`) and reads the payload.

## 9. The settled "?" cells of design section 5, SHOPLINE global column

For the coordinator to merge into `20-design-multi-commerce.md`. "File" is `spec/openapi-v20260901.json`; the
status values are the "valid values" of its field descriptions (it declares no enum).

| Table | Row | Cell as it should read |
| - | - | - |
| 5.4 product | `descriptionHtml` | `body_html` |
| 5.4 product | `status` | `status`: `active`→ACTIVE, `draft`→DRAFT, `archived`→ARCHIVED |
| 5.4 product | `tags` | `tags` (one text on read, split at commas; an array on write) |
| 5.4 product | `options` | `options[]` (up to 5): names with `values` on read; names only on write, the values come from the variants |
| 5.4 product | `images` | `media[]` with `content_type = IMAGE` (`src`, `alt`); written as `media[]` with `original_source`. `images[]` is deprecated since `v20260301` |
| 5.4 variant | `price`, `compareAtPrice` | `price`, `compare_at_price`: texts without a currency; the currency is the store's (`GET /merchants/shop.json`, once per store) |
| 5.4 variant | `optionValues` | `option1`…`option5` with the product's option names; a variant is therefore read from its product |
| 5.4 variant | `inventoryQuantity` | `inventory_quantity` (read only) |
| 5.4 extensions | `ShoplineGlobalProduct` | `subtitle`, `spu`, `productCategory`, `standardCategoryId` (update only); read only: `path`, `rawStatus` |
| 5.4 extensions | `ShoplineGlobalVariant` (new) | `inventoryTracker`, `inventoryPolicy`; read only: `inventoryItemId` |
| 5.5 | `tracked` | `inventory_tracker` of the variant |
| 5.5 | `set` | `POST inventory_levels/set.json` (`inventory_item_id`, `location_id`, `available`) |
| 5.5 | `adjust` | `POST inventory_levels/adjust.json` (`available_adjustment`) |
| 5.5 | `locations` | `GET locations/list.json` |
| 5.6 order | `number` | `name` |
| 5.6 order | `status` | `status`: `open`→OPEN, `cancelled` or `canceled`→CANCELLED; CLOSED is never returned. The order of `cancel-order` has no `status`: `cancelled_at` set→CANCELLED |
| 5.6 order | `paymentStatus` | `financial_status`: `unpaid`, `pending`→PENDING; `authorized`→AUTHORIZED; `partially_paid`→PARTIALLY_PAID; `paid`→PAID; `partially_refunded`→PARTIALLY_REFUNDED; `refunded`→REFUNDED; VOIDED is never returned |
| 5.6 order | `fulfillmentStatus` | `fulfillment_status`: `fulfilled`→FULFILLED; `partial`→PARTIALLY_FULFILLED; null, empty or the text `null`→UNFULFILLED |
| 5.6 order | `subtotal` | `subtotal_price` |
| 5.6 order | `shippingTotal` | `total_shipping_price_set.shop_money` (there is no `total_shipping_price`) |
| 5.6 order | `taxTotal` | `total_tax` |
| 5.6 order | `total` | `current_total_price` (there is no `total_price`) |
| 5.6 order | `customerId` | `customer.id` |
| 5.6 order | `email` | `email` |
| 5.6 order | `shippingAddress` | `shipping_address` (`name`, else first and last name; `company`, `address1`, `address2`, `city`, `province`, `zip`, `country_code`, `phone`) |
| 5.6 order | `cancelledAt` | `cancelled_at` |
| 5.6 line | `total` | `price` × `quantity` − `discount_allocations[].amount` |
| 5.6 extensions | `ShoplineGlobalOrder` | read only: `note`, `buyerNote`, `poNumber`, `companyId`, `companyLocationId`, `rawStatus`, `financialStatus`, `fulfillmentStatus` |
| 5.6 | `OrderQuery` filters | `created_at_min`, `created_at_max`, `updated_at_min`, `updated_at_max` (ISO 8601, UTC); `status`: OPEN→`open`, CANCELLED→`cancelled`, none→`any`, CLOSED→unsupported |
| 5.6 | `get` | `GET orders.json?ids=&status=any` (no operation reads one order) |
| 5.7 | tracking | read: `tracking_info_list[0]`, else `tracking_number`, `tracking_company`, `tracking_url`; written as `tracking_info_list` |
| 5.7 | `create` | `POST orders/{id}/fulfillments.json`; without lines no `line_items` are sent |
| 5.7 | fulfillment status | `status`: `success`→FULFILLED, `cancelled`→UNKNOWN (raw in `ShoplineGlobalFulfillment`) |
| 5.8 | `fullName` | first and last name joined on read; on write only the two names |
| 5.8 extensions | `ShoplineGlobalCustomer` | `note`, `tags`, `acceptsMarketing`; read only: `state`, `ordersCount`, `totalSpent`, `currency` |
| 5.9 | `ORDER_UPDATED` | `orders/updated` (`orders/update` also read) |
| 5.9 | `PRODUCT_…`, `CUSTOMER_…`, `INVENTORY_UPDATED` | as the design has them, without "?" |
| 5.9 | `APP_UNINSTALLED` | `apps/installed_uninstalled` with `operate = UNINSTALL` |
| 5.10 | `ORDER_LIST` | Y² (`CLOSED` cannot be filtered) |
| 5.10 | `ORDER_CANCEL`, `FULFILLMENT_UPDATE_TRACKING` | Y |
| paging | page size | products 50, orders 100, customers 250 ("value range" of `limit`) |

## 10. What the SHOPLINE global auto-configuration needs from the common starter Task

1. **A `CommerceRuntime` bean.** `ShoplineGlobalAutoConfiguration` takes it as a parameter and defines none. With
   `commerce.shopline-global.app-key` set and no such bean the context fails with Spring's "no qualifying bean of
   type `CommerceRuntime`". The common auto-configuration should be ordered before the four platform ones
   (`@AutoConfiguration(before = …)` there, or `after` here once its class name exists).
2. **A `Commerce` bean made of all `CommerceAdapter` beans** (`Commerce.of(adapters)`). This Task contributes the
   bean `shoplineGlobalCommerceAdapter`.
3. **The webhook endpoint for `shopline-global`**: give the bytes as they arrived, the headers (`X-Shopline-Topic`,
   `X-Shopline-Hmac-Sha256`, `X-Shopline-Shop-Domain`, `X-Shopline-Webhook-Id`) and the query to
   `ShoplineGlobal.webhookVerifier()`, taken from the `ShoplineGlobal` bean: the verifier is deliberately not a bean
   of its own, because `WebhookVerifier` does not name its platform and four of them would be ambiguous. SHOPLINE
   global has no handshake: `store()` is never null and `replyBody()` is always empty.
4. **The activation condition.** This Task uses `@ConditionalOnProperty(prefix = "commerce.shopline-global", name =
   "app-key")`. If the common Task writes one condition class for the four prefixes (design 9.2, `ST`), it replaces
   that annotation.
5. Nothing about tokens: an application saves a store's token through `shoplineGlobal.auth().complete(..)` into the
   runtime's `TokenStore`; the starter has nothing to add for SHOPLINE global.

Properties: `commerce.shopline-global.app-key`, `.app-secret`, `.scopes` (a list), `.redirect-uri`.

## 11. Confirm with a live store

The items of report `31`, section 9, stand. New with the adapter; each is one constant, method or class:

| # | Taken from the specification or assumed | Where it lives |
| - | - | - |
| 1 | **`get-orders` documents "`fulfillment_status` default value: `unshipped`"** and "`hidden_order` default `false`". If the defaults are real, `orders().list` without a filter and `orders().get` by ID return only unshipped, unarchived orders. Neither parameter has a documented value for "all". The adapter sends neither | `ShoplineGlobalOrders.get`, `list` |
| 2 | `status=any` lists every order, and is accepted together with `ids` | `ShoplineGlobalOrders.ANY_STATUS` |
| 3 | A missing product and a missing customer answer HTTP 404; a missing order is an empty list; `get-a-customer` may answer `{"customer": {}}` | `ShoplineGlobalContext.emptyWhenMissing`, `ShoplineGlobalCustomers.get`, `ShoplineGlobalOrders.get` |
| 4 | The status values of sections 9 (5.4, 5.6, 5.7): `cancelled` against `canceled`, the text `"null"`, a fulfillment's `success` | `ShoplineGlobalStatuses` |
| 5 | `current_total_price` is the order's total after edits and refunds; `subtotal_price`, `total_tax` and the price sets are in the store's currency, which is the order's `currency` | `ShoplineGlobalOrderMapper.order` |
| 6 | A line's `discount_allocations[].amount` is the discount of the whole line, not per unit | `ShoplineGlobalOrderMapper.lineTotal` |
| 7 | The order of `cancel-order` has no `status`; whether it is already cancelled when the call returns | `ShoplineGlobalOrderMapper.order`, `ShoplineGlobalOrders.cancel` |
| 8 | Times: ISO 8601 with an offset everywhere but the one example with milliseconds; a filter time in UTC with `Z` is accepted | `ShoplineGlobalValues.instant`, `parameter` |
| 9 | Product `tags` on read are joined with commas (the product example shows `"tag1 tag2"` for the one tag `"tag1, tag2"`) | `ShoplineGlobalProductMapper.tags` |
| 10 | `GET /products/{id}.json` returns all variants of the product, however many | `ShoplineGlobalVariants.list`, `get` |
| 11 | The largest `limit`: products 50, orders 100, customers 250; a list without `limit` uses the platform's default (50, 20, 50) | `ShoplineGlobalPagingLimits` |
| 12 | Product creation needs no field the adapter does not send; a product without variants gets a default variant; the status default is `draft` | `ShoplineGlobalProducts.create` |
| 13 | A variant is created with `option1`… alone (the product's option gains the value); `PUT /products/variants/{id}.json` with a partial body leaves the other fields | `ShoplineGlobalVariants.body`, `update` |
| 14 | `inventory_levels/set` and `adjust` work for a variant whatever `inventory_tracker` says; `available` fits an `int` | `ShoplineGlobalInventory` |
| 15 | A fulfillment without `line_items` ships what is left of the order; `line_items[].id` is a number that equals the order line's `id` | `ShoplineGlobalFulfillments.create`, `lineId` |
| 16 | `tracking_info_list` with one entry on create and on update; the response repeats it; the update replaces the tracking | `ShoplineGlobalFulfillments.tracking`, `fulfillment` |
| 17 | `cancel-order`: `cancel_reason` is free text; `email` notifies the customer; the refund follows the payment channel's default | `ShoplineGlobalOrders.cancel` |
| 18 | Customer update with a partial body leaves the other fields; `tags` is one text; a second customer with the same e-mail is refused (HTTP 200 with `{"errors": …}` in the example: **the decoder does not see that as a failure**, see section 12) | `ShoplineGlobalCustomers` |
| 19 | The webhook subscription `id` fits an `int`; `DELETE /{id}/webhooks.json` | `ShoplineGlobalWebhooks.unsubscribe` |
| 20 | The store's `currency` is ISO 4217, `iana_timezone` a zone ID, `language` the default locale | `ShoplineGlobalCommerceClient.storeInfo`, `ShoplineGlobalAdapter.currency` |
| 21 | Storefront: `Authorization: Bearer` with the Storefront token; the path; `Decimal` and `Double` are JSON numbers or numeric texts | `ShoplineGlobal.storefront`, `build.gradle` (`scalars`) |

## 12. Open questions for the owner

1. **Orders that are shipped or archived (live item 1).** If the documented defaults are real, the unified order
   list silently leaves out shipped and archived orders, and `get` does not find them. The fix would be up to
   three or four requests per read (one per `fulfillment_status` value, and again for `hidden_order=true`), which
   I did not build on a guess. This is the first thing to check on a real store, and it decides whether
   `ORDER_GET` and `ORDER_LIST` are right at all.
2. **Is an archived order the unified `CLOSED`?** SHOPLINE has "order archive" (`hidden_order`, `PUT
   /orders/{id}/hide_mark.json`) and no closed state. Reading `hidden_order = true` as `CLOSED` and filtering
   `CLOSED` with `hidden_order=true` would make `ORDER_LIST` unrestricted. Not built: the design maps only
   `open` and `canceled`.
3. **An error in an HTTP 200 body.** The example "The email has already been registered" of `create-a-customer`
   is `{"errors": "…"}` under status 200. `ShoplineGlobalErrorDecoder.rest` (phase A) decodes by status, so such an
   answer would reach the adapter as a customer without fields. Whether the platform really answers 200 there
   needs a store; if it does, the REST decoder should treat a body that is exactly `{"errors": text}` as a
   failure. Not changed now: it is a rule for all 446 operations.
4. **The currency read** (deviation 2): accept one hidden read per store, or give the currency in configuration
   (`ShoplineGlobalApp` or per store)? With many stores the read is one request each per application start.
5. **The public adapter class** (deviation 1): keep `adapter/` with one public class, or move the seventeen classes
   into the root package as the guide says?
6. **The line total** (deviation 7): computed, or `null` because the platform has no such field?
7. **Inventory costs two requests per call.** A map from variant to inventory item in the adapter would halve it,
   at the price of state that a deleted variant leaves behind. Not built.
8. **Storefront user errors** are not exceptions (section 8). A list of payload field names in the plugin
   (instead of an interface) would make them one; that is a change of `build-logic`.
9. `customers().update` with a default address (deviation 10), and `fullName` alone (deviation 11): refuse, as
   built, or split a full name at the last space?
