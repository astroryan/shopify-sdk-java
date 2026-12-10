# 50 — Cross-platform review of the four adapters (Task `X1`)

Written on 2026-12-09 on branch `feature/multi-commerce-sdk`, on top of `4864095`. The four adapters were written
by four workers who could not see each other. This review read the four implementations of every unified
operation side by side, fixed what the documentation and the stored specifications decide, and turned the rest
into questions (`51-owner-questions.md`) and live checks (`52-live-checklist.md`). Section 5 of
`20-design-multi-commerce.md` now says what the code does.

**Nothing here was checked against a store.** Where this report and the adapter reports (`40`, `42`, `43`, `44`)
differ, this report and the code win; the adapter reports were not edited.

## 1. Result in numbers

| | |
| - | - |
| Findings (section 4) | 32 |
| Fixed in code, each with a test that failed first (section 5) | 5 defects in 3 platforms, and the capability notes of all four |
| Added to the contract kit (section 6) | 1 scenario, passed by the four adapters and the fake |
| Left to the owner (`51`) | 15 questions, the last one a table of 14 small decisions |
| Live checks (`52`) | 102 items: Shopify 28, SHOPLINE global 27, SHOPLINE Asia 26, Cafe24 21 |
| Tests that bounded wall-clock time, moved to virtual time or a fixed clock (section 7) | 16 tests in 8 classes |
| Full build | passed three times in a row at the last commit of code; one earlier run had one failed test (section 8) |

## 2. The capability matrix

From the code, not from the reports: `ShopifyCommerceClient.CAPABILITIES`, `ShoplineGlobalCapabilities.TABLE`,
`ShoplineAsiaCommerceClient.CAPABILITIES`, `Cafe24Capabilities.TABLE`, as they are after this Task.
**Y** supported. **L** supported with a limit; the text is the note of `capabilities().describe(..)`, shortened
only where marked "…". **R** supported with a required extension. **N** unsupported.

