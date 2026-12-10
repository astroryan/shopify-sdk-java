# 43 — SHOPLINE Asia: the adapter to the unified API (Task `SA-AD`)

Written on 2026-12-09 on branch `astroryan/mc-shopline-asia`, on top of `275b3bb`. Phase B for SHOPLINE Asia
(`*.shoplineapp.com`): the implementation of the unified API on the generated Open API client of report
`32-shopline-asia-native.md`, with its extension classes, its capability table, its registration and the
starter's auto-configuration.

**Nothing here was checked against a real store.** Every HTTP test uses MockWebServer; the fixtures are in the
shape of the documentation's examples, and section 8 lists what a store must confirm.

## 1. What was built

| Part | Where |
| - | - |
| The adapter and the unified client | `shopline-asia/src/main/java/…/shoplineasia/`: `ShoplineAsiaAdapter`, `ShoplineAsiaCommerceClient`, seven `ShoplineAsia…Operations`, `ShoplineAsiaProductMapper`, `ShoplineAsiaOrderMapper`, `ShoplineAsiaStatuses`, `ShoplineAsiaMoney`, `ShoplineAsiaStoreFacts`, `ShoplineAsiaSupport`; all package-private |
| Registration | `ShoplineAsia.adapter()` (one adapter per entry class); `META-INF/services/…extension.ExtensionTypes` |
| Extension classes | `…shoplineasia.ext`: seven public records (section 5) |
| Starter | `spring-boot-starter/…/starter/shoplineasia/`: `ShoplineAsiaAutoConfiguration`, `ShoplineAsiaProperties` |
| Tests | `…shoplineasia/contract/` (backend and the eleven contract classes), `ShoplineAsiaAdapterTest` (24), 34 fixture scenarios under `src/test/resources/contract/`, `ShoplineAsiaAutoConfigurationTest` (3) |

Not changed: `core/**`, `build-logic/**`, the other platform modules, the shared files, the committed
specification and its rules. One method was added to the phase A runtime: `ShoplineAsiaWebhookVerifier.unifiedTopic(String)`,
so that the topic table exists once; and `ShoplineAsiaPaging.page` now fails on a list that ignores
`previous_id` (section 3).

## 2. The capability table

`ShoplineAsiaCommerceClient.CAPABILITIES`. **No operation is unsupported.** Y = supported; Y² = supported with
the limit named, which `capabilities().describe(..).note()` returns; a call that runs into the limit is refused
before anything is sent, with the exception named.

| Capability | | The limit, and what a call beyond it gets |
| - | - | - |
| `PRODUCT_GET`, `_LIST`, `_UPDATE`, `_DELETE` | Y | |
| `PRODUCT_CREATE` | Y² | A product is created without variations: one variant, without option values, whose price is required. `options`, several variants or option values: `UnsupportedCapabilityException`. No variant or no price: `ValidationException` |
| `VARIANT_LIST`, `VARIANT_GET` | Y² | Read from the product (the platform has no request for a variation). A product without variations shows itself as its one variant |
| `VARIANT_CREATE` | Y² | One to three option values; an option is `color`, `size` or custom |
| `VARIANT_UPDATE` | Y² | A barcode and the option values cannot be written (`ValidationException`). For a product without variations, prices and SKU are two different requests of the platform: an update that sets both is refused |
| `VARIANT_DELETE` | Y | The variant of a product without variations cannot be deleted (`ValidationException`) |
| `INVENTORY_GET` | Y² | One level without a location: the total of all warehouses |
| `INVENTORY_SET`, `INVENTORY_ADJUST` | Y² | The total quantity; a `locationId` is a `ValidationException`. Per warehouse: native `updateProductStocks` |
| `LOCATION_LIST` | Y | The warehouses |
| `ORDER_GET`, `ORDER_LIST` | Y | All five filters are applied by the platform |
| `ORDER_CANCEL` | Y² | The payment is refunded and the items return to inventory; `restock = false` is a `ValidationException` |
| `FULFILLMENT_LIST` | Y² | An order has one delivery: at most one fulfillment, with the order's ID |
| `FULFILLMENT_CREATE` | Y² | The whole order only: `lines` is an `UnsupportedCapabilityException`. With tracking data it is two requests |
| `FULFILLMENT_UPDATE_TRACKING` | Y² | Sends the customer no notification: `notifyCustomer = true` is a `ValidationException` |
| `CUSTOMER_GET`, `_LIST`, `_DELETE` | Y | |
| `CUSTOMER_CREATE` | Y² | One name field; the platform sends its welcome message |
| `CUSTOMER_UPDATE` | Y² | A phone needs `ShoplineAsiaCustomer.phoneCountryCode`; `defaultAddress` is refused (both `ValidationException`) |
| `WEBHOOK_LIST` | Y² | At most 49 webhooks; one subscription per topic of a webhook |
| `WEBHOOK_SUBSCRIBE` | Y² | The address must already answer the platform's verification request. `ORDER_FULFILLED`, `INVENTORY_UPDATED`, `APP_UNINSTALLED`: `UnsupportedCapabilityException` |
| `WEBHOOK_UNSUBSCRIBE` | Y | Deletes the webhook with all its topics |
| `STORE_GET` | Y² | The platform has no time zone: the zone of the store's country, or UTC |

