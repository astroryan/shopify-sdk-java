# 51 — Questions for the owner

Written on 2026-12-09 by Task `X1`. These are the open questions of reports `25`, `40`, `42`, `43` and `44` and
of the cross-platform review (`50`), merged where several platforms ask the same thing. They are ordered by how
much a caller of the unified API is affected. Each can be answered with the letter of an option. Nothing here
is built: where the right behaviour is a product decision, the code still does what the row "Today" says.

Short names: SH = Shopify, SG = SHOPLINE global, SA = SHOPLINE Asia, C24 = Cafe24.

## 1. Does cancelling an order refund the payment?

- **Today:** SH no refund. SG the platform's default for the payment channel (PayPal: refunded to the original
  payment; any other: marked as refunded by hand). SA refunded (the platform's default). C24 no refund at the
  payment gateway. Restock without a value: SH, SG, C24 do not restock; SA always restocks.
- **Options:** (a) leave it, as the capability notes now say. (b) Never refund unless asked: add
  `CancelOrder.refund` (unset = no refund) and send the explicit "no" on SG and SA. (c) As (b), but unset =
  the platform's default.
- **Recommended: (b).** The same call must not move money on two platforms and not on the other two; a caller
  who wants the refund says so once.
- **Code:** (a) none. (b) one field in `core` `CancelOrder`; SH `refund: true`, SG `refund_type`, SA
  `refund_order`, C24 `payment_gateway_cancel = T`; four fixtures; one kit assertion. (c) the same without the
  explicit "no". Reports: 43 question 2, 44 question 4, 42 item 17.

## 2. What does an order list without a filter promise: how far back, in what order?

- **Today:** SH every status, oldest first, and only the last 60 days unless the app has `read_all_orders`. SG
  every order since the review's fix, in six parts by shipment and archive state, not sorted across them. SA
  newest first. C24 newest three months first, then back to 2003 with one count request per three months
  (about 96 requests after the oldest order).
- **Options:** (a) leave it. (b) Promise "newest first" where the platform can sort (SH `sortKey: CREATED_AT,
  reverse`; SG `sort_condition` inside each part; SA and C24 as they are) and keep "everything". (c) As (b), and
  let the C24 app name the mall's opening date so that the walk stops there. (d) Require `createdAfter` on C24.
- **Recommended: (c).** One order of results lets a caller show "the latest orders" with the same code; the
  date removes most of the 96 requests without changing the unified API.
- **Code:** (b) two lines in SH, one in SG, fixtures of the order lists. (c) also `Cafe24App.ordersSince`.
  (d) a refusal in C24 and a query with a date in the kit's `order-list`. Reports: 44 question 2, 40 question 1.

## 3. What is a closed order, and must `status` be filterable everywhere?

- **Today:** `CLOSED` is returned by SH (closed) and SA (`completed`), never by SG and C24. The `status` filter:
  SH and SA all three values; SG `OPEN` and `CANCELLED` (`CLOSED` is refused); C24 refuses the filter. SG's
  archived orders read as `OPEN` or `CANCELLED`.
- **Options:** (a) leave it. (b) SG: an archived order is `CLOSED`, and the `CLOSED` filter asks for the
  archived orders. (c) C24: accept `CANCELLED` as "at least one item has a cancellation code", which is not
  the same as "the order is cancelled".
- **Recommended: (b), not (c).** (b) is the nearest meaning and makes SG's list unrestricted; (c) would return
  partly cancelled orders as cancelled.
- **Code:** (b) the part of the list an order came from decides its status in `ShoplineGlobalOrderMapper`, and
  `ShoplineGlobalStatuses.orderFilter` maps `CLOSED`; it needs live item SG-9 first. Reports: 42 question 2,
  44 question 3.

## 4. Which exception does a caller get for a value the platform cannot take?

- **Today:** a common field the platform cannot take is a `ValidationException` on every platform (a
  `locationId` where there are no locations, `notifyCustomer = true`, `restock = false`). But SA answers
  `options` on a product, `lines` on a fulfillment and three webhook topics with
  `UnsupportedCapabilityException`, while C24 answers "more than one variant" and SG "a line without a
  quantity" with `ValidationException`. Guide `27` and design 6.2 each support one of the two.
- **Options:** (a) leave it. (b) One rule: `UnsupportedCapabilityException` only for a whole operation or a
  filter; every value of a request is a `ValidationException` with the field. (c) The reverse for restricted cases.
- **Recommended: (b).** A caller can then tell "do not call this here" from "change this field" by the type.
- **Code:** (b) three throws in SA, two of its tests. (c) about ten throws in SG, C24 and SH. Report: 43 deviation 13.

## 5. Should Shopify refuse a price in another currency than the store's?

- **Today:** SG, SA and C24 read the store's currency once and refuse another one before the write. SH sends
  the amount without the currency and does not check: `Money.of("39000", "KRW")` becomes 39,000 in the store's
  currency.
- **Options:** (a) leave it (the capability note says it). (b) SH reads the shop's currency once per store and refuses.
- **Recommended: (b).** A silent change of currency is the worst failure a price can have.
- **Code:** (b) a per-store value in `ShopifyAdapter`, one more request per store and entry object, the first
  request of four fixtures.

## 6. How does a caller reach another shop of a Cafe24 mall on operations that take only IDs?

- **Today:** `get`, `delete`, the variant and inventory reads, `fulfillments().list` and `storeInfo()` always
  work on shop 1. Requests and queries take `Cafe24Shop.of(n)`.
- **Options:** (a) leave it; other shops through the native client. (b) `cafe24.adapter(shopNo)`: a client
  bound to one shop. (c) Overloads with a scope on every ID-only operation of the unified API.
- **Recommended: (b).** It solves it for Cafe24 without growing the API of four platforms.
- **Code:** (b) one field in `Cafe24Adapter` and `Cafe24CommerceClient`. (c) nine new methods in `core` and in
  four adapters. Reports: 25 deviation 2, 44 question 1.

## 7. When the caller does not say `notifyCustomer`, does the customer get a message?

- **Today:** unset means the platform's default, which differs and is partly unknown (SH: no message on a
  cancellation; SG and SA: not documented). SA also sends its welcome message for every customer the SDK creates.
