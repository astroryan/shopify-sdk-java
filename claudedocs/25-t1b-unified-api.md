# 25 — T1b: the unified API, extensions, paging and the contract kit

Written on 2026-12-09 on branch `astroryan/mc-t1b-unified-api`, on top of `06bf7da`. The work is committed on
that branch. Nothing was pushed, merged or published.

Result: the core has the unified API (`api`), its model (`model`), the extension mechanism (`extension`),
paging (`paging`) and the contract kit (test fixtures) with a fake in-memory adapter. `./gradlew build
integrationTest` passes: core 144 unit tests (142 passed, 2 skipped by design, section 5), shopify 142,
starter 18, shopify integration 125. **Nothing here was checked against a real store** (section 8).

## 1. Domains and operations as built

All in `io.github.astroryan.commerce.api`. `Mono` for one result, `Flux` for several.

| Domain (`CommerceClient` method) | Operation | Returns | Capability |
| - | - | - | - |
| `products()` | `get(productId)` | `Mono<Product>`, empty when missing | `PRODUCT_GET` |
| | `list(ProductQuery)` / `listAll(ProductQuery)` | `Mono<Page<Product>>` / `Flux<Product>` | `PRODUCT_LIST` |
| | `create(CreateProduct)` | `Mono<Product>` | `PRODUCT_CREATE` |
| | `update(productId, UpdateProduct)` | `Mono<Product>` | `PRODUCT_UPDATE` |
| | `delete(productId)` | `Mono<Void>` | `PRODUCT_DELETE` |
| `variants()` | `list(productId)` | `Flux<Variant>` | `VARIANT_LIST` |
| | `get(productId, variantId)` | `Mono<Variant>`, empty when missing | `VARIANT_GET` |
| | `create(productId, CreateVariant)` | `Mono<Variant>` | `VARIANT_CREATE` |
| | `update(productId, variantId, UpdateVariant)` | `Mono<Variant>` | `VARIANT_UPDATE` |
| | `delete(productId, variantId)` | `Mono<Void>` | `VARIANT_DELETE` |
| `inventory()` | `get(productId, variantId)` | `Flux<InventoryLevel>`, one per location | `INVENTORY_GET` |
| | `set(productId, variantId, SetInventory)` | `Mono<InventoryLevel>` | `INVENTORY_SET` |
| | `adjust(productId, variantId, AdjustInventory)` | `Mono<InventoryLevel>` | `INVENTORY_ADJUST` |
| | `locations()` | `Flux<Location>` | `LOCATION_LIST` |
| `orders()` | `get(orderId)` | `Mono<Order>`, empty when missing | `ORDER_GET` |
| | `list(OrderQuery)` / `listAll(OrderQuery)` | `Mono<Page<Order>>` / `Flux<Order>` | `ORDER_LIST` |
| | `cancel(orderId, CancelOrder)` | `Mono<Order>` | `ORDER_CANCEL` |
| `fulfillments()` | `list(orderId)` | `Flux<Fulfillment>` | `FULFILLMENT_LIST` |
| | `create(orderId, CreateFulfillment)` | `Mono<Fulfillment>` | `FULFILLMENT_CREATE` |
| | `updateTracking(orderId, fulfillmentId, UpdateTracking)` | `Mono<Fulfillment>` | `FULFILLMENT_UPDATE_TRACKING` |
| `customers()` | `get(customerId)` | `Mono<Customer>`, empty when missing | `CUSTOMER_GET` |
| | `list(CustomerQuery)` / `listAll(CustomerQuery)` | `Mono<Page<Customer>>` / `Flux<Customer>` | `CUSTOMER_LIST` |
| | `create(CreateCustomer)` | `Mono<Customer>` | `CUSTOMER_CREATE` |
| | `update(customerId, UpdateCustomer)` | `Mono<Customer>` | `CUSTOMER_UPDATE` |
| | `delete(customerId)` | `Mono<Void>` | `CUSTOMER_DELETE` |
| `webhooks()` | `list()` | `Flux<WebhookSubscription>` | `WEBHOOK_LIST` |
| | `subscribe(WebhookTopic, URI)` | `Mono<WebhookSubscription>` | `WEBHOOK_SUBSCRIBE` |
| | `unsubscribe(subscriptionId)` | `Mono<Void>` | `WEBHOOK_UNSUBSCRIBE` |
| `storeInfo()` | `get()` | `Mono<StoreInfo>` | `STORE_GET` |

