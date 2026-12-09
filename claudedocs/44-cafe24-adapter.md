# 44 — Cafe24 adapter to the unified API (Task `C24-AD`, phase B)

Written on 2026-12-09 on branch `astroryan/mc-cafe24`, on top of `275b3bb`. Phase A is report
`33-cafe24-native.md`. Commits: `82cc5b7` (adapter, extensions, contract tests), `019fd80` (own tests, starter),
and the commit of this report.

**Nothing here was checked against a real mall.** Every HTTP test uses MockWebServer; every fixture response
is an example of the documentation, with the changes its `source.txt` names.

## 1. What exists now

| Part | Where |
| - | - |
| `Cafe24.adapter()` (one `CommerceAdapter` per `Cafe24` object) | `cafe24/…/cafe24/Cafe24.java`, `Cafe24Adapter` |
| The unified client, all 29 operations | `Cafe24CommerceClient` (package-private) |
| Capability table | `Cafe24Capabilities.TABLE` |
| Status mapping, the one place | `Cafe24OrderStatuses` |
| Date windows of an order search | `Cafe24OrderWindow` |
| Typed views of Cafe24 resources, embedded ones included | `Cafe24Views`, mapped by `Cafe24Mapping` |
| Extension classes and their `ServiceLoader` entry | `cafe24/…/cafe24/ext/`, `META-INF/services/…ExtensionTypes` |
| A normaliser rule for what `embed` returns | `Cafe24Rules.untypeEmbedded` in `cafe24/build.gradle` |
| Contract tests and backend | `cafe24/src/test/java/…/cafe24/contract/` |
| Fixtures (30 scenarios, 92 request and response pairs) and their generator | `cafe24/src/test/resources/contract/`, `cafe24/spec/tools/contract_fixtures.py` |
| Starter | `spring-boot-starter/…/starter/cafe24/Cafe24AutoConfiguration`, `Cafe24Properties` |

`Cafe24Throttle` stays. The core now stops resending one throttled call when the wait is over 30 s, but only
the throttle holds back the *other* calls of the mall during that wait and reads the quota headers, and its
eight tests test exactly that. Removing it would let calls reach a mall that is blocked.

## 2. Order status: the first step of the row

Cafe24 keeps the state of an order per item. The complete list is the `order_status` filter of `GET /orders`
in the committed specification: **52 codes** (`Cafe24OrderStatusesTest` compares the table with the file).
Report `33` listed `R35`; the specification has no `R35`.

| Item codes | Meaning | Stage for the fulfillment status |
| - | - | - |
| `N00`, `N02`, `N03` | awaiting payment (also by card) | not shipped |
| `N01` | exchange accepted, exchanged items to send | not shipped |
| `N10`, `N20`, `N21`, `N22` | in progress, preparing, awaiting shipment, shipment on hold | not shipped |
| `N30`, `N40`, `N50` | in transit, delivered, purchase confirmed | shipped |
| `C00`, `C10`, `C11`, `C34`, `C35`, `C36`, `C40`–`C43`, `C47`–`C49` | cancellation requested … cancelled | cancelled: does not count |
| `R00`, `R10`–`R13`, `R20`, `R30`, `R31`, `R34`, `R36`, `R40`–`R43` | return | shipped (a return starts after delivery) |
| `E00`, `E10`–`E13`, `E20`, `E30`–`E36`, `E40` | exchange | shipped |