| Capability | Shopify | SHOPLINE global | SHOPLINE Asia | Cafe24 |
| - | - | - | - | - |
| `PRODUCT_GET` | L: shows the first 250 variants and 20 images; `ShopifyProduct.moreVariants` says when there are more | Y | Y | Y |
| `PRODUCT_LIST` | L: at most 20 products per page, each with its first 10 variants and 3 images: one query may cost 1,000 points | Y | Y | Y |
| `PRODUCT_CREATE` | L: prices are in the store's currency: the currency of a price is not sent and not checked | L: prices are in the store's currency: another currency is rejected; at most 5 options | L: a product is created without variations: one variant without option values, whose price is required | R `Cafe24Product`: `supplyPrice` is required. At most one variant, which gives the price |
| `PRODUCT_UPDATE` | Y | Y | Y | Y |
| `PRODUCT_DELETE` | Y | Y | Y | Y |
| `VARIANT_LIST` | Y | L: read from the product | L: read from the product; a product without variations shows itself as its one variant | Y |
| `VARIANT_GET` | Y | L: read from the product | L: read from the product | Y |
| `VARIANT_CREATE` | Y | Y | L: needs one to three option values; an option is 'color', 'size' or custom | N: Cafe24 makes the variants from the product's options |
| `VARIANT_UPDATE` | Y | Y | L: a barcode and the option values cannot be written; a product without variations takes prices and SKU in separate updates | Y |
| `VARIANT_DELETE` | Y | Y | Y | Y |
| `INVENTORY_GET` | L: the levels of the first 50 locations | Y | L: one level without a location: the total of all warehouses | L: one level without a location: Cafe24 has no locations |
| `INVENTORY_SET` | L: locationId is required | L: locationId is required | L: the total of all warehouses: a locationId is rejected | L: no locations: a locationId is rejected |
| `INVENTORY_ADJUST` | L: locationId is required | L: locationId is required | L: the total of all warehouses: a locationId is rejected | L: no locations: a locationId is rejected |
| `LOCATION_LIST` | Y | Y | Y | N: Cafe24 has no locations |
| `ORDER_GET` | L: shows the first 100 lines; `ShopifyOrder.moreLines` says when there are more | L: one to six requests: SHOPLINE global reads an order through its list, which is asked once per shipment and archive state until the order is found | Y | Y |
| `ORDER_LIST` | L: at most 20 orders per page, each with its first 5 lines | L: the status filter takes OPEN and CANCELLED … CLOSED cannot be filtered. The list is read in six parts by shipment and archive state and is not sorted by time across them | Y | L: the filters updatedAfter, updatedBefore and status are unsupported. A search is read in date windows of at most three months, newest first, each counted before its first page; without createdAfter it goes back to 2003 |
| `ORDER_CANCEL` | L: no refund is made; the items are restocked only with restock = true; a reason that is not one of Shopify's six names is sent as OTHER with the text as the staff note; Shopify cancels in a job … | L: the refund follows SHOPLINE's default for the payment channel (PayPal: to the original payment; any other: marked as refunded by hand); the items are restocked only with restock = true | L: the payment is refunded, which is the platform's default …; the items are always restocked: restock = false is rejected | L: no refund is made: the whole order is cancelled in Cafe24 and the payment gateway is not asked to refund; the items are restocked only with restock = true; notifyCustomer = true is rejected |
| `FULFILLMENT_LIST` | L: the first 10 fulfillments of the order | Y | L: an order has one delivery: at most one fulfillment, with the order's ID | Y |
| `FULFILLMENT_CREATE` | L: what is fulfilled must be at one location | L: a line needs a quantity; a tracking company or URL needs a tracking number | L: the whole order only: lines are refused; with tracking data it is two requests | R `Cafe24Fulfillment`: `shippingCompanyCode` and a tracking number are required. A line is a whole order item: a quantity is rejected. trackingUrl and notifyCustomer = true are rejected |
| `FULFILLMENT_UPDATE_TRACKING` | Y | L: a tracking number is required; notifyCustomer = true is rejected | L: notifyCustomer = true is rejected | R `Cafe24Fulfillment`: `shippingCompanyCode` and a tracking number are required; trackingUrl and notifyCustomer = true are rejected |
| `CUSTOMER_GET` | Y | Y | Y | L: needs the OAuth scope mall.read_privacy |
| `CUSTOMER_LIST` | L: at most 199 customers per page | Y | Y | L: needs the OAuth scope mall.read_privacy |
| `CUSTOMER_CREATE` | L: fullName cannot be set: Shopify derives it from firstName and lastName | L: fullName cannot be set alone: SHOPLINE global stores firstName and lastName | L: one name field; the platform sends its welcome message | N: members sign up in the storefront |
| `CUSTOMER_UPDATE` | L: fullName cannot be set …; defaultAddress is rejected | L: fullName cannot be set alone; defaultAddress is rejected | L: a phone needs `ShoplineAsiaCustomer.phoneCountryCode`; defaultAddress is rejected | N: the native client changes personal data |
| `CUSTOMER_DELETE` | Y | Y | Y | Y |
| `WEBHOOK_LIST` | Y | Y | L: at most 49 webhooks; one subscription per topic of a webhook | N: set up in the Developer Center |
| `WEBHOOK_SUBSCRIBE` | Y | Y | L: the address must already answer the platform's verification request; ORDER_FULFILLED, INVENTORY_UPDATED and APP_UNINSTALLED cannot be subscribed to | N |
| `WEBHOOK_UNSUBSCRIBE` | Y | Y | Y | N |
| `STORE_GET` | Y | Y | L: the platform has no time zone: the zone of the store's country, or UTC | Y |
| **Sum** | 15 Y, 14 L | 17 Y, 12 L | 12 Y, 17 L | 12 Y, 7 L, 3 R, 7 N |

## 3. Notes whose wording was aligned

The same limit was described in different words, or not at all. What changed in the four tables:

| Limit | Before | Now, the same words on every platform that has it |
| - | - | - |
| A write needs a location | SH "locationId is required"; SG no note (the adapter refused) | "locationId is required" (SH, SG) |
| There is no location | SA "the total quantity; a locationId is rejected"; C24 "no locations: one level whose locationId is null" | "a locationId is rejected" (SA, C24); "one level without a location" for the read |
| The customer cannot be notified | SA "sends the customer no notification"; C24 "notifyCustomer is rejected"; SG and C24's fulfillment notes said nothing | "notifyCustomer = true is rejected" (SG, SA, C24) |
| What a cancellation does to the money and the stock | four sentences without a common word; SG no note | every note says whether a refund is made and when the items are restocked |
| `fullName` on a platform with two name fields | SH two different sentences; SG no note | "fullName cannot be set …" (SH), "fullName cannot be set alone" (SG) |
| `defaultAddress` on a customer update | SH "cannot be changed here", SA "is rejected", SG no note | "defaultAddress is rejected" (SH, SG, SA) |
| A price in another currency | SH "the currency … is not sent"; SG no note | "prices are in the store's currency", followed by what happens to another currency |