No capability requires an extension, so `describe(..).requiredExtension()` is empty for all 29.

## 3. Each unified operation and its native calls

"+L" marks an operation that reads or writes text and therefore needs the store's default language: **one
`GET /merchants/{id}` for the first such operation of a store, none after it** (section 4.1).

| Operation | Native call or calls | Requests |
| - | - | - |
| `products().get` | `getProduct` | 1 +L |
| `products().list` | `getProducts` with `previous_id`, `per_page` | 1 per page +L |
| `products().create` | `createProduct` | 1 +L |
| `products().update` | `updateProduct` | 1 +L |
| `products().delete` | `deleteProduct` | 1 |
| `variants().list`, `get` | `getProduct` | 1 +L |
| `variants().create` | `createProductVariation` (answers with the product) | 1 +L |
| `variants().update`, a variation | `updateProductVariation`, then `getProduct` for the option values | **2** +L |
| `variants().update`, a product without variations | `updateProduct` (SKU, GTIN, MPN, preorder limit) **or** `updateProductPrice` (prices) | 1 +L |
| `variants().delete` | `deleteProductVariation` | 1 |
| `inventory().get` | `getProduct` | 1 |
| `inventory().set` | `updateProductQuantity` or `updateProductVariationQuantity`, `replace: true` | 1 |
| `inventory().adjust` | the same, `replace: false` | 1 |
| `inventory().locations` | `getWarehouses` with `previous_id`, `per_page=50` | 1 per 50 warehouses |
| `orders().get` | `getOrder` | 1 +L |
| `orders().list` | `getOrders`; with a status `searchOrders` (`statuses[]`); both with `previous_id` | 1 per page +L |
| `orders().cancel` | `cancelOrder`, then `getOrder` (the answer to the cancellation is not the order) | **2** +L |
| `fulfillments().list` | `getOrder` | 1 +L |
| `fulfillments().create` without tracking data | `updateOrderDeliveryStatus` (`shipped`) | 1 |
| `fulfillments().create` with tracking data | `updateOrder` (tracking), then `updateOrderDeliveryStatus` | **2 writes** +L |
| `fulfillments().updateTracking` | `updateOrder` | 1 +L |
| `customers().get`, `list`, `create`, `update`, `delete` | `getCustomer`, `getCustomers` (`previous_id`), `createCustomer`, `updateCustomer`, `deleteCustomer` | 1 each, 1 per page |
| `webhooks().list` | `getWebhooks` with `per_page=50` | 1 |
| `webhooks().subscribe`, `unsubscribe` | `createWebhook` (one topic), `deleteWebhook` | 1 |
| `storeInfo().get` | `getMerchant` | 1 |

The `page` parameter is sent nowhere. `per_page` is 24 when the query names no page size and at most 50. A
list ends on a page shorter than `per_page`; a page that ends at the row of its own cursor fails the call with
kind `UNSUPPORTED`, because that is what a list that ignores `previous_id` answers (open question 6).

**The one sequence of writes that can stop halfway** is `fulfillments().create` with tracking data. The status
request takes no tracking data, and the contract asks for the tracking number on the created fulfillment. The
tracking data is written first: when the second request fails, the order has a tracking number and is not
marked as shipped, and calling `create` again repeats both. Nothing is compensated. The design's mapping left
both cells as "?"; this is how they are settled (section 4). The two other two-request operations are a write
followed by a read; when the read fails the write is done all the same, and the Javadoc says so.

### 3.1 How the adapter learns the default language

Text is a translation object on this platform; the owner's decision is one string in the store's default
language in the unified model and all languages in the extension. The language is `default_language_code` of
Get Merchant, where the merchant ID is the store ID.

- `ShoplineAsiaAdapter` keeps, per `StoreRef`, the answer (`ShoplineAsiaStoreFacts`: the language and the
  currency). `ShoplineAsia.adapter()` returns one adapter for the life of the entry class, so the answer
  outlives the clients, which `Commerce.client(store)` makes anew for each use.