- **Options:** (a) leave it. (b) Unset = no message: send the explicit "no" where the platform has a switch, and
  switch the SA welcome message off unless an extension field asks for it.
- **Recommended: (b).** An integration that syncs data must not write to customers by accident.
- **Code:** (b) about six request fields in SG, SA and SH; `ShoplineAsiaCustomer.sendWelcome`. Report: 43 question 8.

## 8. Which amount is `Order.total`, and what is a line's `total`?

- **Today:** SH `totalPriceSet` and `discountedTotalSet`; SG `current_total_price` and price × quantity less the
  line's discount allocations (computed); SA `total`; C24 `actual_order_amount.payment_amount` and the item's
  `payment_amount`. Whether each is before or after an edit or a refund is not confirmed anywhere.
- **Options:** (a) "what the customer owes or paid now", after edits and refunds. (b) "what was ordered",
  before them. (c) Leave each platform's nearest field.
- **Recommended: (a), decided after live items SG-13 and C-14.** It is what three of the four fields mean by
  their names; SH would select `currentTotalPriceSet`.
- **Code:** (a) one selection in SH. (b) other fields on SG and C24. Reports: 42 question 6, 44 section 5.

## 9. May a product with several variants be created by a sequence of writes?

- **Today:** SH and SG create product and variants in one request. SA creates a product with one variant and no
  options; C24 with at most one variant (it makes variants from options). More is refused before any request.
- **Options:** (a) leave it. (b) Emulate: create the product, then one write per variant. Not atomic: a failure
  leaves a product with some of its variants.
- **Recommended: (a).** The rule "no operation is a sequence of writes" is worth more than the convenience;
  `variants().create` and `variants().update` already do it one by one.
- **Code:** (b) about 150 lines in SA and C24 and a new rule for half-created products. Reports: 43 question 4,
  44 question 5.

## 10. A read of something below a missing parent: empty, or `NOT_FOUND`?

- **Today:** `inventory().get` of a variant that does not exist fails with `NOT_FOUND` on SH, SA and C24 and
  completes empty on SG. `variants().list` and `fulfillments().list` of a missing product or order fail with
  `NOT_FOUND` on the platforms whose answer is known. The written rule says only "`get` completes empty".
- **Options:** (a) `get` of one resource is empty; a list or the levels below a missing parent fail with
  `NOT_FOUND`. (b) Everything named `get` is empty.
- **Recommended: (a).** An empty list of levels cannot be told from "stocked nowhere".
- **Code:** (a) one line in `ShoplineGlobalInventory`, one sentence in `CommerceClient`, one kit scenario. (b)
  three adapters.

## 11. What is the time zone of a SHOPLINE Asia store?