SHOPLINE global's table declared one limit of twelve: its adapter enforced the others without saying so. It now
has twelve notes. `FULFILLMENT_UPDATE_TRACKING` of Cafe24 gained the two refusals its adapter already made.

## 4. Findings: behaviour that differs and was not declared

"Kit" = the contract kit pins it. "Fixed" = section 5. "Q n" = question n of `51`. "Live" = an item of `52`.
Line numbers are of the last commit of this Task.

### 4.1 Records a list or a read leaves out

| # | Difference | Where | Outcome |
| - | - | - | - |
| 1 | SHOPLINE global: the order list and `orders().get` sent `status=any` and left `fulfillment_status` (documented default `unshipped`) and `hidden_order` (default `false`) to the platform: shipped and archived orders were missing, and `get` did not find them | `ShoplineGlobalOrders.java:53` (`SLICES`), `:69` (`get`), `:120` (`page`) | Fixed; Live SG-9 |
| 2 | SHOPLINE global: the product list left `combined_listing_role` at its documented default `child,no_role`: the parent product of a combined listing was missing | `ShoplineGlobalProducts.java` (`EVERY_COMBINED_LISTING_ROLE`) | Fixed; Live SG-10 |
| 3 | Shopify: the product list sent no search, and the stored schema gives the `status` term the default `active`: draft, archived and unlisted products were missing. The order list is not affected: the schema gives its `status` term no default and no value `any` | `ShopifyProductOperations.java:59`, `:80` | Fixed; Live SH-13, SH-14 |
| 4 | Shopify lists only the orders of the last 60 days unless the app has the scope `read_all_orders`; the other three have no such window. From Shopify's scope documentation, not from the stored schema, and not read again today | `ShopifyOrderOperations.java:55` | Live SH-15; Q 2 |
| 5 | Cafe24: the customer list returns general members only (`member_authority` has the default `C`); the others list every customer | `Cafe24CommerceClient.java:816` | Live C-20 |
| 6 | SHOPLINE Asia: whether lists return orders in the state `temp`, and products with the status `removed`, is unknown; the status filter never asks for `temp` | `ShoplineAsiaStatuses.java:55` | Live SA-17 |

### 4.2 A missing resource

| # | Difference | Where | Outcome |
| - | - | - | - |
| 7 | `get` of a missing product, order and customer completes empty on all four | — | Kit (`error-get-missing-*`) |
| 8 | `variants().get` of a variant the existing product does not have completes empty on all four; nothing pinned it | `ShopifyVariantOperations.java:63`, `ShoplineGlobalVariants.java:51`, `ShoplineAsiaVariantOperations.java:66`, `Cafe24CommerceClient.java:489` | Kit, new scenario (section 6) |
| 9 | `inventory().get` of a variant that does not exist: `NOT_FOUND` on Shopify, SHOPLINE Asia and Cafe24, an empty result on SHOPLINE global | `ShopifyInventoryOperations.java:131`, `ShoplineAsiaInventoryOperations.java:61`, `Cafe24CommerceClient.java:552`, `ShoplineGlobalInventory.java:39` | Q 10 |
| 10 | `fulfillments().list` of a missing order: `NOT_FOUND` on Shopify and SHOPLINE Asia (they read the order); on SHOPLINE global and Cafe24 whatever the platform answers | `ShopifyFulfillmentOperations.java:54`, `ShoplineAsiaFulfillmentOperations.java:46`, `ShoplineGlobalFulfillments.java:40`, `Cafe24CommerceClient.java:729` | Q 10; Live |
| 11 | SHOPLINE global: `webhooks().subscribe` without an address or a topic failed with a `NullPointerException`; the others answer with a `ValidationException` | `ShoplineGlobalWebhooks.java:47` | Fixed |

### 4.3 What a cancellation does