- The first operation of a store that needs it sends the request before its own; concurrent first operations
  share it. A failed request is not kept: the next operation asks again.
- Customers, inventory, locations, webhooks, deletes and shipping without tracking data need no text and send
  no such request.
- A merchant who changes the default language is read correctly after the application restarts. No request
  invalidates the kept answer.
- A translation object holds the ten languages the reference lists (`en`, `zh-hant`, `zh-cn`, `vi`, `ms`, `ja`,
  `th`, `id`, `de`, `fr`; read from the generated class). A store whose default language is none of them reads
  `null` for the unified text and gets a `ValidationException` when it writes one; the extension's maps are
  refused for any other key before anything is sent.
- The currency of the same answer is used to refuse an amount in another currency: a write takes a plain number.

## 4. The settled cells of design section 5

The column SHOPLINE Asia. "?" cells first, then the cells the committed specification corrects.

| Table, cell | Was | Settled as |
| - | - | - |
| 5.4 Variant `price` | `price_sale` when set, else `price` (the product's when `same_price`) ? | `price_sale` when its `dollars` is above zero, else `price`; with `same_price` both come from the product. An unset sale price is sent as zero (the documentation's payload examples) |
| 5.4 `compareAtPrice` | `price` when `price_sale` is set ? | `price` when `price_sale` is above zero, else `null`. Written the same way: with a `compareAtPrice` the unified price goes to `price_sale` |
| 5.5 `set` | quantity endpoint ? | `PUT /products/{id}/update_quantity` or `…/variations/{id}/update_quantity`, `replace: true` |
| 5.5 `adjust` | ? | The same with `replace: false`; one request |
| 5.7 `create` | delivery status update to `shipped`; whole order only ? | `PATCH /orders/{id}/order_delivery_status` with `status: shipped`, `mail_notify` from `notifyCustomer`; whole order only |
| 5.7 tracking | ? | Written with `PATCH /orders/{id}`: `tracking_number`, `tracking_url`, `delivery_provider_name` (the carrier in the default language). Read from `delivery_data.tracking_number`, `.url`, `.name_translations` |
| 5.8 `email` | `email` ? | `email` |
| 5.8 `phone` | ? | `mobile_phone` when the customer has one, else `phone`, else the last of `phones`. Written as `phone` with `phone_country_code` from the extension |
| 5.8 `fullName` | `name` ? | `name`; `firstName`, `lastName` are `null` |
| 5.8 `createdAt` | `created_at` ? | `created_at`, and `updated_at` |
| 5.9 `INVENTORY_UPDATED` | `product/inventory_update` ? | The topic of the delivery, mapped by the verifier. It cannot be subscribed to with Create Webhook, whose topic list lacks it |
| 5.10 `INVENTORY_ADJUST` | ? | Y² (no location) |
| 5.10 `FULFILLMENT_CREATE` | Y² (whole order only) ? | Y², also: two requests with tracking data |
| 5.10 `FULFILLMENT_UPDATE_TRACKING` | ? | Y² (no notification) |
| 5.10 `CUSTOMER_GET`, `_LIST`, `_DELETE` | Y ? | Y |
| 5.10 `CUSTOMER_CREATE`, `_UPDATE` | Y ? | Y² (section 2) |
| **Asked of this Task:** `CancelOrder.restock` | — | The platform returns the items to inventory on every cancellation and has no parameter for it (the answer's `order_items_stock_tag` reports stock that could not be increased). `true` and unset are accepted and send nothing; `false` is refused before any request |
| **Asked of this Task:** product `tags` on a write | `tags` (array on read, string on write) | Written in the same request as one string joined by commas; a tag with a comma is refused; an empty list is sent as `""` |
| 5.4 `vendor` | — | `brand` (read and written) |
| 5.4 `options` | names from `field_titles` | The values with the same `index` are one option; its name is the `field_titles` entry at that index |
| 5.4 `status` on a write | not stated | `ACTIVE` → `active`, `DRAFT` → `draft`; `ARCHIVED` is refused (a product is removed by deleting it) |
| 5.4 `images` | `medias[]` | `medias[].images.original.url`, `alt_translations` in the default language; written as URLs only |
| 5.5 `locationId` | warehouse ID, optional | Always `null`; a value is refused (deviation 2) |
| 5.5 `locations` | warehouses | `GET /warehouses` by `previous_id` |
| 5.6 `status` | else OPEN | `temp`, `pending`, `confirmed` → OPEN; any other value → UNKNOWN. The status filter uses Search Orders, which does not accept `temp` |
| 5.6 `paymentStatus` | — | Also `partially_refunded` → PARTIALLY_REFUNDED (a value of Search Orders) |
| 5.6 `shippingTotal` | `order_delivery.total` | The same; the reference types it as a translation object, `spec/overrides.json` as an amount (report 32, L14) |
| 5.6 line `variantId` | `item_variation_key` | The same; for a product without variations the `item_id`, which is that product's variant |
| 5.10 `PRODUCT_CREATE` | Y | Y² (deviation 3) |
| 5.10 `INVENTORY_GET`, `INVENTORY_SET` | Y | Y² (no location) |
| 5.10 `ORDER_CANCEL` | Y | Y² (refund and restock are the platform's) |
| 5.10 `WEBHOOK_LIST`, `_SUBSCRIBE` | Y² (handshake) | Y² (section 2); `_UNSUBSCRIBE` Y |
| 5.10 `STORE_GET` | Y | Y² (time zone) |

## 5. The extension classes

Package `io.github.astroryan.commerce.shoplineasia.ext`; records; declared by `ShoplineAsiaExtensionTypes`. A
field with a builder method can be written; the others are read only. **One field is required, in one case.**

| Class | Written and read | Read only |
| - | - | - |
| `ShoplineAsiaProduct` | `titleTranslations`, `descriptionTranslations`, `summaryTranslations` (maps keyed by the platform's language codes), `categoryIds`, `samePrice`, `unlimitedQuantity` | `retailStatus`, `rawStatus`, `syntheticVariant` |
| `ShoplineAsiaVariant` | `memberPrice`, `retailPrice`, `cost`, `priceSale`, `gtin`, `preorderLimit`; `mpn` only for a product without variations | — |
| `ShoplineAsiaInventory` | — | `lockedInventoryCount`, `outOfStockOrderable` (both `null` on the answer to `set` and `adjust`) |
| `ShoplineAsiaOrder` | — | `rawStatus`, `paymentStatus`, `deliveryStatus`, `carrierDeliveryStatus`, `createdBy`, `orderSource`, `refOrderId`, `invoiceNumber`, `parentOrderId`, `district`, `layer1`, `layer2`, `layer3`, `logisticCodes` |
| `ShoplineAsiaOrderLine` | — | `itemType`, `titleTranslations` |
| `ShoplineAsiaFulfillment` | — | `deliveryStatus`, `carrierDeliveryStatus`, `deliveryOptionId`, `deliveryPlatform` |
| `ShoplineAsiaCustomer` | **`phoneCountryCode` (required on an update that sets `phone`)**, `tags`, `memo`, `member` | `mobilePhoneVerified`, `membershipTierId`, `creditBalance`, `memberPointBalance`, `blacklisted`, `localeCode`, `refUserId` |

Every extension is filled from the response that carries the entity; none causes a request. `priceSale`
cannot be combined with a unified `compareAtPrice`, which already sets the sale price.

## 6. A caller's example

```java
CommerceRuntime runtime = CommerceRuntime.builder().build();
ShoplineAsia shoplineAsia = ShoplineAsia.create(ShoplineAsiaApp.builder("my-handle").build(), runtime);
Commerce commerce = Commerce.of(shoplineAsia.adapter());

StoreRef store = StoreRef.of(Platform.SHOPLINE_ASIA, "5e840cae77cb07003243f7c7");   // the merchant ID
runtime.tokenStore().save(store, StoreToken.nonExpiring(staffToken)).block();
CommerceClient client = commerce.client(store);

// Create a product with the extension. The title is in the store's default language; the map adds others.
Product shirt = client.products().create(CreateProduct.builder()
        .title("亞麻襯衫")
        .descriptionHtml("<p>水洗亞麻。</p>")
        .status(ProductStatus.DRAFT)
        .variant(CreateVariant.builder().sku("LS-01").price(Money.of("1290", "TWD")).build())
        .extension(ShoplineAsiaProduct.builder()
                .titleTranslations(Map.of("en", "Linen shirt"))
                .unlimitedQuantity(false)
                .build())
        .build()).block();
// Its one variant is the product itself; variations are added one by one.
Variant red = client.variants().create(shirt.id(), CreateVariant.builder()
        .sku("LS-01-R").price(Money.of("1290", "TWD"))
        .optionValues(List.of(new OptionValue("Color", "紅")))
        .build()).block();

// List orders page by page
OrderQuery query = OrderQuery.builder().createdAfter(since).pageSize(50).build();
Page<Order> page = client.orders().list(query).block();
while (page != null) {
    page.items().forEach(order -> handle(order));
    page = page.hasNext() ? client.orders().list(query.withCursor(page.nextCursor())).block() : null;
}
// or as one stream: client.orders().listAll(query)

// Read the extension from a response
order.extension(ShoplineAsiaOrder.class)
     .map(ShoplineAsiaOrder::deliveryStatus)                    // "shipped", "arrived", ...
     .ifPresent(status -> log.info("delivery is {}", status));

// Drop to a native call from a unified object: its store() and id() are the platform's own
ShoplineAsiaOpenApi api = commerce.client(order.store()).unwrap(ShoplineAsiaOpenApi.class);
api.orders().getOrderTransactions(
        GetOrderTransactionsRequest.builder().orderIds(List.of(order.id())).build()).block();
```

## 7. The contract results

`./gradlew :shopline-asia:test`, mock mode, through `MockContractBackend` (`ShoplineAsiaMockBackend`):

| Contract class | Scenarios | Run | Skipped |
| - | - | - | - |
| `ProductContract` | 5 | 4 | 1 |
| `VariantContract` | 3 | 3 | 0 |
| `InventoryContract` | 4 | 4 | 0 |
| `OrderContract` | 8 | 8 | 0 |
| `FulfillmentContract` | 3 | 2 | 1 |
| `CustomerContract` | 3 | 3 | 0 |
| `WebhookSubscriptionContract` | 1 | 1 | 0 |
| `StoreContract` | 2 | 2 | 0 |
| `PagingContract` | 3 | 3 | 0 |
| `ErrorContract` | 5 | 5 | 0 |
| `CapabilityContract` | 2 | 2 | 0 |
| `WebhookReceiveContract` (phase A, no backend) | 3 | 3 | 0 |
| **Total** | **42** | **40** | **2** |

- **Skipped by the kit's own check, 2**: `aMissingRequiredExtensionFailsBeforeAnyRequest` of `ProductContract`
  (`PRODUCT_CREATE`) and of `FulfillmentContract` (`FULFILLMENT_CREATE`). Neither capability requires an
  extension on this platform, so there is nothing to refuse; the kit's assumption skips them. No annotation of
  this module skips anything.
- **Refused by capability, 0**: the table has no unsupported capability, so no scenario ends in the refusal
  branch and `everyUnsupportedOperationIsRefusedBeforeAnyRequest` finds nothing to refuse. The table of section
  2 is what the tests show: every operation the scenarios call is answered from the platform's fixture, none
  by a refusal. The limits of the Y² rows are tested in `ShoplineAsiaAdapterTest`
  (`invalidRequestsSendNothing`, 18 cases; `restrictedCasesSendNothing`, 3 cases; both assert that no request
  was sent).
- **Fixtures**: 34 scenarios, 107 request and response pairs. Every `source.txt` names the reference page of
  each response. Taken from the documentation's examples: the product (the payload examples of `product/create`
  and `product/remove`, which are a product without variations in HKD and one with variations in TWD), the
  error bodies, the answers of the deletes, the quantity and delivery status answers, the stock tag of a
  cancellation. **Written by hand, from the schema's fields and their example values, because the reference has
  no example of the whole object**: the order, the customer, the merchant, the webhook list. Written by hand
  without a source: that a deleted product or customer answers 404, that Update Product answers 404 for a
  missing product (its page documents 200, 400 and 500), that a deleted webhook stays listed as `removed`.
- **The two tests the row `SA-AD` names** are in `ShoplineAsiaAdapterTest`: a product without variations
  (`aProductWithoutVariationsIsItsOwnVariant`, `anAbsentVariationsFieldIsNoVariations`,
  `thePricesOfAProductWithoutVariations`) and a zero-decimal currency (`anAmountIsReadFromDollars`: TWD
  `cents 1000, dollars 1000` → 1000, HKD `cents 1000, dollars 10` → 10; `theAmountsOfAnOrderAreDollars`). The
  contract store itself is a TWD store, so every contract scenario with an amount runs on the zero-decimal form.

### 7.1 The full build

`./gradlew clean build integrationTest --rerun-tasks` at `f284805`: **BUILD SUCCESSFUL in 1m 47s**, 94 tasks
executed, no failed test. It ran twice in this Task (once before the paging guard of section 3, once after);
both passed. Counts from the result files:

| Module, task | Before (`275b3bb`, report 34) | After | Skipped | Failed |
| - | - | - | - | - |
| `core` `test` | 256 | 256 | 2 | 0 |
| `shopify` `test` / `integrationTest` | 172 / 125 | 172 / 125 | 0 | 0 |
| `shopline-global` `test` | 80 | 80 | 0 | 0 |
| `cafe24` `test` | 57 | 57 | 0 | 0 |
| `build-logic` `test` | 38 | 38 | 0 | 0 |
| `openapi-client-test` `test` | 8 | 8 | 0 | 0 |
| `spring-boot-starter` `test` | 18 | **21** | 0 | 0 |
| `shopline-asia` `test` | 62 | **125** | 2 | 0 |

- `shopline-asia` +63: the 39 scenarios of the eleven contract classes with a backend, and 24 of
  `ShoplineAsiaAdapterTest`. The 2 skipped are the two of section 7. No phase A test was changed.
- `spring-boot-starter` +3: `ShoplineAsiaAutoConfigurationTest`, in this Task's package; the 18 others are
  untouched (deviation 15).

## 8. Deviations from the design

| # | Design or guide | Done instead | Reason |
| - | - | - | - |
| 1 | Row `SA-AD` owns `…/shoplineasia/adapter/**` | The adapter classes are in the module's root package, package-private | Guide 27, section 4.4 and rule 8: the entry class builds the adapter, and adapter and mapper classes are package-private. In a package of their own they would have to be public. The extensions are in `ext`, as the row says |
| 2 | 5.5: `locationId` is a warehouse ID, optional; per warehouse through `/products/{id}/stocks` | The unified quantity is the total; a `locationId` is refused; per warehouse stays native | The two stocks operations cannot be bound to their generated types safely: Get Product Stocks returns `variations` in its example and not in its schema, and Update Stock types `stocks` and `variations` as single objects where the example of the read shows arrays. A wrong guess fails the call after the write was made. Needs a store, then an override |
| 3 | 5.10: `PRODUCT_CREATE` Y; 5.4: variants of the request | A product is created with one variant and no option values; more is refused as unsupported; variations are added with `variants().create` | Create Product documents `variations` only as the response model (amounts as money objects, `fields_translations`), with no request example. `createProductVariation` documents its request. Refusing is the only form that is one request and not a guess |
| 4 | 5.4: `vendor` — | `brand` | The specification has `brand` on the product and on both write bodies |
| 5 | 5.6: status "else OPEN"; fulfillment status "the others → FULFILLED" | Known open values → OPEN, unknown values → UNKNOWN. On the order: as designed. On the one fulfillment: `returning`, `returned` → UNKNOWN | Guide 4.6 rule 5: an unknown value reads as UNKNOWN. `FulfillmentStatus` reserves UNKNOWN on a single fulfillment for "any other state" |
| 6 | 5.4: `retailStatus` read and write | Read only | Neither Create Product nor Update Product takes it (the platform has a bulk operation for it) |
| 7 | 5.6: `ShoplineAsiaOrder.invoice`, `orderSource` | `invoiceNumber`; the type of the order source | The invoice is an object of twelve fields of the Taiwanese e-invoice; an extension is a flat record. The rest is read through `unwrap` |
| 8 | 5.6, 5.7: no `ShoplineAsiaFulfillment`; `ShoplineAsiaOrderLine(itemType)` | `ShoplineAsiaFulfillment` with the raw delivery statuses; `titleTranslations` on the line | "The platform's raw value is always in the extension" (5.3); the owner's decision 9 puts all languages in the extension |
| 9 | 5.8: `ShoplineAsiaCustomer` (tier, credits, points) | Also `phoneCountryCode`, required on an update with a phone, `tags`, `memo`, `member` and five read-only fields | Update Customer says the calling code must not be blank when a phone is sent |
| 10 | `StoreInfo.timeZone` | The zone of the store's country for ten single-zone countries, else UTC | The Open API has no time zone anywhere; the contract requires one. Open question 1 |
| 11 | 5.9: `WEBHOOK_LIST` Y² (handshake) | At most 49 webhooks, then the call fails with kind `UNSUPPORTED` | Get Webhooks pages by `page` only, and this Task never sends `page`. Showing 50 of more as the whole list would be a wrong answer. Open question 5 |
| 12 | A subscription is one topic | A webhook with several topics is listed as one subscription per topic with one ID; `unsubscribe` deletes the webhook | The platform's webhook is an address with a topic list; `subscribe` makes one per topic, so the difference shows only for webhooks made natively |
| 13 | Guide 4.6 rule 4: the restricted case fails as unsupported | So do `options`, `lines` and the three topics; a field the platform cannot take (`locationId`, `restock = false`, `handle`, `barcode`, `notifyCustomer`) is a `ValidationException` | Design 6.2 names "a common field that the platform cannot take" as a validation error, and the fake adapter of the kit does the same for `locationId` |
| 14 | The task: "Never use the page parameter; `previous_id` paging only" | Products and warehouses page by `previous_id` too | Their pages call `previous_id` "beta, open to some stores only" (report 32, L6); `page` is not removed there. Open question 6 |
| 15 | Starter: counts of other modules unchanged | `spring-boot-starter` has 3 more tests, in this Task's package | A test of the auto-configuration this Task wrote |
| 16 | Report 34: remove `shortenRequestBodyNames` "when you next touch the rules" | Left in place | This Task did not touch the rules or the specification |

## 9. Confirm with a live store

Each fact is isolated in the class named. Report 32, section 9 (L1 to L17) stays as it is.

| # | Taken from documentation, or assumed | Class |
| - | - | - |
| A1 | Money: `dollars` is the amount for every currency; `cents` is not multiplied for TWD. An unset sale price is `dollars: 0`, not null | `ShoplineAsiaMoney` |
| A2 | A product without variations sends `variations: []`; `field_titles` is ordered by the `index` of the variant options; `medias[].images.original.url` is the image; `brand` is what a merchant sees as vendor | `ShoplineAsiaProductMapper` |
| A3 | `previous_id` on Get Products and Get Warehouses works for the store (beta); the default sort (newest first) is stable under it; a page never comes back shorter than asked before the end | `ShoplineAsiaProductOperations.list`, `ShoplineAsiaInventoryOperations.locations` |
| A4 | Create Product: required fields beyond `price` and a title; the default of `unlimited_quantity`; that `images` takes URLs. Update Product: that sending one language leaves the others; that `tags: ""` removes all tags; that a missing product answers 404 | `ShoplineAsiaProductOperations` |
| A5 | A deleted product answers 404 to Get Product, and does not come back with `status: removed`; the same for a deleted customer | `ShoplineAsiaProductOperations.get`, `ShoplineAsiaCustomerOperations.get` |
| A6 | Create Product Variation: the variant option types (`color`, `size`, `custom_1` to `custom_3`; payloads show `custom`); that the answer holds the new variation with the option values of the request; that the first variation of a product leaves the product's own SKU and price alone | `ShoplineAsiaVariantOperations.create` |
| A7 | Update Product Variation and Update Product Price: that `price` alone leaves `price_sale` as it is | `ShoplineAsiaProductMapper.pricesToWrite` |
| A8 | Quantity updates take JSON (report 32, L13); the answer's `quantity` is the new total; which warehouse a total update changes in a store with several | `ShoplineAsiaInventoryOperations` |
| A9 | Order status values a store really returns; whether lists return `temp` orders; the payment status of a cancelled order; which amounts can be null | `ShoplineAsiaStatuses`, `ShoplineAsiaOrderMapper` |
| A10 | Time filters: the form `2026-11-02T03:04:05Z` is accepted; "after" and "before" include the time itself; Search Orders accepts `statuses[]` together with the time filters and `previous_id` | `ShoplineAsiaOrderOperations` |
| A11 | Cancel Order: `cancelled_reason` with a `message` and no `key`; the items return to inventory; the default of `refund_order` refunds a paid order; `operated_by` defaults to `customer` | `ShoplineAsiaOrderOperations.cancel` |
| A12 | The carrier name written as `delivery_provider_name` is read back as `delivery_data.name_translations`; Update Order answers with the tracking data; the status `shipped` can be set on an order of a custom delivery option without `force_update` | `ShoplineAsiaOrderMapper.fulfillment`, `ShoplineAsiaFulfillmentOperations` |
| A13 | Customer: which of e-mail and phone a create requires; the welcome message; whether an update of `delivery_addresses` replaces the address book; `phone` against `phones` and `mobile_phone` | `ShoplineAsiaCustomerOperations` |
| A14 | Webhooks: the maximum `per_page`; whether a deleted webhook stays listed as `removed`; whether Create Webhook accepts `product/inventory_update` and `application/uninstall`; the 422 when the address does not answer the verification | `ShoplineAsiaWebhookOperations` |
| A15 | Get Merchant with the merchant ID of the token; `default_language_code` is one of the ten language keys; `custom_domain` empty or absent without a custom domain | `ShoplineAsiaStoreFacts`, `ShoplineAsiaAdapter` |
| A16 | The time zone of a store (not in the API at all) | `ShoplineAsiaStoreFacts.ZONE_OF_COUNTRY` |
| A17 | Paging limits: `per_page` 50 on every list the adapter pages | `ShoplineAsiaPagingLimits` (phase A) |

## 10. What the common starter Task must do for SHOPLINE Asia

`ShoplineAsiaAutoConfiguration` is active when `commerce.shopline-asia.user-agent` is set. It defines the
beans `ShoplineAsia` and `shoplineAsiaCommerceAdapter` (a `CommerceAdapter`), and binds `commerce.shopline-asia.*`
(`user-agent`, `client-id`, `client-secret`, `scopes`, `redirect-uri`, `application-id`,
`unsigned-webhook-merchant-id`). From the common part it needs:

1. **A `CommerceRuntime` bean**, one for all platforms. `ShoplineAsia` is created on it; without one the
   context fails and names the missing type (`ShoplineAsiaAutoConfigurationTest.failsWithoutARuntime`). The
   runtime's `TokenStore` is where the application saves a store's token, keyed by the merchant ID.
2. **A `Commerce` bean made of every `CommerceAdapter` bean** in the context.
3. **The webhook endpoint** `POST /webhooks/shopline-asia`: give the raw body bytes, all headers (the
   signature's timestamp is `x-shopline-developer-event-timestamp`) and the query parameters (the signature is
   `?sign=`) to `shoplineAsia.webhookVerifier().verify(..)`. When the result has a `replyBody()` (the
   subscription handshake; `store()` may be null), answer 200 with those bytes as `text/plain` and call no
   handler. A `WebhookVerificationException` is a 401. Answer quickly: the platform repeats a delivery it
   considers failed.
4. **The installation token**: for the topics `access_token/app_installation_token_create` and `_revoke`, call
   `shoplineAsia.auth().acceptInstallationToken(webhook)` before or instead of the application's handlers
   (report 32, section 3).
5. **The order of things for `webhooks().subscribe`**: the endpoint of point 3 must be reachable and
   `commerce.shopline-asia.application-id` set before an application subscribes, or the platform answers 422.
6. If the common part brings one activation condition for all platforms, it can replace the
   `@ConditionalOnProperty` of this class; the property that switches SHOPLINE Asia on is `user-agent`.

## 11. Needs a foundation change

Nothing blocked this Task; none of these was patched.

| # | Where | What | Wanted |
| - | - | - | - |
| G1 | kit, `StoreContract`; `StoreInfo` | `timeZone` must not be null, and SHOPLINE Asia has no time zone in its API | A decision (open question 1): nullable for a platform that has none, or a value from configuration |
| G2 | core, `UnsupportedCapabilityException` | Its Javadoc promises "nothing was sent". A limit that shows only in an answer (a full page of webhooks that cannot be continued) has no exception of its own; the adapter builds a plain `CommerceException` of kind `UNSUPPORTED` | Say in the Javadoc which of the two a caller gets, or leave as is |
| G3 | model, `WebhookSubscription` | One topic per subscription; this platform's webhook has many | Only if the owner wants the difference visible (deviation 12) |
| G4 | guide 27, section 4.3 | A scenario's first request is Get Merchant for 26 of the 34 scenarios here, because the kit builds a new entry class per scenario | Nothing; noted for whoever reads the fixtures |

## 12. Open questions for the owner

1. **The store's time zone.** The API has none. Now: the zone of `base_country_code` for TW, HK, MO, SG, MY, TH,
   VN, JP, PH and CN, and UTC for any other country. This is a guess that is right for most stores and wrong
   without a sign for a merchant who works in another zone. Alternatives: `null` (the kit must then allow it),
   or a property per store.
2. **Cancelling refunds.** `cancel` leaves `refund_order` to the platform, whose default is to refund. The
   unified request has no field for it, and Cafe24's cancel does not refund at all. Should this adapter send
   `refund_order: false` unless a caller asks, to match, or keep the platform's behaviour as it is now?
3. **Inventory per warehouse.** Wanted in the unified API for this platform? It needs a store to learn the
   real shape of the two stocks operations first (deviation 2).
4. **A product with its variations in one request.** The same: the request shape of `variations` in Create
   Product is not documented (deviation 3).
5. **`page` for the webhook list.** It is not one of the six lists that lose `page` on 2027-04-01 and has no
   other paging. Allow it there, or keep the limit of 49?
6. **`previous_id` on products and warehouses is a beta the platform opens per store.** A store without it
   probably ignores the parameter and answers with the first page again. `ShoplineAsiaPaging` now sees that (a
   page that ends at the row of its own cursor) and fails the call with kind `UNSUPPORTED` instead of reading
   without end, so such a store can list its first page of products and no more. Options: keep it as the Task
   says and confirm with the store first; or use `page` for these two lists, where it is not being removed.
7. **Text in other languages on an update.** Whether Update Product keeps the languages a request does not
   send is unknown (A4). If it does not, an update of the unified title would delete the other titles; the
   adapter would then have to read before it writes.
8. **The welcome message of Create Customer** is sent by default. Suppress it from the adapter, or leave it?