- **Today:** the API has none. The adapter reports the zone of the store's country for ten countries and UTC
  for the rest: a guess that is wrong without a sign for a merchant in another zone.
- **Options:** (a) keep the guess. (b) `null` unless the application configures a zone; the kit then allows
  `null`. (c) A required zone in `ShoplineAsiaApp`.
- **Recommended: (b).** A value the platform does not have should not look like one it has.
- **Code:** (b) one property, `StoreInfo.timeZone` nullable in the kit's `StoreContract`. Report: 43 question 1.

## 12. Is stock per warehouse wanted on SHOPLINE Asia?

- **Today:** one level without a location, the total; a `locationId` is refused. The two native stock operations
  cannot be bound safely from the documentation.
- **Options:** (a) leave it. (b) Build it after a store shows the real shapes.
- **Recommended: (b), after the live check.** **Code:** an override of two schemas and about 80 lines.
  Report: 43 question 3.

## 13. May SHOPLINE Asia page by `page` where `previous_id` does not work?

- **Today:** every list uses `previous_id`. On products and warehouses that is a beta opened per store: a store
  without it can list one page and then fails with kind `UNSUPPORTED`. The webhook list has no `previous_id` at
  all and stops at 49 webhooks.
- **Options:** (a) leave it. (b) Use `page` for the webhook list and for products and warehouses, where the
  platform does not remove it in 2027.
- **Recommended: (b) for webhooks now, for products after live item SA-11.**
- **Code:** `OffsetCursor` instead of the ID cursor in two lists. Reports: 43 questions 5 and 6.

## 14. How many requests the caller does not see may one unified call cost?

- **Today:** the first call of a store reads the currency (SG, C24) or the default language (SA) once. SG reads
  an order with one to six requests and inventory with two. An SA update of a text may drop the other
  languages, which only a read before the write would prevent.
- **Options:** (a) accept them and say so in the Javadoc (done). (b) Take currency and language from
  configuration. (c) Cache the variant-to-inventory-item map in SG.
- **Recommended: (a).** The reads are one per store; (c) keeps state that a deleted variant leaves behind. The
  SA read before a write only if live item SA-14 shows that languages are dropped.
- **Code:** (b) two properties per platform. Reports: 42 questions 4 and 7, 43 question 7.

## 15. Small decisions

One line each; the recommendation is what the code does today unless it says otherwise.

| Topic | Recommendation | Report |
| - | - | - |
| A cancelled shipment reads as `FulfillmentStatus.UNKNOWN`, with the raw value in the extension | Keep; a fifth enum only if a caller needs it | 25 deviation 6 |
| Shopify lists 20 products or orders a page so that variants and lines fit the cost limit | Keep; a lighter list is a new operation | 40 question 3 |
| `ProductVariant.barcode` and `CustomerInput.addresses` are deprecated in 2026-10 and used | Keep until the next API version is generated | 40 question 4 |
| The renamed `commerce.shopify.*` properties break old configurations silently | The starter logs a hint for a legacy `shopify.*` property (the starter Task) | 40 question 5 |
| The changelog of 2.0 with every removed method is not written | Write it before the release; it is nobody's file yet | 40 question 2 |
| Lombok stays in five Shopify session classes | Remove it with the next change of those classes | 40 question 6 |
| SG's adapter is one public class in `adapter/`; the other platforms' are package-private in the root package | Move SG's to the root package, as guide `27` says | 42 question 5 |
| A refused Storefront mutation of SG is not an exception | Keep; a list of payload fields in the plugin when the Storefront client is used | 42 question 8 |
| `fullName` alone is refused where the platform stores two names (SH, SG) | Keep; splitting a name guesses | 42 question 9 |
| A fulfillment line without a quantity ships the rest of the line on SH, is refused on SG, and is the only form C24 takes: no request with lines works on all three | Let SG send the line without a quantity if live item SG-18 shows that the platform accepts it | 50 finding 25 |
| An SA webhook with several topics lists as several subscriptions with one ID | Keep | 43 G3 |
| A limit that shows only in an answer (50 SA webhooks) is a plain `UNSUPPORTED` exception | Say so in the Javadoc of `UnsupportedCapabilityException` | 43 G2 |
| The Cafe24 fixtures are written by a script | Keep; the script is the single source | 44 question 6 |
| A coverage gate would count 1,633 generated files of Cafe24 | Exclude generated packages when the gate is switched on | 44 question 7 |