| # | Difference | Where | Outcome |
| - | - | - | - |
| 12 | Refund: none on Shopify and Cafe24; the payment channel's default on SHOPLINE global (PayPal is refunded); refunded on SHOPLINE Asia | `ShopifyOrderOperations.java:103`, `ShoplineGlobalOrders.java:162`, `ShoplineAsiaOrderOperations.java:96`, `Cafe24CommerceClient.java:712` | Declared in the notes now; Q 1 |
| 13 | Restock without a value: not restocked on Shopify, SHOPLINE global and Cafe24 (the documented defaults); always restocked on SHOPLINE Asia, where `false` is refused | `ShopifyOrderOperations.java:103`, `ShoplineGlobalOrders.java:164`, `Cafe24CommerceClient.java:714`, `ShoplineAsiaOrderOperations.java:92` | Declared; Q 1 |
| 14 | The reason is "free text for the merchant" (`CancelOrder`), and Shopify refused every text but six names | `ShopifyOrderOperations.java:128` | Fixed |
| 15 | Shopify cancels in a job and may return an order that is not cancelled yet; the others return it cancelled | `ShopifyOrderOperations.java:118` | Declared in the note |
| 16 | `notifyCustomer` without a value is the platform's default everywhere, which differs; `true` is refused on Cafe24. SHOPLINE Asia sends a welcome message for every created customer | `ShoplineGlobalOrders.java:165`, `ShoplineAsiaOrderOperations.java:99`, `ShoplineAsiaFulfillmentOperations.java:76` | Q 7 |

### 4.4 Lists: range, order, page size