| Unified field | From | Rule |
| - | - | - |
| `Order.status` | order `canceled` | `T` → CANCELLED; `F`, `M` (partly) → OPEN; else UNKNOWN. CLOSED is never returned |
| `Order.paymentStatus` | order `paid` | `T` → PAID, `M` → PARTIALLY_PAID, `F` → PENDING, else UNKNOWN |
| `Order.fulfillmentStatus` | the items' `order_status` | no item shipped → UNFULFILLED (also when all are cancelled); all that count shipped → FULFILLED; both → PARTIALLY_FULFILLED; an unknown code, or no items → UNKNOWN |
| `Fulfillment.status` | shipment item `status` | `standby` → not handed over; `shipping`, `shipped` → handed over; same three results; values are trimmed (the documentation's example writes `"shipping "`) |

The raw values stay in the extensions: `Cafe24OrderLine.orderStatus`, `statusCode`; `Cafe24Order.paid`,
`canceled`, `shippingStatus`; `Cafe24Fulfillment.status`.

## 3. Capability table

As the tests show (`Cafe24ContractTests.CapabilityTable`, and the scenarios that end in a refusal).

| Capability | Cafe24 | Note the table gives |
| - | - | - |
| `PRODUCT_GET`, `_LIST`, `_UPDATE`, `_DELETE` | Y | |
| `PRODUCT_CREATE` | Y¹ `Cafe24Product` | `supplyPrice` required; at most one variant, which gives the price |
| `VARIANT_LIST`, `VARIANT_GET`, `VARIANT_UPDATE`, `VARIANT_DELETE` | Y | |
| `VARIANT_CREATE` | N | variants come from the product's options |
| `INVENTORY_GET`, `_SET`, `_ADJUST` | Y² | no locations: `locationId` is null, a value is rejected |
| `LOCATION_LIST` | N | |
| `ORDER_GET` | Y | |
| `ORDER_LIST` | Y² | `updatedAfter`, `updatedBefore`, `status` unsupported; date windows, each counted first; back to 2003 without `createdAfter` |
| `ORDER_CANCEL` | Y² | whole order; no refund at the payment gateway; `notifyCustomer` rejected |
| `FULFILLMENT_LIST` | Y | |
| `FULFILLMENT_CREATE` | Y¹ `Cafe24Fulfillment` | `shippingCompanyCode` and a tracking number required; a line quantity is rejected |
| `FULFILLMENT_UPDATE_TRACKING` | Y¹ `Cafe24Fulfillment` | `shippingCompanyCode` and the tracking number together |
| `CUSTOMER_GET`, `CUSTOMER_LIST` | Y² | scope `mall.read_privacy` |
| `CUSTOMER_CREATE`, `CUSTOMER_UPDATE` | N | |
| `CUSTOMER_DELETE` | Y | |
| `WEBHOOK_LIST`, `_SUBSCRIBE`, `_UNSUBSCRIBE` | N | set up in the Developer Center |
| `STORE_GET` | Y | |

## 4. Unified operation to native calls

Accessors are those of `Cafe24AdminApi`. "+S" is the one `GET /shops` per mall and `Cafe24` object, sent before
the first operation that returns a price (Cafe24 sends no currency with a product), and then never again.

| Operation | Native call or calls | Requests |
| - | - | - |
| `products().get` | `getProductsByProductNo` with `embed=variants` | 1 +S |
| `products().list` | `getProducts` with `since_product_no`, `embed=variants`, `limit` | 1 per page +S |
| `products().create` | `postProducts`; `getProductsByProductNo` (the variants); `putProductsByProductNoVariantsByVariantCode` only when the request's variant has a SKU or a `Cafe24Variant` | 2 or 3 +S |
| `products().update` | `putProductsByProductNo`; `getProductsByProductNo` | 2 +S |
| `products().delete` | `deleteProductsByProductNo` | 1 |
| `variants().list`, `get` | `getProductsByProductNo` with `embed=variants` (the price is the product's plus the variant's) | 1 +S |
| `variants().update` | `getProductsByProductNo`; `putProductsByProductNoVariantsByVariantCode` | 2 +S |
| `variants().delete` | `deleteProductsByProductNoVariantsByVariantCode` | 1 |
| `inventory().get` | `getProductsByProductNoVariantsByVariantCodeInventories` | 1 |
| `inventory().set`, `adjust` | `putProductsByProductNoVariantsByVariantCodeInventories` with `quantity` or `quantity_delta` | 1 |
| `orders().get` | `getOrdersByOrderId` with `embed=items,receivers,buyer` | 1 |
| `orders().list` | per date window `getOrdersCount`, then `getOrders` with `start_date`, `end_date`, `embed`, `limit`, `offset` | 2 for the first page of a window, 1 for each further page; 1 for an empty window |
| `orders().cancel` | `postOrdersByOrderIdCancellation` (`status=canceled`, `payment_gateway_cancel=F`); `getOrdersByOrderId` | 2 |
| `fulfillments().list` | `getOrdersByOrderIdShipments` | 1 |
| `fulfillments().create` | `postOrdersByOrderIdShipments` (`status=shipping`) | 1 |
| `fulfillments().updateTracking` | `putOrdersByOrderIdShipmentsByShippingCode` | 1 |
| `customers().get` | `privacyCustomersprivacy().getCustomersprivacyByMemberId` | 1 |
| `customers().list` | `getCustomersprivacy` with `since_member_id`, `limit` | 1 per page |
| `customers().delete` | `customerCustomers().deleteCustomersByMemberId` | 1 |
| `storeInfo().get` | `storeShops().getShops`: the shop marked `default` | 1 |
| `variants().create`, `inventory().locations`, `customers().create`, `update`, the three of `webhooks()` | none: `UnsupportedCapabilityException` | 0 |

**Operations made of several writes** (the Task asks to name them): only `products().create` with a SKU or
a `Cafe24Variant` on its variant. Cafe24 creates variants itself and has no create for them, so the SKU can
only be written after the product exists. When the third request fails the product exists without the SKU
and the call fails; nothing is deleted. Design 5.11 creates a product with one variant that has a SKU, and
guide `27` section 4.6 rule 2 allows "create a product, then its variants". Everything else writes once and
then only reads.

**Paging.**

- Products and customers do not page by offset at all. They use the keyset parameters `since_product_no` and
  `since_member_id`, so the caps (offset 5000 and 8000) are never met. The cursor is an `OffsetCursor` whose
  `windowStart` is the last ID of the page.
- Orders have no keyset. A query is read as a row of date windows of at most three months less a day, newest
  first, from `createdBefore` (or now) back to `createdAfter` (or 1 January 2003). Before the first page of a
  window the adapter asks `GET /orders/count`; while the count is more than offset paging can reach (16,000
  at `limit` 1000), it halves the window. The cursor holds the window and the offset. A window of one second
  with more orders than that, or a window that grew past the cap while it was read, fails with a
  `ValidationException` that names the range; nothing is skipped silently.
- A page size above the maximum (products 100, orders and customers 1000) is reduced. Without a page size the
  adapter sends Cafe24's own default, 10, because it must know the size to see whether a page was full.

**Scope.** `scope(Cafe24Shop.of(n))` becomes `shop_no` on the query of a read and in the body of a write
(and on the reads that follow that write). Operations that take only IDs (`get`, `delete`, the variant and
inventory reads, `fulfillments().list`, `storeInfo()`) send no `shop_no`: Cafe24 then uses shop 1. A product
is created without a shop (`POST /products` has no `shop_no`), so a scope other than shop 1 on
`products().create` is a `ValidationException`. Prices carry the currency of the scope's shop.

**Validation before any request** (each a `ValidationException` with a field error): `Cafe24Product.supplyPrice`
missing on create; `title` missing; `handle`, `vendor`, `images`, status `ARCHIVED`; more than one variant on
create; `barcode`, `compareAtPrice`, `optionValues` on a variant; a price in another currency than the
shop's; `Cafe24Product.categoryNos` on update; `locationId`; a missing `quantity` or `delta`;
`Cafe24Fulfillment.shippingCompanyCode` or the tracking number missing; `trackingUrl`; a line quantity;
`notifyCustomer = true`; a product ID that is no number; a shop the mall does not have.

## 5. The "?" cells of design section 5, Cafe24 column

For the coordinator to merge into `20-design-multi-commerce.md`.

| Cell | Settled as | Basis |
| - | - | - |
| 5.4 `tags` = `product_tag` ? | `product_tag`, an array of strings on read, create and update | spec |
| 5.4 `options` = `embed=options` | **changed**: the names and values that the product's variants use; `embed=options` is not requested | the `variants` example has `options[{name, value}]`; the shape of an embedded `options` is not documented |
| 5.4 `images` | `detail_image` only; `additional_image` needs `embed=additionalimages`, not requested | spec |
| 5.4 variant `inventoryQuantity` = `quantity` (`embed=inventories`) | `quantity` of the variant itself, in `embed=variants`; no `embed=inventories` exists on the product | spec |
| 5.5 `tracked` | `use_inventory = T` | spec |
| 5.6 `total` = `actual_order_amount.payment_amount` ? | kept; `Cafe24Order.initialOrderAmount` is `initial_order_amount.payment_amount`. Which one a merchant calls the total after a partial refund: live | spec has both |
| 5.6 `email` | the buyer's `email` from `embed=buyer`, else `member_email` (present in the list only) | spec |
| 5.6 OrderLine `sku` = — | **changed**: `custom_variant_code` of the item | items example |
| 5.6 `updatedAt` = — | confirmed: an order has no time of change | spec |
| 5.6 `Cafe24Order.memberType` | **dropped**: the order has no such field (`member_type` is a filter only) | spec |
| 5.7 `tracking` | `tracking_no`; the carrier is `Cafe24Fulfillment.shippingCompanyCode`; `trackingCompany` and `trackingUrl` are null on read | spec |
| 5.8 customer `get` = two requests | **changed**: one. `GET /customersprivacy/{member_id}` carries the personal data and the points, credits, tier and authentication of `Cafe24Customer` | example |
| 5.10 `VARIANT_CREATE`, `VARIANT_DELETE` N ? | create N, **delete Y** | `DELETE /products/{no}/variants/{code}` exists |
| 5.10 `ORDER_GET` Y² | **Y**: the limits are the list's | |
| 5.10 `ORDER_LIST` Y² | Y²; `status` is unsupported too | `GET /orders` has no filter for `canceled`; `order_status` filters by item codes |
| 5.10 `ORDER_CANCEL` Y² | Y²: the adapter sends `payment_gateway_cancel=F`. The API *can* ask the gateway (`T`); the adapter does not, as the design says | spec |
| 5.10 `FULFILLMENT_LIST` Y ? | Y | `GET /orders/{id}/shipments` |
| 5.10 `FULFILLMENT_UPDATE_TRACKING` Y ? | **Y¹** `Cafe24Fulfillment.shippingCompanyCode` | "shipping_company_code must be used with tracking_no" |
| 5.10 `CUSTOMER_GET`, `_LIST` Y² | Y² (scope `mall.read_privacy`) | |

## 6. Extension classes

All in `io.github.astroryan.commerce.cafe24.ext`, records, written and read by the SDK mapper under the key
`cafe24`. **Bold** = required. "r" = read only (no builder method, or ignored on a write).

| Class | Entity | Fields |
| - | - | - |
| `Cafe24Product` | product | **`supplyPrice` (on create)**, `display`, `selling`, `retailPrice`, `taxType`, `taxRate`, `customProductCode`, `brandCode`, `manufacturerCode`, `supplierCode`, `categoryNos` (written on create only), `hscode`, `productCondition`, `engProductName`; r: `productCode`, `shopNo`, `soldOut`, `approveStatus` |
| `Cafe24Variant` | variant | `additionalAmount` (used on a write only when no unified price is set), `useInventory`, `display`, `selling` |
| `Cafe24Inventory` | inventory | `safetyInventory`, `inventoryControlType`, `displaySoldout`; each non-null field is written with `set` or `adjust` |
| `Cafe24Order` | order | r: `orderPlaceId`, `marketId`, `paymentMethods`, `paymentGatewayNames`, `shippingStatus`, `paid`, `canceled`, `initialOrderAmount`, `shopNo`, `receivers` (every receiver as an `Address`; the unified `shippingAddress` is the first) |
| `Cafe24OrderLine` | order line | r: `orderStatus`, `statusCode`, `claimCode`, `shippingCode`, `trackingNo` |
| `Cafe24Fulfillment` | fulfillment | **`shippingCompanyCode` (on create and on a tracking update)**, `carrierId`; r: `status` |
| `Cafe24Customer` | customer | r: `groupNo`, `totalPoints`, `availablePoints`, `availableCredits` (null from a list), `memberAuthentication` |
| `Cafe24Shop` | request scope | **`shopNo`** (1 or more); `Cafe24Shop.of(2)` |

Every response extension is filled from the response that carries the entity; no request is made for one.

## 7. A caller's example

```java
Cafe24 cafe24 = Cafe24.create(Cafe24App.builder().clientId("…").clientSecret("…").build(), runtime);
Commerce commerce = Commerce.of(cafe24.adapter());
CommerceClient client = commerce.client(StoreRef.of(Platform.CAFE24, "acmemall"));

// Create a product with the Cafe24 extension. Without supplyPrice this fails before any request.
Product shirt = client.products().create(CreateProduct.builder()
        .title("Linen shirt")
        .descriptionHtml("<p>Washed linen.</p>")
        .status(ProductStatus.DRAFT)                                   // display=F, selling=F
        .variant(CreateVariant.builder().sku("LS-01").price(Money.of("39000", "KRW")).build())
        .extension(Cafe24Product.builder().supplyPrice(new BigDecimal("21000")).taxType("A").build())
        .build()).block();

// List orders page by page; the cursor carries the date window and the offset
OrderQuery query = OrderQuery.builder().createdAfter(Instant.parse("2026-11-01T00:00:00Z")).pageSize(500).build();
Page<Order> page = client.orders().list(query).block();
while (true) {
    for (Order order : page.items()) {
        // Read the extensions from the response
        String place = order.extension(Cafe24Order.class).map(Cafe24Order::orderPlaceId).orElse(null);
        order.lines().forEach(line -> line.extension(Cafe24OrderLine.class).map(Cafe24OrderLine::orderStatus));
    }
    if (!page.hasNext()) {
        break;
    }
    page = client.orders().list(query.withCursor(page.nextCursor())).block();
}
// or: client.orders().listAll(query)

// Another shop of the mall, where the operation takes a query or a request
client.products().list(ProductQuery.builder().scope(Cafe24Shop.of(2)).build());

// Drop to a native call from a unified object: its store and its ID are Cafe24's own
Order order = page.items().get(0);
Cafe24AdminApi admin = commerce.client(order.store()).unwrap(Cafe24AdminApi.class);
admin.orderOrders().getOrdersByOrderIdReceivers(GetOrdersByOrderIdReceiversRequest.builder().orderId(order.id()).build());
```

## 8. Contract results

`Cafe24ContractTests` runs the eleven contract classes that take a backend on `Cafe24MockBackend`;
`Cafe24WebhookReceiveContractTest` (phase A) is the twelfth.

| Contract class | Scenarios run | Failed | Skipped by JUnit |
| - | - | - | - |
| Product 5, Variant 3, Inventory 4, Order 8, Fulfillment 3, Customer 3, WebhookSubscription 1, Store 2, Paging 3, Error 5, Capability 2 | 39 | 0 | 0 |
| WebhookReceive | 3 (and 4 tests of Cafe24's own in the same class) | 0 | 0 |

Of the 39, these end at the kit's own capability check, with the refusal asserted and no request sent:

| Scenario | Capability |
| - | - |
| `variant-create-delete` | `VARIANT_CREATE` |
| `inventory-locations` | `LOCATION_LIST` |
| `customer-create-update-delete` | `CUSTOMER_CREATE` |
| `webhook-subscribe-list-unsubscribe` | `WEBHOOK_SUBSCRIBE` |

Three more end at a refused filter, named in the message, after reading the seeded order:
`order-list-updated-after`, `order-list-updated-before`, `order-list-status`. Both
`aMissingRequiredExtensionFailsBeforeAnyRequest` scenarios run (Cafe24 requires an extension for both).
The other 30 run their operations to the end and compare every request with the fixtures.

**Fixtures.** 30 scenarios, 92 pairs. Every response is the documentation's example of the operation. Changed
by hand, all named in each `source.txt`: IDs and texts the scenario needs; the embedded sub-resources
(`variants` in a product, `items`, `buyer`, `receivers` in an order), which the reference never shows inside
their parent and which are the examples of the sub-resource operations put there; the variant of a product
without options (`options: null`); the answer to a tracking update (the example shows a status change). The
404 bodies are the error examples of the same pages.

**Own tests** (`cafe24` module, 108 in all: 57 of phase A, 39 contract, 12 new):

- `Cafe24AdapterTest` (8): **an order search crosses the offset cap** (a mall with 40,000 orders in any range
  over 20 days: no listed window exceeds what offset 15000 can reach, the windows lie end to start without a
  gap, every order is read once); a product list of 5,250 rows is read past offset 5000 without ever sending
  `offset`; the two status flags on read and write, `ARCHIVED` refused before any request; **create without
  `supplyPrice` fails before any request**, with the field error `Cafe24Product.supplyPrice`; variant price
  as a difference, read and written; a price in another currency refused; the shop scope on query and body,
  its currency, one read of the shops for two clients; an entity with its extensions through the SDK's JSON;
  `unwrap`.
- `Cafe24OrderStatusesTest` (4): the table against the specification; the mapping; the windows.

**Full build.** `./gradlew clean build integrationTest --rerun-tasks`: BUILD SUCCESSFUL, no failed test.

| Module, task | Before (`275b3bb`) | After | Skipped |
| - | - | - | - |
| `core` `test` | 256 | 256 | 2 |
| `shopify` `test` / `integrationTest` | 172 / 125 | 172 / 125 | 0 |
| `shopline-global` `test` | 80 | 80 | 0 |
| `shopline-asia` `test` | 62 | 62 | 0 |
| `cafe24` `test` | 57 | **108** | 0 |
| `spring-boot-starter` `test` | 18 | **21** (+3, `starter/cafe24/Cafe24AutoConfigurationTest`) | 0 |
| `build-logic` `test` / `openapi-client-test` | 38 / 8 | 38 / 8 | 0 |

## 9. Deviations from the design and the guide

| # | Design or guide | Done | Why |
| - | - | - | - |
| 1 | Embedded sub-resources: "convert to the sub-resource operation's class" (guide 4.7) | Own views (`Cafe24Views`) for every resource the adapter reads, parents included | The Task asks for small typed views. One resource has up to four generated classes with different field types; a view per resource gives one mapper |
| 2 | — | New normaliser rule `untypeEmbedded` | `GET /products` declared `variants` a `string`: a response with `embed=variants` could not be read at all. Every field an operation's `embed` parameter names, and that no example shows, is now a value of any type. Found by the adapter; phase A's tests still pass |
| 3 | Offset cursor that moves its window (products `since_product_no`, customers `since_member_id`) | Products and customers use the keyset from the first page; only orders page by offset | `since_product_no` cannot be combined with `sort` or `offset`, so switching to it at the cap would repeat or lose rows. From the start there is no cap |
| 4 | Orders: "a date range is always sent" | Windows of three months less a day, a count before each, halving; back to 2003 without `createdAfter` | The reference gives no sort order for `GET /orders`, so a window cannot be continued "after the last row". The count decides before reading, whatever the order. Cost: section 4 |
| 5 | `ORDER_LIST`: `updatedAfter` unsupported | `status` unsupported too | Section 5 |
| 6 | Customer `get`: two requests | One | Section 5 |
| 7 | `options` from `embed=options`; `Cafe24Order.memberType`; line `sku` "—" | From the variants; dropped; `custom_variant_code` | Section 5 |
| 8 | Create: "a product created without variants gets none" | A created product is read back with `embed=variants` and shows what Cafe24 made; at most one request variant | A product without options is assumed to have one variant (live item B3) |
| 9 | 6.2: a common field the platform cannot take fails | `trackingCompany` on a fulfillment is accepted and not sent | Its Cafe24 form is the required `shippingCompanyCode`; refusing the name would break a request written for several platforms |
| 10 | Report `33` item 5: an unchanged `PUT` answers 409, "which the adapter treats as success" | A 409 is passed on as `CONFLICT` | Guide 4.6 rule 1: failures pass unchanged. Whether Cafe24 really answers 409 there is live item B9 |
| 11 | Rule "Edit and Write for every repository change" | The 214 fixture files are written by `cafe24/spec/tools/contract_fixtures.py`, itself written with Write and run with the allowed `python3 -I` form | They are generated from the specification's examples, which the rule's exception names; by hand they would be 92 copies of examples. If the coordinator reads the exception more narrowly: the script is the single source and the files can be regenerated or reviewed from it |
| 12 | Adapter in `cafe24/adapter/**` (design 9.2) | In the module's root package, package-private | Guide 4.4: `Cafe24.adapter()` constructs it |
| 13 | `Cafe24.create(app, runtime, baseUrl)` | Also a package-private overload with a `Clock` | "Now" ends an order search; the fixtures need it fixed |

## 10. Confirm with a live store

In addition to report `33` section 9. Each is isolated where the last column says.

| # | Question | Class or constant |
| - | - | - |
| B1 | What `embed` returns: `variants` a list of the variant resource; `items` and `receivers` lists, `buyer` one object, in the shapes of the sub-resource examples | `Cafe24Views.Variant`, `OrderItem`, `Buyer`, `Receiver`; `Cafe24Mapping.views` (reads a list or one object) |
| B2 | `since_product_no=0` on the first page is accepted, and rows come in ascending product number; the same for `since_member_id` | `Cafe24CommerceClient` `products().list`, `customers().list` |
| B3 | A product without options has exactly one variant, visible in `embed=variants`, whose `options` is null | `products().create`; fixture `new_variant` |
| B4 | The zone of `start_date` and `end_date` (Seoul assumed, also for a shop in another zone); the format `yyyy-MM-dd HH:mm:ss`; both ends inclusive | `Cafe24OrderWindow.ZONE`, `FORMAT` |
| B5 | "Cannot exceed 3 months": the exact longest range; whether `GET /orders/count` has the same limit | `Cafe24OrderWindow.LONGEST` |
| B6 | A range before the mall existed answers count 0, not an error | `Cafe24OrderWindow.EARLIEST` |
| B7 | `GET /orders/count` counts exactly what `GET /orders` lists for the same range | `orders().list` |
| B8 | Order status: the stage of each code, above all `N01`, `N22`, the `R` and `E` codes; `canceled=M` as OPEN | `Cafe24OrderStatuses.ITEM_CODES`, `order` |
| B9 | An update that changes nothing: 200 or 409 | `products().update`, `variants().update` |
| B10 | A cancellation without `items` cancels the whole order; `status=canceled` is accepted directly; `recover_inventory` | `orders().cancel` |
| B11 | A shipment without `order_item_code` ships every unshipped item; `status=shipping` on create | `fulfillments().create` |
| B12 | The answer to a tracking update carries the new `tracking_no` (the example shows a status change with nulls) | `fulfillments().updateTracking` |
| B13 | Money in requests: `price`, `supply_price`, `additional_amount` as JSON strings (as the request examples write them) | generated bodies; `Cafe24Rules` |
| B14 | `actual_order_amount.payment_amount` against the top-level `payment_amount` as "the total"; `tax` | `Cafe24Mapping.order` |
| B15 | Which fields can be null or empty: `member_id` of a guest order, `custom_variant_code`, `cancel_date`, `payment_gateway_names` (list or text), `product_tag` (list or text) | `Cafe24Mapping` (`blankToNull`, `strings`) |
| B16 | Dates of products, orders and customers always carry an offset | `Cafe24Mapping.instant` |
| B17 | `GET /shops`: every shop with `currency_code`; exactly one `default=T`; `timezone` is an IANA name; `language_code` as `ko_KR` | `Cafe24Views.Shop`, `Cafe24Mapping.storeInfo` |
| B18 | A missing member: 404, or 200 with an empty body (both read as empty) | `customers().get` |
| B19 | `quantity_delta` answers with the new `quantity`; setting stock on a variant with `use_inventory=F` | `inventory().set`, `adjust` |
| B20 | `POST /products` with `display`, `selling`, `price`, `supply_price`, `product_name` alone is accepted (other fields may be required by a mall's settings) | `products().create` |
| B21 | Page sizes: products 100, orders 1000, customers 1000; the default 10 | `Cafe24PagingLimits`, `DEFAULT_PAGE_SIZE` |

## 11. What the Cafe24 part needs from the common starter Task

- **A `CommerceRuntime` bean, defined before the platform auto-configurations are evaluated.**
  `Cafe24AutoConfiguration` is `@ConditionalOnBean(CommerceRuntime.class)`; when the runtime comes from another
  auto-configuration, that one must be ordered before the four (`@AutoConfiguration(before = …)` on its side,
  since the platform classes cannot name it).
- **`Commerce` from all `CommerceAdapter` beans**: the Cafe24 one is the bean `cafe24CommerceAdapter`.
- **The webhook endpoint** `POST /webhooks/cafe24`: give body bytes, headers and query to the bean
  `Cafe24WebhookVerifier` and answer 200. Cafe24 has no handshake (`replyBody()` is always empty) and no
  subscribe API. The store of a delivery is `resource.mall_id`; the shop is `resource.event_shop_no` in the
  payload.
- **The activation condition**: Cafe24 switches on with `commerce.cafe24.client-id`. If the common condition
  class uses another property per platform, `Cafe24AutoConfiguration` changes one line.
- **Token refresh for idle malls**: a Cafe24 refresh token dies after two weeks without use. A scheduler bean
  that calls `cafe24.tokens().refreshNow(store)` for the stored malls belongs to the common part or to the
  application; nothing in the platform package does it.
- Properties: `commerce.cafe24.client-id`, `client-secret`, `scopes`, `redirect-uri`, `webhook-key`,
  `front-api-key` (`Cafe24Properties`). No mall is configured: one app serves many malls.

## 12. Open questions for the owner

1. **Shop scope on operations that take only IDs.** Today they work on shop 1. Options: scope parameters on
   those operations in the unified API (a core change), or `cafe24.adapter(shopNo)` giving a client bound to
   one shop (a Cafe24-only change). Until then a multi-shop caller reads other shops through the native client.
2. **An order search without `createdAfter`** walks back to 2003 in three-month counts, about 96 requests
   after the oldest order. Should the adapter instead require `createdAfter` (the contract kit's
   `listReturnsOrders` would then need a query with a date), or keep a floor, and which?
3. **`OrderQuery.status` is unsupported** on Cafe24. An `order_status` search for all cancellation codes
   finds orders with at least one such item, which is not "the order is cancelled". Accept that as CANCELLED,
   or leave it unsupported?
4. **`orders().cancel` never asks the payment gateway to refund**, although Cafe24's API can
   (`payment_gateway_cancel=T`). Keep it off as the design says, or add a field to a `Cafe24Cancel` extension?
5. **Create with several variants** is refused, because Cafe24 derives variants from options. The adapter
   could instead create the product with its options, read the generated variants and update each one (one
   write per variant, not atomic). Wanted?
6. **Fixtures written by a script** (deviation 11): acceptable, or should they be committed as hand-reviewed
   files only?
7. A coverage gate would count 1,633 generated files of this module (report `34`, decision 14).