`CommerceClient` also has `store()`, `capabilities()` and `unwrap(Class)`. `listAll` is a default method built on
`list` and `Pages.all`; an adapter implements `list` only. `Capability` has 29 constants, one per row above.

The rules every adapter follows are the Javadoc of `CommerceClient`. In the order an operation applies them:
capability (unsupported → `UnsupportedCapabilityException`, nothing sent) → extensions and validation (foreign
extension ignored and reported; missing required extension field or a common field the platform cannot take →
`ValidationException`, nothing sent; unsupported filter → `UnsupportedCapabilityException` naming the filter) →
request → answer (`get` of a missing resource is empty, every other operation fails with `NOT_FOUND`).

## 2. Types

**`model`** (records; an entity's lists are never null; all JSON-readable with the SDK mapper)

| Kind | Types |
| - | - |
| Entities with `store()`, `extensions()` and `extension(Class)`; builder and `toBuilder()` | `Product`, `Variant`, `Order`, `Fulfillment`, `Customer` |
| Entities with `extensions()` and `extension(Class)` | `OrderLine` (builder), `InventoryLevel` |
| Values | `Money(amount, currency)` with `Money.of("39000", "KRW")`, `Address` (builder), `Image`, `ProductOption`, `OptionValue`, `Location`, `FulfillmentLine(orderLineId, quantity)`, `StoreInfo(name, domain, currency, timeZone, defaultLocale)`, `WebhookSubscription(id, topic, platformTopic, address)` |
| Requests (builder; `extension(...)` typed by entity; `scope(...)`) | `CreateProduct`, `UpdateProduct`, `CreateVariant`, `UpdateVariant`, `SetInventory`, `AdjustInventory`, `CreateFulfillment`, `UpdateTracking`, `CreateCustomer`, `UpdateCustomer` |
| Requests with `scope(...)` only | `CancelOrder(reason, restock, notifyCustomer)` |
| Queries (builder, `scope(...)`, `withCursor`) | `ProductQuery(pageSize, cursor)`, `CustomerQuery(pageSize, cursor)`, `OrderQuery(createdAfter, createdBefore, updatedAfter, updatedBefore, status, pageSize, cursor)` |
| Enums, each with `UNKNOWN` | `ProductStatus`, `OrderStatus`, `PaymentStatus`, `FulfillmentStatus`, `WebhookTopic` (13 topics of 5.9) |

The fields of `Product`, `Variant`, `Order`, `OrderLine`, `Customer`, `Fulfillment`, `InventoryLevel` and
`Address` are exactly those of design 5.4 to 5.8. On an update request a field that is not set (null) is left
unchanged; `UpdateProduct.tags` empty means "remove all".

**`api`**: `CommerceClient`, the eight `…Operations` interfaces, `Capability`, `Capabilities` (with
`Capabilities.builder()`: `supported(...)`, `limited(c, note)`, `requires(c, extensionClass, note)`,
`unsupported(c, note)`; `build()` fails when a capability has no row), `CapabilitySupport(supported(), note(),
requiredExtension(): Optional<Class>)`.

**`extension`**: `PlatformExtension` and the eight entity interfaces of 6.1; `Extensions<X>` (immutable, at most
one extension per platform; `with`, `get(Class)`, `select(target, type, ignored)`, `reportIgnored(target,
ignored)`, `fieldName(type, field)`); `OpaqueExtension(platform, json)`; `ExtensionTypes` (the `ServiceLoader`
interface of a platform module: `platform()`, `types()`).

**`paging`**: `Page<T>(items, nextCursor)`, `Pages.all(firstCursor, fetch)`, `OffsetCursor(position, windowStart,
windowEnd)` with `encode()` / `decode(String)`.

What an adapter does with an extension, in one place:

```java
Optional<Cafe24Product> ext = request.extensions().select(Platform.CAFE24, Cafe24Product.class, listener::onExtensionIgnored);
request.scope().select(Platform.CAFE24, Cafe24Shop.class, listener::onExtensionIgnored);
if (ext.map(Cafe24Product::supplyPrice).isEmpty())                // before any HTTP request
    throw /* ValidationException with FieldError */ (Extensions.fieldName(Cafe24Product.class, "supplyPrice"), …);
// A platform without an extension class for the entity: request.extensions().reportIgnored(platform, listener::onExtensionIgnored);
```

JSON: `"extensions": {"cafe24": {…}}` on entities and requests, `"scope": {"cafe24": {"shopNo": 2}}` on requests
and queries. The key is `Platform.key()`. A platform module lists its extension classes in
`META-INF/services/io.github.astroryan.commerce.extension.ExtensionTypes`; without it the value is read as
`OpaqueExtension` and written back unchanged. An extension class must be writable and readable by the SDK mapper
(a record works); `platform()` is not a JSON property.

## 3. The contract kit: how an adapter author uses it

The kit is `core/src/testFixtures`, package `io.github.astroryan.commerce.contract`. A platform module declares
`testImplementation testFixtures(project(':core'))`.

1. Implement `ContractBackend` once for the mock server (and once more for a live store).
2. `client(scenario)` starts a scenario and returns the adapter's `CommerceClient`; in mock mode `scenario` is the
   fixture directory `contract/<scenario>/` (design 8.3).
3. `sample(type)` returns a valid request with the platform's required extension, for `CreateProduct`,
   `CreateVariant`, `CreateCustomer`, `UpdateCustomer`, `CancelOrder`, `CreateFulfillment`, `UpdateTracking`, `URI`.
4. `seedId(Seed)` and `missingId(Seed)` name the resources of the store: `PRODUCT`, `CUSTOMER`, `ORDER`,
   `CANCELLABLE_ORDER`, `UNSHIPPED_ORDER`. The store holds 3 to 200 products.
5. `requestCount()` counts the requests the adapter sent; `ignoredExtensions()` lists what the listener was told.
6. `verifyRecordedRequests(scenario)` compares the sent requests with the fixtures (mock) or does nothing (live).
7. Write one subclass per contract class; each only returns the backend. `WebhookReceiveContract` takes a verifier
   and three deliveries instead of a backend.
8. Do not skip or weaken a scenario: an unsupported operation is handled by the scenario itself, from the
   adapter's capability table.

```java
class Cafe24ProductContractTest extends ProductContract {
    private final ContractBackend backend = new Cafe24MockBackend();   // MockWebServer + contract/<scenario>/
    @Override protected ContractBackend backend() { return backend; }
}
```

The contract classes and their scenarios (the name is the fixture directory):

| Class | Scenarios |
| - | - |
| `ProductContract` | `product-create-get-delete`, `product-update`, `product-list`, `product-create-foreign-extension`, `product-create-missing-extension` |
| `VariantContract` | `variant-list-get`, `variant-create-delete`, `variant-update` |
| `InventoryContract` | `inventory-get`, `inventory-set`, `inventory-adjust`, `inventory-locations` |
| `OrderContract` | `order-get`, `order-list`, `order-list-created-after`, `order-list-created-before`, `order-list-updated-after`, `order-list-updated-before`, `order-list-status`, `order-cancel` |
| `FulfillmentContract` | `fulfillment-list`, `fulfillment-create-update-tracking`, `fulfillment-create-missing-extension` |
| `CustomerContract` | `customer-get`, `customer-list`, `customer-create-update-delete` |
| `WebhookSubscriptionContract` | `webhook-subscribe-list-unsubscribe` |
| `StoreContract` | `store-get`, `store-client` (no request) |
| `PagingContract` | `paging-pages-and-list-all`, `paging-list-all-first-item`, `paging-oversized-page` (all on the product list, page size 2) |
| `ErrorContract` | `error-get-missing-product`, `error-get-missing-order`, `error-get-missing-customer`, `error-update-missing-product`, `error-delete-missing-product` |
| `CapabilityContract` | `capability-table`, `capability-unsupported` (no request) |
| `WebhookReceiveContract` | genuine delivery, unmapped topic, forged delivery (no backend) |

What the scenarios fix as "the same behaviour on every platform": an unsupported operation fails with
`UnsupportedCapabilityException` (kind `UNSUPPORTED`) and sends nothing, for every one of the 29 capabilities and
whatever the arguments; a returned entity has its ID, its store and extensions of its own platform only; a
product always shows at least one variant; an update changes only the fields that are set; `get` after `delete`
is empty; a foreign extension is ignored and reported; a missing required extension fails with
`ValidationException` whose field error starts with the extension's simple class name and a dot, and sends
nothing; each order filter is either applied (every returned order matches, bounds inclusive) or refused by name
with nothing sent; paging ends with a null cursor, has no duplicates, and `listAll` returns the same items in the
same order; a page size above the maximum is reduced; update and delete of a missing product fail with
`NOT_FOUND`; `unwrap` of an unknown type throws `IllegalArgumentException`.

The fake adapter is `contract.fake.FakeCommerceClient` with `FakeBackend`. It has two profiles, `FULL` and
`RESTRICTED` (required extension on product and fulfillment creation, no variant creation, no locations, two
order filters unsupported, no customer creation, no tracking update, no webhook management), so both the
scenarios and their refusal paths run. It is also a short reference for the order of steps in an adapter.

## 4. The caller's view

```java
// Create a product with platform extensions; the same request works on any platform
CreateProduct request = CreateProduct.builder()
        .title("Linen shirt")
        .descriptionHtml("<p>Washed linen.</p>")
        .status(ProductStatus.DRAFT)
        .variant(CreateVariant.builder().sku("LS-01").price(Money.of("39000", "KRW")).build())
        .extension(Cafe24Product.builder().supplyPrice(new BigDecimal("21000")).build())
        .extension(ShopifyProduct.builder().productType("Shirts").build())
        .scope(Cafe24Shop.of(2))                                   // a value of the call, not of the product
        .build();
Mono<Product> created = client.products().create(request);

// List orders page by page
OrderQuery query = OrderQuery.builder().createdAfter(since).pageSize(100).build();
Mono<Page<Order>> first = client.orders().list(query);
Mono<Page<Order>> second = first.filter(Page::hasNext)
        .flatMap(page -> client.orders().list(query.withCursor(page.nextCursor())));
Flux<Order> all = client.orders().listAll(query);                  // follows the cursor as the subscriber asks

// Read an extension from a response
order.extension(Cafe24Order.class)                                 // empty for an order of another platform
     .map(Cafe24Order::orderPlaceId)
     .ifPresent(place -> log.info("ordered through {}", place));

// Check a capability
if (client.capabilities().supports(Capability.WEBHOOK_SUBSCRIBE)) {
    client.webhooks().subscribe(WebhookTopic.ORDER_CREATED, URI.create("https://app.example/webhooks")).block();
}
CapabilitySupport create = client.capabilities().describe(Capability.PRODUCT_CREATE);
create.requiredExtension();                                        // Cafe24: Optional[Cafe24Product.class]
create.note();                                                     // the limit or the required field, or null
```

`Cafe24Product`, `ShopifyProduct`, `Cafe24Shop` and `Cafe24Order` are written by the adapter Tasks.

## 5. Evidence

| Check | Command | Result |
| - | - | - |
| Core build | `./gradlew :core:build` | BUILD SUCCESSFUL |
| Whole build | `./gradlew build integrationTest` | BUILD SUCCESSFUL in 1m, 44 tasks |
| Counts | JUnit XML summed per module by `count_tests.py` (scratchpad) | `core:test` 144 tests in 30 classes, 0 failed, 2 skipped; `shopify:test` 142, 0 skipped; `spring-boot-starter:test` 18; `shopify:integrationTest` 125, 0 skipped |
| The fake adapter passes every contract class | `FakeAdapterContractTest` (in another package than the kit, as a platform module is) | 11 backend contract classes × 2 profiles (39 scenarios each) + `WebhookReceiveContract` (3) = 81 tests, 79 passed, 2 skipped |
| The kit catches a broken adapter | `ContractKitDetectsViolationsTest`: the fake is wrapped to break one rule at a time | 6 passed: `get` that fails for a missing resource, a foreign extension that is not reported, a missing required extension that is not refused, a filter that is ignored, an unsupported operation that does not fail; and the unchanged fake passes the same scenarios |
| Extension rules of 6.2 | `ExtensionsTest` (13): foreign ignored and reported with target platform and class; duplicate rejected by the builder (entity and scope); one request serves every platform. Missing required field before any request: `product-create-missing-extension` and `fulfillment-create-missing-extension` on the restricted fake (request counter unchanged) | passed |
| Serialisation | `ExtensionSerializationTest` (9): product, order, query and request round trips; the JSON form of 6.4; an extension without a declared class kept as `OpaqueExtension` and written back unchanged; unknown enum value → `UNKNOWN`; unknown platform key refused | passed |
| Cursor codec and paging | `OffsetCursorTest` (18 with parameters), `PagesTest` (8): round trips with window and keyset, URL-safe form, rejected strings; order, start cursor, laziness, error | passed |
| Capability table, model | `CapabilitiesTest` (3), `ModelTest` (6) | passed |

The 2 skipped tests are `aMissingRequiredExtensionFailsBeforeAnyRequest` of `ProductContract` and
`FulfillmentContract` on the `FULL` fake profile: that platform requires no extension, so the scenario has
nothing to assert and says so with a JUnit assumption. They run and pass on the `RESTRICTED` profile. A platform
module will see the same skip for an operation of its platform without a required extension.

## 6. Places that wait for a T1a type

The three types of this branch that T1a's follow-up needs:

- `io.github.astroryan.commerce.api.CommerceClient`
- `io.github.astroryan.commerce.api.Capability`
- `io.github.astroryan.commerce.model.WebhookTopic`

Every stand-in is in one package, `io.github.astroryan.commerce.api.standin`
(`core/src/main/java/io/github/astroryan/commerce/api/standin/`, 13 files with `package-info.java`). No other
file of this branch defines a T1a type. At the merge: delete the package and replace the import prefix.

| Stand-in (`…commerce.api.standin.`) | Replaced by | What this branch uses of it |
| - | - | - |
| `Platform` | `io.github.astroryan.commerce.Platform` | the four constants, `key()`, `values()` |
| `StoreRef` | `io.github.astroryan.commerce.StoreRef` | record components, `of(platform, storeId)`, `equals` |
| `CommerceException` | `io.github.astroryan.commerce.error.CommerceException` | `kind()`; constructed only in `FakeErrors` |
| `ErrorKind` | `io.github.astroryan.commerce.error.ErrorKind` | `UNSUPPORTED`, `NOT_FOUND`, `VALIDATION` |
| `FieldError` | `io.github.astroryan.commerce.error.FieldError` | `field()`; constructed only in `FakeErrors` |
| `ValidationException` | `io.github.astroryan.commerce.error.ValidationException` | `fieldErrors()`; constructed only in `FakeErrors` |
| `UnsupportedCapabilityException` | `io.github.astroryan.commerce.error.UnsupportedCapabilityException` | the type, `getMessage()`; constructed only in `FakeErrors`, with the capability name as a `String` as on T1a's branch |
| `WebhookRequest` | `io.github.astroryan.commerce.webhook.WebhookRequest` | the record constructor of design 3.7, `body()`, `headers()` |
| `WebhookVerifier` | `io.github.astroryan.commerce.webhook.WebhookVerifier` | `verify(WebhookRequest)` |
| `VerifiedWebhook` | `io.github.astroryan.commerce.webhook.VerifiedWebhook` | all methods of 3.7 (the fake implements them), **including `unifiedTopic()`**, which the follow-up adds |
| `WebhookVerificationException` | `io.github.astroryan.commerce.webhook.WebhookVerificationException` | the type; constructed in `FakeWebhookVerifier` with a message |
| `CommerceJson` | `io.github.astroryan.commerce.json.CommerceJson` | `mapper()`; used only by `ExtensionSerializationTest` |

Files that import the package (31; `git grep -l "commerce.api.standin\." -- core`):

- main (12): `api/CommerceClient`; `extension/` `PlatformExtension`, `Extensions`, `ExtensionTypes`,
  `ExtensionRegistry`, `ExtensionsDeserializer`, `OpaqueExtension`; `model/` `Product`, `Variant`, `Order`,
  `Fulfillment`, `Customer` — only `Platform` and `StoreRef`.
- test fixtures (11): `AbstractContract`, `ErrorContract`, `OrderContract`, `ForeignExtension`,
  `WebhookReceiveContract`, and in `fake/`: `FakeCommerceClient`, `FakeBackend`, `FakeErrors`,
  `FakeProductExtension`, `FakeFulfillmentExtension`, `FakeWebhookVerifier`.
- tests (8): `FakeAdapterContractTest`, `ContractKitDetectsViolationsTest`, `ExtensionsTest`,
  `ExtensionSerializationTest`, `TestCafe24Product`, `TestCafe24Shop`, `TestShopifyProduct`, `TestExtensionTypes`.

Places that need more than the import change, because T1a's constructors are not known here:

1. `contract/fake/FakeErrors.java`: the three factory methods construct the exceptions. It is the only file that
   constructs `CommerceException`, `ValidationException`, `UnsupportedCapabilityException` and `FieldError`.
2. `contract/fake/FakeWebhookVerifier.java`: constructs `WebhookVerificationException(String)` and implements
   `VerifiedWebhook`.
3. `CommerceListener` has no stand-in: `Extensions.select` and `reportIgnored` take a
   `BiConsumer<Platform, Class<?>>` with the arguments of `CommerceListener.onExtensionIgnored(Platform target,
   Class<?> extensionType)`, so an adapter passes a method reference. Nothing changes at the merge.
4. `ExtensionSerializationTest` expects of `CommerceJson.mapper()` the settings of design 3.8: `java.time`
   support, unknown properties ignored, null fields not written, unknown enum values read through
   `@JsonEnumDefaultValue`. If T1a's mapper does not enable the last one, `aStatusOfANewerSdkIsReadAsUnknown`
   fails and shows it.
5. After the merge, when `UnsupportedCapabilityException` has its `Capability` accessor, `AbstractContract.refused`
   should also assert that it names the refused capability. Today it asserts the type and the kind.

## 7. Deviations from the design, with the reason

| # | Design | Built | Reason |
| - | - | - | - |
| 1 | 2.3 lists `CommerceClient` next to `Commerce` | `CommerceClient` is in `api` | The root package belongs to T1a. |
| 2 | 6.1: `RequestScopeExtension` "accepted by every request and query" | Request and query **objects** take it through `scope(...)`, kept apart from the entity extensions (`scope` in JSON). Operations that take only IDs (`get`, `delete`, the `list(id)` operations, `locations`, `webhooks`, `storeInfo`) take none | The design's own signatures (`get(id)`) have no place for it. So a Cafe24 shop other than the default cannot be chosen on those operations. **Open for the owner**: overloads with a scope argument, or a scope on the client. A second builder method was needed because an entity extension and a scope extension of one platform must not collide as duplicates. |
| 3 | 6.1 gives entities only `extension(Class)` | Entities and requests also expose `extensions()` (and `scope()`), of type `Extensions<X>` | The adapter and the JSON form need the whole set. `Extensions` is also where the duplicate rule and the foreign rule live once for all adapters. |
| 4 | 6.2: the listener is called for a foreign extension | `Extensions.select` / `reportIgnored` take a `BiConsumer<Platform, Class<?>>` | `CommerceListener` is T1a's; the signature matches its method. |
| 5 | 5.10: `requiredExtension` "a class or null"; 5.11 shows `Optional` | `Optional<Class<? extends PlatformExtension>>` | The two sections differ; the caller's view was followed. |
| 6 | 5.7: `Fulfillment(…, status, …)` without a type | `FulfillmentStatus`, with its meaning on one fulfillment in the enum's Javadoc (`FULFILLED` shipped, `UNFULFILLED` not shipped yet, `UNKNOWN` anything else, such as cancelled) | 5.3 lists four status enums and no fifth. **Open**: a cancelled shipment is `UNKNOWN`; a separate enum would be an addition to the design. |
| 7 | 5.2 names operations, not signatures | IDs are arguments, the rest is a request object: `update(id, Update…)`, `set(productId, variantId, SetInventory)`, `updateTracking(orderId, fulfillmentId, UpdateTracking)`, `unsubscribe(subscriptionId)`. Lists without paging return `Flux`. New small types: `SetInventory`, `AdjustInventory`, `UpdateTracking`, `FulfillmentLine`, `WebhookSubscription`, `ProductQuery`, `CustomerQuery`, `UpdateProduct`, `UpdateVariant`, `CreateCustomer`, `UpdateCustomer` | Needed to write the interfaces. `updateTracking` takes the order ID because Cafe24 addresses a shipment under its order. |
| 8 | 5.6 gives filters for orders only | `ProductQuery` and `CustomerQuery` have page size, cursor and scope, no filter | Nothing was specified. The four time filters of `OrderQuery` are inclusive at both ends ("at or after", "at or before"), which the design left open; the contract asserts inclusive bounds. |
| 9 | 5.8: one `fullName`, `firstName`, `lastName` on `Customer` | `CreateCustomer` and `UpdateCustomer` have the three name fields with a stated rule (one-name platforms take `fullName` or the two joined; two-name platforms take first and last and reject a request with only `fullName`) | Without a rule four adapters would choose four behaviours. |
| 10 | 3.5: `OffsetCursor` "an offset or page with a window" | `OffsetCursor(long position, String windowStart, String windowEnd)`; text form `o1.<position>.<base64url>.<base64url>`; `decode` throws `IllegalArgumentException` | The smallest shape that holds an offset or page, a date window or a keyset value. The adapter turns the `IllegalArgumentException` into its validation error. |
| 11 | 3.5: `listAll` "follows the cursor lazily" | `Pages.all` fetches a page only after every item of the page before was delivered | With plain Reactor operators the next page is requested when the last item of a page is delivered, not when the first item of the next page is asked for. A subscriber that stops inside a page causes no further request (tested). |
| 12 | 6.4: `ExtensionTypes` named, not specified | `platform()` and `types()`; one class per platform and entity interface, a second one fails with `IllegalStateException`; a JSON key that is no platform fails the read | `OpaqueExtension.platform()` must be a `Platform`. |
| 13 | 6.4 example shows amounts as strings | `Money.amount` is written as a JSON string by annotation; the four status enums and `WebhookTopic` mark `UNKNOWN` with `@JsonEnumDefaultValue` | So that the digits and a newer SDK's enum values survive whatever the mapper's settings are. |
| 14 | 8.2: `backend().client()`, `sample`, `verifyRecordedRequests` | `client(String scenario)`, and `seedId`, `missingId`, `requestCount`, `ignoredExtensions`, `writesAllowed` | A mock backend must know the scenario before the first request; orders cannot be created through the unified API, so the store must be seeded; "nothing was sent" and "reported to the listener" need something to read. |
| 15 | 8.2 lists 11 contract classes | 12: `CapabilityContract` is added; `AbstractContract` is their base; `WebhookReceiveContract` has its own abstract methods and no backend | The domain scenarios cannot reach every capability (a refused creation ends the scenario), so one class walks all 29. Receiving a webhook needs no store. |
| 16 | 8.2: scenarios "written against `CommerceClient`" | `WebhookReceiveContract` is written against T1a's webhook types through stand-ins, including `unifiedTopic()` | It cannot be written otherwise; see section 6. It does not test a tampered body, because Cafe24 does not sign the body; the forged delivery is the platform module's to build. |
| 17 | 8.2 "In mock mode the backend serves fixture responses" | **Not built**: no shared mock-server backend in the kit | It needs MockWebServer on the test-fixtures classpath, and `core/build.gradle` is T1a's. Without it each of the four adapter Tasks writes its own fixture player. **Recommended follow-up before the `-AD` Tasks**: add `testFixturesApi "com.squareup.okhttp3:mockwebserver:${okhttpVersion}"` to `core/build.gradle` and one `MockContractBackend` base class that serves `contract/<scenario>/NN-response.json` and compares `NN-request.json`. |
| 18 | T1b row: "stand in as little as possible" | 12 stand-in types | The coordinator's message of 2026-12-09 asked for one deletable package with stand-ins shaped like T1a's types. |

Not deviations, but choices the adapter Tasks should know:

- The capability check comes before validation: `CapabilityContract` calls every unsupported operation with empty
  requests and placeholder IDs and expects `UnsupportedCapabilityException`.
- The kit decides nothing about the "?" cells of section 5. Whatever the adapter's table says is what the
  scenarios test.
- `Extensions.select` throws `IllegalArgumentException` when the extension of the adapter's own platform is not
  of the expected class (for example an `OpaqueExtension` built by hand), instead of dropping it.

## 8. Not verified, and gaps

Nothing in this Task touched a platform. Until the `-AD` and `-LIVE` Tasks run, these are assumptions:

- That each scenario can be satisfied by all four platforms. Needs a live store or at least the mock fixtures of
  each adapter: `error-delete-missing-product` and `error-update-missing-product` (each platform must let the
  adapter tell "missing" from other failures), `inventory-set` and `inventory-adjust` on a freshly created
  product (the sample product's variant must track inventory), `order-list-*` (the adapter must apply inclusive
  bounds or refuse), `paging-oversized-page`, `variant-update` by SKU, `customer-create-update-delete`.
- The seeds: a cancellable order and an unshipped order must exist in the live store before each run, because the
  unified API cannot create orders; `order-cancel` and `fulfillment-create-update-tracking` consume them. The
  live backend has to say how they are made (native client or by hand).
- The webhook address of `sample(URI.class)` on SHOPLINE Asia must answer the verification handshake.
- The JSON form was tested with the stand-in mapper, not with T1a's `CommerceJson.mapper()`.

Gaps in the kit:

- No scenario reaches `CUSTOMER_UPDATE` or `CUSTOMER_DELETE` on a platform that cannot create customers (Cafe24),
  and none reaches a missing variant. Their refusal paths are covered by `CapabilityContract` only.
- No scenario checks that an entity returned by an adapter survives the JSON round trip; the round trip is tested
  in the core with test extensions.
- `paging-list-all-first-item` proves "no second page" only through `verifyRecordedRequests` in mock mode.
- Two profiles of one fake are not four platforms: the kit was never run against an HTTP adapter.

Working rules: the task named the tools Grep and Glob, which this session did not have; searches were done with
`git grep` and `git ls-files`. Test counts were summed by
`/private/tmp/claude-501/-Users-ryankim-orca-workspaces-ryan-shopify-connector-java-mc-t1b-unified-api/9120a6f2-9d7d-48b7-864a-a7069c5be537/scratchpad/count_tests.py`.