| # | Difference | Where | Outcome |
| - | - | - | - |
| 17 | An order list without `createdAfter`: Cafe24 walks back to 2003 with one count request per three months | `Cafe24CommerceClient.java:636` | Declared; Q 2 |
| 18 | Order of results: Shopify oldest first (`PROCESSED_AT`, the schema's default); SHOPLINE Asia newest first (`sort_by` default `desc`); SHOPLINE global six parts, unsorted across them; Cafe24 newest window first, the order inside a window undocumented. Products: Cafe24 by ascending number, SHOPLINE Asia newest first, the others the platform's default | `ShopifyOrderOperations.java:59`, `ShoplineGlobalOrders.java:120`, `ShoplineAsiaOrderOperations.java:60`, `Cafe24CommerceClient.java:644` | Q 2 |
| 19 | Page size without a value: Shopify its largest page (20 products, 20 orders, 199 customers); SHOPLINE global the platform's default (50, 20, 50); SHOPLINE Asia 24; Cafe24 10 | `ShopifyPageLimits.java:49`, `ShoplineGlobalPagingLimits.java:20`, `ShoplineAsiaPagingLimits.java:20`, `Cafe24CommerceClient.java:139` | No change: `listAll` hides it |
| 20 | A page size above the maximum is reduced on all four (products 20 / 50 / 50 / 100, orders 20 / 100 / 50 / 1,000, customers 199 / 250 / 50 / 1,000) | the same four files | Kit (`paging-oversized-page`, products) |
| 21 | An empty page with a cursor: SHOPLINE global and Cafe24 pass over an empty part or window in the same call, so a page is empty only at the end | `ShoplineGlobalOrders.java:147`, `Cafe24CommerceClient.java:663` | Consistent |
| 22 | SHOPLINE Asia: products and warehouses page by a beta parameter; a store without it gets one page and then `UNSUPPORTED`. The webhook list stops at 49 | `ShoplineAsiaPaging.java:58`, `ShoplineAsiaWebhookOperations.java:77` | Q 13; Live SA-11 |

### 4.5 Requests a platform cannot take

| # | Difference | Where | Outcome |
| - | - | - | - |
| 23 | The exception for a restricted case: `UnsupportedCapabilityException` on SHOPLINE Asia for `options`, `lines` and three topics; `ValidationException` on Cafe24 for a second variant and on SHOPLINE global for a line without a quantity | `ShoplineAsiaProductOperations.java:83`, `ShoplineAsiaFulfillmentOperations.java:68`, `ShoplineAsiaWebhookOperations.java:108`, `Cafe24CommerceClient.java:327`, `ShoplineGlobalFulfillments.java:122` | Q 4 |
| 24 | A price in another currency than the store's: refused on SHOPLINE global, SHOPLINE Asia and Cafe24; sent without the currency on Shopify | `ShopifyVariantOperations.java:117`, `ShoplineGlobalContext.java:100`, `Cafe24CommerceClient.java:256` | Declared; Q 5 |
| 25 | A fulfillment line without a quantity: the rest of the line on Shopify, refused on SHOPLINE global, the only form on Cafe24 (a quantity is refused), no lines at all on SHOPLINE Asia | `ShopifyFulfillmentOperations.java:109`, `ShoplineGlobalFulfillments.java:122`, `Cafe24CommerceClient.java:746`, `ShoplineAsiaFulfillmentOperations.java:68` | Declared; Q 15 |
| 26 | A product with several variants in one request: Shopify and SHOPLINE global; one variant on SHOPLINE Asia (required, with a price) and Cafe24 | `ShoplineAsiaProductOperations.java:94`, `Cafe24CommerceClient.java:326` | Declared; Q 9 |
| 27 | `fullName`: Shopify refuses it unless it equals the two names joined; SHOPLINE global refuses it alone; SHOPLINE Asia takes it or joins the two | `ShopifyCustomerOperations.java:109`, `ShoplineGlobalCustomers.java:134`, `ShoplineAsiaCustomerOperations.java:153` | Declared; Q 15 |
| 28 | Cafe24: operations that take only IDs work on shop 1 | `Cafe24CommerceClient.java:225`, `:281` | Q 6 |

### 4.6 Values

| # | Difference | Where | Outcome |
| - | - | - | - |
| 29 | Statuses that read as the fallback or are never returned. `OrderStatus.CLOSED`: only Shopify and SHOPLINE Asia. `UNKNOWN` order status: never on Shopify, any undocumented value on the others. `PaymentStatus`: Cafe24 knows only PAID, PARTIALLY_PAID, PENDING; SHOPLINE global never VOIDED. Order `FulfillmentStatus.UNKNOWN`: Shopify `RESTOCKED` and `FULFILLMENT_NOT_REQUIRED`; Cafe24 an unknown item code. A cancelled shipment: `UNKNOWN` on all. `ProductStatus`: Shopify `UNLISTED`→UNKNOWN; SHOPLINE Asia `hidden`→DRAFT; Cafe24 never ARCHIVED | `ShopifyMapping.java:58`, `ShoplineGlobalStatuses.java`, `ShoplineAsiaStatuses.java`, `Cafe24OrderStatuses.java` | Design 5.4, 5.6, 5.7; Q 3 |
| 30 | `Order.total` and a line's `total` are each platform's nearest field; whether they are before or after an edit or a refund is not confirmed | `ShopifyMapping.java:164`, `:277`, `ShoplineGlobalOrderMapper.java:52`, `:86`, `Cafe24Mapping.java:161`, `:178` | Q 8 |
| 31 | Time and money. Every time is an `Instant`; Cafe24 reads a date without an offset as Seoul time and sends search dates in Seoul time, rounded inward to whole seconds. SHOPLINE Asia's store time zone is a guess by country. No adapter rounds an amount: the scale is the platform's (`699.95`, `1000`, `11000.00`). The default locale is `en` or `pt-BR` on Shopify, the raw `language` on SHOPLINE global, a normalised tag on SHOPLINE Asia, `ko-KR` from `ko_KR` on Cafe24 | `Cafe24Mapping.java:255`, `Cafe24OrderWindow.java:24`, `:66`, `ShoplineAsiaStoreFacts.java:29`, `:44`, `ShoplineGlobalCommerceClient.java:89`, `Cafe24Mapping.java:237` | Q 11; Live |
| 32 | An update with an absent field leaves it on all four (Kit: `product-update`, `variant-update`, `customer-create-update-delete`). An empty tag list removes all tags on all four; SHOPLINE Asia sends `""` for it, unconfirmed. An SHOPLINE Asia update of a text in one language may drop the others | `ShoplineAsiaProductOperations.java:165` | Kit; Q 14; Live SA-14 |

Checked and consistent, so not findings: extensions of another platform are ignored and reported (Kit); the
capability check comes before validation (Kit); no adapter retries; only Shopify's two inventory writes are
sent again after an HTTP 5xx, because only they have an idempotency key (declared in every writing operation's
Javadoc); `unwrap` of an unknown type names the types the platform has.

## 5. What was fixed

Each fix has a test that failed before the change and passes after it.

| Fix | Test, failing first | The failure before the change |
| - | - | - |
| SHOPLINE global orders (finding 1): the list and `get` ask once for each of the six combinations of `fulfillment_status` and `hidden_order`. The cursor names the part and holds SHOPLINE's `page_info`; an empty part is passed over in the same call. `get` costs one request for an unshipped order and up to six otherwise | `ShoplineGlobalAdapterTest.anUnfilteredOrderListReadsTheOrdersOfEveryShipmentStateArchivedOrNot`, `.anOrderThatIsShippedAndArchivedIsFoundByItsId`, `.anOrderInTheFirstStateIsFoundWithOneRequestAndAMissingOneIsEmptyAfterSix` | 3 of "15 tests completed, 4 failed": one order instead of three; `AssertionError at ShoplineGlobalAdapterTest.java:302` (the order was not found) |
| SHOPLINE global products (finding 2): the first page sends `combined_listing_role=parent,child,no_role` | `ShoplineGlobalAdapterTest.anUnfilteredProductListAsksForTheParentsOfCombinedListingsToo` | the fourth of those four failures: the parameter was not sent |
| Shopify products (finding 3): every list sends `query: "status:active,archived,draft,unlisted"` | `ShopifyAdapterWireTest.aProductListNamesEveryStatusSoThatDraftAndArchivedProductsAreListedToo` | `AssertionError at ShopifyAdapterWireTest.java:241` |
| Shopify cancel reason (finding 14): a text that is none of the six names is sent as `OTHER` with the text as `staffNote` (at most 255 characters, else a `ValidationException`) | `ShopifyAdapterWireTest.aCancelReasonThatIsNoneOfShopifysNamesIsSentAsOtherWithTheTextAsTheStaffNote`; `.aCancelReasonLongerThanAStaffNoteIsRefusedBeforeAnyRequest` guards the limit | `ValidationException at ShopifyAdapterWireTest.java:210` ("17 tests completed, 2 failed") |
| SHOPLINE global webhooks (finding 11): a null address or topic is a `ValidationException` | two lines added to `ShoplineGlobalAdapterTest.whatShoplineGlobalCannotTakeIsRefusedBeforeAnyRequest` | `AssertionError at ShoplineGlobalAdapterTest.java:201` (a `NullPointerException` instead) |
| Capability notes (section 3) | read by `CapabilityContract` on every platform | no test failed: the notes were missing, not wrong |

The three list fixes are safe whether or not the documented defaults are real: they name the values instead of
relying on the default. What they cost when the defaults are not real is the first block of `52` (SG-9, SG-10,
SH-13): one constant each takes them back.

Fixtures changed with the fixes: 14 order requests and 5 product requests of SHOPLINE global gained the new
query parameters, `error-get-missing-order` of SHOPLINE global grew from one pair to six, and 7 product list
requests of Shopify gained the `query` variable. No existing response fixture changed.

Three existing tests were adapted to the new requests, without losing an assertion:
`ShoplineGlobalAdapterTest.aRequestForTheNextPageOfOrdersCarriesTheCursorAndNoFilter` (five more empty answers,
and it now also asserts that a later part gets the filters of the query again),
`.theCallersExampleOfTheReport` (five more empty answers; the caller's code is unchanged), and
`.whatShoplineGlobalCannotTakeIsRefusedBeforeAnyRequest` (two more refusals).

## 6. What was added to the contract kit

`ErrorContract.getOfAMissingVariantOfAnExistingProductIsEmpty`, scenario `error-get-missing-variant`:
`variants().get(seeded product, an ID no variant has)` completes empty. `VariantOperations` already said so and
report `25` named the gap ("none reaches a missing variant"). All four adapters passed it without a change.

- `ContractBackend.Seed` has the new constant `VARIANT`; the six backends answer it.
- Fixtures: Shopify one pair (`productVariant` answers `null`); SHOPLINE global, SHOPLINE Asia and Cafe24 two
  pairs each (the store read and the seeded product of `variant-list-get`). The Cafe24 pairs are also a
  scenario of `cafe24/spec/tools/contract_fixtures.py`; they were written by hand as copies of what the script
  writes, because this Task may run only scripts under its scratch directory.
- `ContractKitDetectsViolationsTest.getOfAMissingVariantThatFailsOrAnswersWithAnotherVariantIsCaught` shows that
  the scenario fails for an adapter that raises an error and for one that answers with another variant.

Not added, because each needs a decision first: what `inventory().get` of a missing variant does (question 10),
whether a cancellation refunds (1), the order of a list (2), the exception of a restricted case (4).

## 7. Tests that bounded elapsed wall-clock time

Found by searching the test sources of every module for `nanoTime`, `currentTimeMillis`, `Instant.now`,
`Duration.between`, `isLessThan`, `isCloseTo`, `isBetween`, `atMost`, `Thread.sleep` and `verify(Duration)`.
No bound was raised.

| Test | What it bounded | How it runs now | What it still proves |
| - | - | - | - |
| `ShoplineAsiaTest.throttlesPerStore` | 21 calls in under 900 ms | The entry class takes the throttles' clock (`ShoplineAsia.create(app, runtime, baseUrl, nanoTime)`, package-private). The clock stands still; the other store's call completes in virtual time without the time being moved; the first store's 21st call completes only after exactly one virtual second | One throttle per store. It also shows now that the first store's throttle did hold its call, which the old test could not |
| `ShopifyThrottleTest`: `theCostBucketIsUnknownUntilAResponseDescribesIt`, `aReservationWaitsUntilTheBucketOfTheLastResponseHoldsTheCost`, `aResponseWithoutCostDataChangesNothing` | under 200 ms twice; at least 400 and 300 ms | `ShopifyCostThrottle(LongSupplier nanoTime)`; the clock is the virtual-time scheduler's | No wait without cost data; a wait of exactly 500 ms and 400 ms |
| `ShoplineGlobalThrottleTest`: `aBurstOf40PassesAtOnceAndTheNextCallsPassAt4PerSecond`, `everyStoreHasItsOwnBucket` | under 200 ms twice; between 1,500 and 2,600 ms | `ShoplineGlobalThrottle(store, nanoTime)` on the new clock parameter of the core's `LeakyBucketThrottle` | The burst needs no time; 8 more permits take exactly 2,000 ms; a busy store does not delay another |
| `ShoplineAsiaThrottleTest`: `holdsTheTwentyFirstCall`, `opensAgainAfterTheWindow`, `queuesBurstsSecondBySecond` (their helper `passAtOnce`) | each call verified within 200 ms | The calls run in virtual time, where a call that had to wait would never complete | "At once" |
| `LeakyBucketThrottleTest.failsAtDeadlineWhenBucketIsEmptiedWhileWaiting` | a `Thread.sleep(500)` that had to end within a wait of 1,000 ms | Virtual time on the bucket's clock: the update comes at 500 ms, the failure at exactly 1,000 ms | The same failure, at the deadline |
| `LeakyBucketThrottleTest.waitsForPermitWithinDeadline` | a lower bound of 150 ms on a real wait | Virtual time: exactly 200 ms | The wait |
| `Cafe24TokenRotationTest.theNewRefreshTokenIsStoredBeforeTheNewAccessTokenIsUsed` | the stored expiries within 10 s of the test's clock | `Cafe24.create(.., clock)` now gives its clock to the token endpoint too; the test's clock stands still | The expiries are exactly two hours and fourteen days after the response |
| `ShopifyAuthTest`: `theAuthorizationCodeIsExchangedForAnExpiringTokenThatIsSaved`, `clientCredentialsGiveATokenWithoutRefreshTokenThatIsAskedForAgain` | expiries within one minute of the test's clock | `Shopify.create(app, runtime, baseUrl, clock)` (package-private) and `MockShopify(clientCredentials, clock)` | Exactly one hour, ninety days and 86,399 seconds |
| `ShoplineGlobalAuthTest`: `theCallbackIsExchangedWithASignedTokenRequestAndTheTokenIsSaved`, and the timestamps of `anInstallRequestIsVerifiedBySignatureTimestampAndAppKey` | the `timestamp` header within 60 s of the test's clock | `ShoplineGlobalAuth` takes a `Clock`; the test's stands still | The header is exactly the clock's time; a timestamp 11 minutes old is refused |

Production code changed for this: `LeakyBucketThrottle` (a constructor with the clock; the bucket now counts on
`nanoTime` only), `ShopifyCostThrottle`, `ShoplineGlobalThrottle`, `ShoplineAsiaThrottle` (the constructor is
public), `ShoplineGlobalAuth` and `ShopifyAuth` (a public constructor with the clock), and the four entry
classes (a package-private `create` with the clock; Cafe24 had one).

Left as they are, with the reason:

- **Lower bounds on a real wait** (they cannot fail on a slow machine): `ShopifyReplayTest` (five tests,
  450 to 950 ms), `ShopifyAdminClientTest.aThrottledResponseIsSentAgain` (400 ms),
  `Cafe24ThrottleTest` (300 ms), `RestInvokerTest` (950 ms).
- **Limits that only stop a hanging test**: `block(TIMEOUT)` and `verify(Duration.ofSeconds(5))` of 5 to 30
  seconds everywhere, `MockWebServer.takeRequest(5 s)`, and Awaitility's `atMost(5 s)` in
  `SessionCleanupSchedulingTest`, which waits for the store's own scheduler thread: that thread is what the
  test is about.
- **Not this Task's to edit**: `spring-boot-starter`'s `ShopifySessionSchedulingTest` has two Awaitility waits
  of the same kind (5 s).
- The two `build-logic` tests that measure time write it into a report and assert nothing about it.

## 8. Evidence

`./gradlew clean build integrationTest --rerun-tasks` ran five times.

| Run | Commit | Result |
| - | - | - |
| 1 | the kit scenario's commit | **FAILED**: `ShopifyAdminClientTest.aThrottledResponseIsSentAgain`, "expected: 2 but was: 3" requests |
| 2 | the same | BUILD SUCCESSFUL in 1m 36s |
| 3, 4, 5 | the last commit of code | BUILD SUCCESSFUL in 1m 38s, 1m 39s, 1m 45s; 100 tasks executed each; no failed test |

**The failure of run 1 is not explained.** The test enqueues a throttled answer and a product, expects two
requests and counted three, while the call returned the product. It ran before any virtual-time test of its
JVM, on a mock server and a runtime of its own, and nothing this Task changed is on its path. The retry rule
sends one more request, not two; a third request that the client waited for would have hung, because the mock
server has no third answer. So one request was abandoned by its sender. The likeliest sender is Reactor Netty,
which sends a request again when a pooled connection fails; why it would here is not known. The failed
assertion now lists the requests that arrived (`MockShopify.describeRecordedRequests`): each with its number on
its connection, which tells a second copy on a new connection from anything else. The test asserts no upper
bound on time, and it did not fail again in four runs.

Test counts, from the result files of run 5:

| Module, task | Before (`4864095`) | After | Skipped | Why |
| - | - | - | - | - |
| `core` `test` | 256 | 260 | 2 | the new scenario on the fake (2 profiles) and on the sample platform, 1 kit test |
| `shopify` `test` | 144 | 148 | 2 | 3 wire tests, 1 scenario |
| `shopline-global` `test` | 139 | 144 | 2 | 4 adapter tests, 1 scenario |
| `shopline-asia` `test` | 125 | 126 | 2 | 1 scenario |
| `cafe24` `test` | 108 | 109 | 0 | 1 scenario |
| `spring-boot-starter` `test` | 31 | 31 | 0 | not touched |
| `build-logic` `test` with its fixtures | 38 + 12 + 11 | 61 | 0 | unchanged |
| `openapi-client-test` `test` | 8 | 8 | 0 | unchanged |
| every `integrationTest` | 0 | 0 | 0 | no test has the tag |

No count is lower. The 8 skips are the kit's assumption about required extensions, as before. No test was
deleted or disabled. Sixteen tests were rewritten in place (section 7) and three adapted (section 5).

## 9. For the other Tasks

- **Starter** (`spring-boot-starter/**` was not touched): `ShopifySessionSchedulingTest` has two waits of five
  seconds on a real scheduler (section 7). Nothing in this Task changes a public signature the starter uses:
  the new `create` overloads are package-private, and the new constructors are additions.
- **Live Tasks:** `52`, section 6, has the order of the first hour.
- **Whoever regenerates the Cafe24 fixtures:** `contract_fixtures.py` has the new scenario; its output should
  equal the four files written by hand.

## 10. Deviations and limits of this review

| What | Why |
| - | - |
| The adapter reports `40` to `44` were not corrected; their statements about the SHOPLINE global order requests, the Shopify product list and the cancel reason are older than the code | This report and design section 5 are the current ones |
| Design section 5 marks a cell with ° when it rests on documentation beyond a name the compiler checks. No cell is verified live, marked or not | The Task asked to mark what "still rests on documentation only"; taken literally that is every cell |
| `SLICES`, `EVERY_COMBINED_LISTING_ROLE` and `EVERY_STATUS` were built on documented defaults that no store confirmed | The Task named silent omission a defect to fix from the documentation; each is one constant to take back |
| `ContractBackend.Seed` gained a constant, which every backend must answer | A missing variant needs a well-formed ID per platform |
| Two commands of this Task used `&&` or a pipe to `grep`, which the working rules do not list | Noticed after the first; later commands follow the rules |
| The owner's knowledge base was not used: `~/kb/projects/ryan-shopify-connector-java.md` does not exist, and `~/kb/decisions` and `~/kb/domains` were not searched | The repository's remote name could not be read and a search needs a shell command that the working rules of this Task do not list |
