# 41. Shopify test ledger

Task `SH-AD`, design `20` section 7.4. Written on 2026-12-09, before the legacy tests were deleted.

The legacy Shopify code (`service/**`, `model/**`, `client/**`, `config/**`, `ratelimit/**`, `retry/**`,
`exception/**`, `monitoring/**`, `ShopifyApi`, `ShopifyOAuth`, `WebhookProcessor`) is deleted with its tests. This
ledger names every one of the **117 unit tests** and **125 integration tests** that the `shopify` module had
before the deletion (counted from the result files of `./gradlew :shopify:test :shopify:integrationTest` at
commit `61bbbfe`, without the 55 tests that phase A added) and says what became of it.

## Fates

| Fate | Meaning |
| - | - |
| **K** kept | The test is still there with the same assertions; "moved" says where when it changed module. |
| **R** replaced | Its subject is deleted. The same behaviour on the wire is asserted on the new code by the test or contract scenario named in the row. |
| **D** dropped | Nothing asserts it any more. The row says why. |

## Totals

| | K | R | D | Sum |
| - | - | - | - | - |
| Unit tests | 20 | 87 | 10 | **117** |
| Integration tests | 0 | 105 | 20 | **125** |

The 30 dropped tests fall under five reasons, each a decision of design `20` section 7.2:

| Reason | Tests |
| - | - |
| **D-dep** The deprecated method is deleted | 9 |
| **D-rest** The typed REST service is deleted; the generic `ShopifyRestClient` sends what the caller gives it | 10 |
| **D-ver** One API version per release: there is no second version to choose | 2 |
| **D-bean** The class or bean does not exist any more and has no successor (see row) | 7 |
| **D-mock** The test asserted the mock server, not the SDK | 2 |

## Where the replacing tests are

Short names used in the tables. All under `shopify/src/test/java/io/github/astroryan/commerce/shopify/` unless a
module is named.

| Short | Test class | What it holds |
| - | - | - |
| AC | `admin/ShopifyAdminClientTest` | Generated operations through the real pipeline: URL and version, token, documents, cursor, 401 and refresh |
| RP | `admin/ShopifyReplayTest` | When a request is sent again and after what wait (review finding 1) |
| WT | `ShopifyAdapterWireTest` | The documents and variables the adapter sends for its writes; user errors reaching the caller |
| CT | `ShopifyAdapterCostTest` | Page sizes and estimated cost of every read |
| UE | `graphql/MutationUserErrorsTest` | Every generated mutation (537 Admin, 41 Storefront) fails with the user errors of its payload |
| GV | `graphql/GeneratedClientValidationTest` | Every generated operation and selection validates against the stored 2026-10 schema |
| FD | `graphql/FixtureDeserialisationTest` | Every file of `src/test/resources/fixtures/admin-graphql` and `storefront` is read by the generated operation of its root field |
| AU | `auth/ShopifyAuthTest` | Authorization URL, callback check, code exchange, token exchange, refresh, client credentials |
| RC | `rest/ShopifyRestClientTest` | Generic REST client: versioned path, token, JSON bodies, Link paging, 429 and 5xx |
| SF | `storefront/ShopifyStorefrontClientTest` | Storefront endpoint, the three kinds of access, user errors |
| WR | `webhook/ShopifyWebhookReceiveContractTest` | The kit's `WebhookReceiveContract` and Shopify's own cases, over bytes |
| TH, ED | `http/ShopifyThrottleTest`, `http/ShopifyErrorDecoderTest` | Cost bucket, REST bucket, error kinds and waits |
| CS:*x* | `contract/ShopifyContractTests`, fixture directory `src/test/resources/contract/x` | A scenario of the contract kit; its request files are the recorded-request half |
| ST-REG, ST-BIND, ST-SCH, ST-WH | module `spring-boot-starter`: `ShopifyAutoConfigurationRegistrationTest`, `ShopifyPropertiesBindingTest`, `ShopifySessionSchedulingTest`, `WebhookControllerTest` | Review findings 2, 6 and 7 and the separation of the SDK's mapper, with the new prefix and types |
| core | module `core`: the class named | The rule is the core's since Task T1a |

## Unit tests (117)

### `auth.ShopifyOAuthTest` (8): R 7, D 1

| Legacy test | Fate | Now |
| - | - | - |
| Should generate valid authorization URL | R | AU `theAuthorizationUrlNamesClientScopesRedirectAndState` |
| Should reject null parameters in validateCallback | R | AU `aCallbackWithAMissingPartIsRefusedBeforeAnyRequest` (no code, shop, state or hmac; a blank code; no parameters; no map). **Corrected by Task X3**: the row named `aCallbackWithAWrongSignatureStateOrShopIsRefusedBeforeAnyRequest`, which sends no callback with a part missing; a signed callback without a code was sent to the token endpoint |
| Should reject invalid HMAC signature | R | AU, same test |
| Should generate authorization URL without state | D | **D-bean**: `ShopifyAuth.authorizationUrl` always carries a state and `complete` checks it (design 3.2); a URL without one cannot be made |
| Should exchange code for access token | R | AU `theAuthorizationCodeIsExchangedForAnExpiringTokenThatIsSaved` |
| Should handle invalid shop domain in getAuthorizationUrl | R | AC `aStoreThatIsNoShopDomainIsRefusedBeforeAnyRequest` (authorization URL and Admin client) |
| Should validate webhook signature correctly | R | WR `aGenuineDeliveryIsVerifiedAndNamesItsStoreAndTopic`, `aForgedDeliveryIsRefused` |
| Should validate HMAC signature correctly | R | AU `theAuthorizationCodeIsExchangedForAnExpiringTokenThatIsSaved` (a correctly signed callback is accepted) and, **added by Task X3**, `theSignatureCoversEveryParameterOfTheCallbackInTheOrderOfTheirNames` (further parameters in any order; one changed, removed or added is refused) |

### `client.ShopifyGraphQLClientTest` (2), `client.StorefrontGraphQLClientTest` (1): R 3

| Legacy test | Fate | Now |
| - | - | - |
| shouldExecuteSimpleQuery | R | AC `aQueryIsSentWithTheStoresTokenAndReadIntoTheGeneratedType` |
| shouldExecuteStorefrontQuery | R | SF `aPublicTokenIsSentInItsHeaderToTheStorefrontEndpoint` |
| shouldUseConfiguredApiVersionInStorefrontUrl | R | **Changed by design** (**D-ver**: one API version per release, none to configure). SF, same test, holds the one version: the path is `/api/2026-10/graphql.json`. That a configured version reaches the URL is asserted nowhere, because nothing can be configured. *Corrected by Task X3: the row read as an unchanged replacement* |

### `client.graphql.GraphQLClientTest` (12): R 12

| Legacy test | Fate | Now |
| - | - | - |
| Should send a mutation again after a 429: Shopify did not process it | R | RP `aMutationIsSentAgainAfterA429AndAfterTheWaitOfRetryAfter` |
| Should not retry a GraphQL error that is not a throttle | R | RP `aGraphQlErrorThatIsNoThrottleIsNotSentAgain` |
| Should report the GraphQL error when a request stays throttled | R | RP `aRequestThatStaysThrottledGivesUpAfterThreeRetries` |
| Should wait as long as Retry-After says after a 429 | R | The exact wait: core `GraphQLRetryPolicyTest.tooManyRequestsIsRetriedAfterRetryAfter` (virtual time: no event before the wait is over, the resend at its end). RP `aMutationIsSentAgainAfterA429AndAfterTheWaitOfRetryAfter` holds the resend on the wire and only a lower bound of real time. *Corrected by Task X3: the row named the RP test alone* |
| Should not send a mutation again after a 502 when its idempotency key has no value | R | RP `aMutationWhoseIdempotencyKeyHasNoValueIsSentOnceAfterA502` (null, empty, blank) for generated operations; for a raw document, **since Task X3**, core `GraphQlOperationInspectorTest.emptyLiteralsAreNoKey`, `.aliasOrSelectionIsNoKey`, `.everyRootFieldNeedsItsKey` (the raw classification had accepted a null or empty literal, an alias and one keyed root field for all) |
| Should send a mutation once when the answer is a 502, and pass the error on | R | AC `aMutationAnsweredWith502IsSentOnceAndWithAnIdempotencyKeyAgain` |
| Should send a mutation with an idempotency key again after a 502, with the same key | R | AC, same test |
| Should send Admin requests to the configured API version | R | AC `aQueryIsSentWithTheStoresTokenAndReadIntoTheGeneratedType`: path `/admin/api/2026-10/graphql.json`; WT `aProductWithItsVariantsIsCreatedByOneProductSetAtTheVersionOfTheClient` |
| Should retry a throttled request after the cost bucket has refilled | R | AC `aThrottledResponseIsSentAgain` |
| Should send a query again when the answer is a 502 | R | RP `aQueryIsSentAgainAfterA502` |
| Should send a throttled mutation again: THROTTLED means it was not processed | R | RP `aThrottledMutationIsSentAgain` |
| Should reuse the connection for consecutive requests | R | AC `consecutiveRequestsReuseTheConnection` |

### `client.graphql.GraphQLRetryPolicyTest` (1), `client.rest.RestClientImplTest` (3): R 4

| Legacy test | Fate | Now |
| - | - | - |
| THROTTLED: the delay is (requested - available) / restoreRate, or one second without cost data | R | ED `throttledIsRateLimitedWithTheWaitUntilTheBucketHoldsTheCost`; RP `aThrottledResponseWithoutCostDataWaitsOneSecond` |
| Should send a request again after the time Retry-After gives | R | RC `a429IsSentAgainAfterRetryAfterAlsoForAWrite` (the resend on the wire); the exact wait is core `RestClientRetryPolicyTest.waitsForRetryAfter` in virtual time (*added to the row by Task X3*) |
| Should send requests to the configured API version | R | RC `aGetGoesToTheVersionedPathWithTheStoresToken` |
| Should not send a request again after a server error | R | RC `aWriteAnsweredWith502IsSentOnce`. **Changed by T1a**: a `GET` is sent again after a 5xx (core `RestInvokerTest.resendsGetAfterServerError`), a write is not |

### `config.JacksonConfigurationTest` (4), `config.ShopifyObjectMapperIsolationTest` (3): R 3, D 4

| Legacy test | Fate | Now |
| - | - | - |
| Should read an enum value and a field that the SDK does not know as null and nothing | R | **Changed by design**: an unknown enum value is `UNKNOWN_TO_SDK`, not null. core `CommerceJsonTest`; ST-REG `keepsTheSdkMapperApartFromTheApplicationsMapper`; WT `aStatusOfALaterApiVersionIsUnknownAndItsNameStaysInTheExtension` |
| Should configure both ObjectMapper beans alike | D | **D-bean**: the SDK defines no `ObjectMapper` bean; it has one mapper, `CommerceRuntime.mapper()` |
| Should read camelCase GraphQL fields that have no @JsonProperty | R | FD `everyAdminFixtureIsReadByTheOperationOfItsRootField` |
| Should write REST request classes with snake_case names | D | **D-rest** |
| An application replaces the SDK mapper on purpose with a bean of the same name and qualifier | D | **D-bean**: there is no SDK mapper bean and no qualifier to replace |
| Auto-configured: services use the SDK mapper, the application keeps Spring Boot's mapper | R | ST-REG `keepsTheSdkMapperApartFromTheApplicationsMapper` |
| Component-scanned: services use the SDK mapper, the application keeps Spring Boot's mapper | D | **D-bean**: the `shopify` module has no Spring component left to scan (`git grep org.springframework -- shopify/src/main` finds nothing) |

### `model.Api202610DtoDeserializationTest` (9), `model.ConnectionDeserializationTest` (2): R 11

The hand-written DTOs are deleted; the generated types of the 2026-10 schema read the same fixture files.

| Legacy test | Fate | Now |
| - | - | - |
| Inventory: named quantities on the level, REST names still read on the item | R | FD (`inventory/inventory-level.json`, `inventory-item.json`); CS:inventory-get |
| An enum value of a later API version is read as null by the SDK mapper | R | Changed, as above: core `CommerceJsonTest`, WT `aStatusOfALaterApiVersionIsUnknownAndItsNameStaysInTheExtension` |
| Metafield: lowercase type on the wire, unknown type as null, GraphQL date names | R | FD (`metafields/metafields.json`) |
| Product: status UNLISTED, variantsCount, options, category and variants with inventory item | R | FD (`products/product.json`); AC `aQueryIsSentWithTheStoresTokenAndReadIntoTheGeneratedType` asserts `UNLISTED` |
| Order: display statuses, money bags, shipping lines as a connection, line item weight and sets | R | FD (`orders/order.json`); CS:order-get |
| Input fields that no supported API version has are only sent when set | R | GV `everyAdminOperationValidatesAgainstTheStoredSchema`: inputs are generated from the schema, a field the version lacks does not exist |
| Collection.productsCount as a Count, AppSubscription with GraphQL names, ReturnStatus.CANCELED | R | FD (`collections/collection.json`, `billing/app-subscriptions.json`, `returns/return-create.json`) |
| Customer: numberOfOrders, amountSpent as MoneyV2, default email address and phone number | R | FD (`customers/customer.json`); CS:customer-get |
| WebhookSubscription: uri, filter, name and apiVersion as an object | R | FD (`webhooks/webhook-subscription.json`) |
| Should keep edges, cursors and nodes in every Connection DTO | R | FD; AC `paginateFollowsTheCursorUntilTheLastPage` |
| Should read the three connections that the DTO audit repaired | R | FD (`mapping/gift-cards.json`, `inventory/location-inventory-levels.json`, `fulfillment/order-fulfillment-orders.json`) |

### `ratelimit.RateLimitServiceTest` (11): R 11

| Legacy test | Fate | Now |
| - | - | - |
| Should take bucket size and restore rate from the GraphQL throttle status | R | TH `aReservationWaitsUntilTheBucketOfTheLastResponseHoldsTheCost` |
| Should respect rate limit for GraphQL API | R | TH, same test |
| Should respect rate limit for REST API | R | TH `theRestBucketFollowsTheCallLimitHeader` |
| Should acquire GraphQL permit with custom cost | R | TH `aReservationWaitsUntilTheBucketOfTheLastResponseHoldsTheCost` |
| Should update rate limit from GraphQL response | R | TH, same test |
| Should acquire REST API permit | R | TH `theRestBucketFollowsTheCallLimitHeader` |
| Should read the REST call limit header whatever its case | R | TH `theRestBucketFollowsTheCallLimitHeader` (lower and mixed case) |
| Should handle null extensions in GraphQL response | R | TH `aResponseWithoutCostDataChangesNothing` |
| Should update rate limit from REST API headers | R | TH `theRestBucketFollowsTheCallLimitHeader` |
| Should handle concurrent REST requests | R | core `LeakyBucketThrottleTest.grantsEachPermitOnceUnderConcurrency`, `.restoresElapsedTimeOnceUnderConcurrency` (the bucket is the core's, one per store). **Corrected by Task X3**: the class had no concurrent test when this row named it; both were added, and the second found that two threads could restore the permits of the same elapsed time |
| Should acquire GraphQL permit | R | TH `theCostBucketIsUnknownUntilAResponseDescribesIt` |

### `retry.RetryServiceTest` (5): R 5

`RetryService` is replaced by the core's `RetryPolicy.STANDARD`: waits of 1, 2 and 4 seconds or the wait the platform
asks for, at most three resends, no jitter.

| Legacy test | Fate | Now |
| - | - | - |
| Should add jitter below the maximum and cap an exponential delay at the maximum | R | **Changed by T1a** (no jitter): core `GraphQLRetryPolicyTest.backsOffExponentiallyWithoutRetryAfter` |
| Should give up with the original error after the configured attempts | R | core `GraphQLRetryPolicyTest.givesUpAfterThreeRetries`; RP `aRequestThatStaysThrottledGivesUpAfterThreeRetries` |
| Should wait for the Retry-After time of a rate limited request | R | core `RestClientRetryPolicyTest.waitsForRetryAfter`, `GraphQLRetryPolicyTest.tooManyRequestsIsRetriedAfterRetryAfter` (the exact wait, virtual time); RP `aMutationIsSentAgainAfterA429AndAfterTheWaitOfRetryAfter`; RC `a429IsSentAgainAfterRetryAfterAlsoForAWrite` (*the core tests added to the row by Task X3*) |
| Should never wait longer than the maximum delay when the backoff is saturated | R | core `GraphQLRetryPolicyTest.backsOffExponentiallyWithoutRetryAfter`, `RestClientRetryPolicyTest.givesUpAfterThreeRetries`: three resends bound the backoff at 4 s |
| Should not retry a client error | R | RC `errorBodiesAreReadInTheirThreeShapes`; RP `aGraphQlErrorThatIsNoThrottleIsNotSentAgain` |

### `service.billing.BillingServiceTest` (6): R 3, D 3

| Legacy test | Fate | Now |
| - | - | - |
| Should create application charge successfully | D | **D-rest** (design 7.2: billing moves to the generated `appPurchaseOneTimeCreate`, which GV validates) |
| Should create application credit successfully | D | **D-rest** |
| Should create usage record successfully | R | RP `aUsageRecordWithAnIdempotencyKeyIsSentAgainAfterA502WithTheSameKey`; FD (`billing/app-usage-record-create.json`) |
| Should create recurring application charge successfully | D | **D-rest** (the generated `appSubscriptionCreate`) |
| Should handle billing errors gracefully | R | UE `everyAdminMutationFailsWithTheUserErrorsOfItsPayload` |
| Should create app subscription successfully | R | GV; FD (`billing/app-subscription-create.json`) |

### `service.inventory.InventoryServiceTest` (4), `service.order.OrderServiceTest` (5), `service.product.ProductServiceTest` (6): R 15

| Legacy test | Fate | Now |
| - | - | - |
| Should adjust quantities with inventoryAdjustQuantities and an idempotency key | R | WT `anInventoryAdjustmentIsInventoryAdjustQuantitiesWithANewIdempotencyKeyEachTime`; CS:inventory-adjust (both hold `changeFromQuantity` on the wire since Task X3, see `InventoryIntegrationTest` below) |
| Should report user errors of an inventory adjustment | R | WT `userErrorsOfAnInventoryAdjustmentReachTheCaller` |
| Should read the inventory levels of a location | R | FD (`inventory/location-inventory-levels.json`); CS:inventory-get for the levels of a variant |
| Should read harmonized system codes from the connection | R | FD (`inventory/inventory-item.json`) |
| (order) Should handle GraphQL errors gracefully | R | WT `aTopLevelGraphQlErrorReachesTheCallerAsItIs` |
| Should get single order by ID | R | CS:order-get |
| Should return the cancel job and send the cancel reason | R | WT `anOrderIsCancelledWithReasonRestockAndNotificationAndReadFromTheJobResult` |
| Should fetch orders successfully | R | CS:order-list |
| Should cancel order successfully | R | CS:order-cancel |
| (product) Should handle GraphQL errors gracefully | R | WT `aTopLevelGraphQlErrorReachesTheCallerAsItIs` |
| Should create product successfully | R | WT `aProductWithItsVariantsIsCreatedByOneProductSetAtTheVersionOfTheClient`; CS:product-create-get-delete |
| Should get single product by ID | R | CS:product-create-get-delete |
| Should update product successfully | R | CS:product-update |
| Should fetch products successfully | R | CS:product-list |
| Should delete product successfully | R | CS:product-create-get-delete |

### `session.InMemorySessionStoreTest` (10), `session.SessionManagerTest` (6), `session.SessionCleanupSchedulingTest` (4): K 20

The session classes stay in the module (design 3.2) and lose their Spring annotations; the tests are unchanged.

| Legacy test | Fate | Now |
| - | - | - |
| The 10 tests of `InMemorySessionStoreTest` (update existing session; delete sessions by shop; delete session; handle non-existent session; find sessions by shop; delete non-existent session; handle empty shop query; store and load session; handle concurrent access; maintain session isolation) | K ×10 | Same file, unchanged |
| The 6 tests of `SessionManagerTest` (create session from JWT; delete sessions by shop; delete session; find sessions by shop; load session by ID; create session from access token response) | K ×6 | Same file, unchanged |
| Should not run an application's @Scheduled method because the SDK is on the classpath | K | Moved to the starter: ST-SCH `doesNotEnableSchedulingForTheApplication` |
| Should leave scheduling to the application that enables it | K | Moved: ST-SCH `applicationCanEnableSchedulingItself` |
| Should shut the cleanup scheduler down with the application context | K | Moved: ST-SCH `shutsCleanupSchedulerDownWithContext` |
| Should remove expired sessions on the store's own scheduler | K | Same file, `cleanupRunsOnOwnScheduler` |

### `webhook.WebhookProcessorTest` (15): R 13, D 2

| Legacy test | Fate | Now |
| - | - | - |
| Should verify the deprecated processWebhookWithoutVerification too | D | **D-dep**: the method is deleted; no path skips verification (ST-WH `hasNoUnverifiedEndpoint`) |
| Should reject webhook with invalid HMAC | R | WR `aForgedDeliveryIsRefused` |
| Should verify the received bytes, and the UTF-8 bytes of a body given as String | R | WR `theSignatureIsCheckedOverTheBytesAsTheyArrived`. A body as `String` cannot be given any more: `WebhookRequest` takes bytes |
| Should parse webhook event correctly | R | WR `aGenuineDeliveryIsVerifiedAndNamesItsStoreAndTopic` |
| Should reject a delivery signed with another key | R | WR `aForgedDeliveryIsRefused` |
| Should neither parse nor dispatch a delivery before its signature is verified | R | WR `aMissingOrUnreadableSignatureIsRefusedAndNothingIsParsed`; ST-WH `rejectsUnsignedDelivery` (no handler is called) |
| Should accept a delivery signed with the API secret key when no webhook secret is set | R | ST-REG `bindsWebhookSecret` |
| Should handle multiple handlers for same topic | R | ST-WH `acceptsSignedDelivery` (two handlers, both get it) |
| Should handle handler errors gracefully | R | **Changed**: ST-WH `answersServerErrorWhenAHandlerFails`: a failing handler makes the endpoint answer 500, so that Shopify delivers again |
| Should reject every delivery when no secret is configured at all | R | A `ShopifyApp` without a client secret cannot be built; ST-REG `failsWithPartialProperties` |
| Should find Shopify's headers whatever their case | R | WR `headerNamesMayArriveInAnyCase` |
| Should process webhook successfully with valid HMAC | R | WR `aGenuineDeliveryIsVerifiedAndNamesItsStoreAndTopic`; ST-WH `acceptsSignedDelivery` |
| Should handle wildcard handlers | D | **D-bean**: the registry of handlers by topic is deleted; every `WebhookHandler` gets every verified delivery and reads `topic()` |
| Should reject a delivery without an HMAC header | R | WR `aMissingOrUnreadableSignatureIsRefusedAndNothingIsParsed` |
| Should accept only the webhook secret when one is set | R | ST-REG `bindsWebhookSecret` |

## Integration tests (125)

### `BillingIntegrationTest` (7): R 6, D 1

| Legacy test | Fate | Now |
| - | - | - |
| Should list app subscriptions from allSubscriptions, mapped to the flat DTO | R | FD (`billing/app-subscriptions.json`), read into the generated type; the flat DTO is deleted |
| Should report userErrors of appSubscriptionCreate as ShopifyApiException | R | UE |
| Should create a usage record with an idempotency key | R | RP `aUsageRecordWithAnIdempotencyKeyIsSentAgainAfterA502WithTheSameKey` (document and key) |
| Should send the same idempotency key when a usage record request is retried | R | RP, same test |
| Should create a REST recurring charge at the configured version | D | **D-rest**; the versioned REST path is held by RC `aGetGoesToTheVersionedPathWithTheStoresToken` |
| Should create an app subscription with AppSubscriptionLineItemInput and return the confirmation URL | R | GV; FD (`billing/app-subscription-create.json`) |
| Should report userErrors of appUsageRecordCreate as ShopifyApiException | R | UE |

### `CollectionIntegrationTest` (4), `CollectionLegacyVersionIntegrationTest` (3): R 4, D 3

| Legacy test | Fate | Now |
| - | - | - |
| Should create a collection with collection: CollectionCreateInput and add its products afterwards | R | GV (`collectionCreate`, `collectionAddProducts` as the 2026-10 schema has them); FD (`collections/collection-create.json`, `collection-add-products.json`) |
| Should read a collection with productsCount as a Count and enum values added for 2026-10 | R | FD (`collections/collection.json`) |
| Should reject a rule set without sending a request: 2026-10 needs collection sources | D | **D-bean**: a guard of the deleted `CollectionService`; the generated `CollectionCreateInput` has the fields of 2026-10 only |
| Should update a collection with collection: CollectionUpdateInput that carries the ID | R | GV |
| Should create a collection with input: CollectionInput, products and rule set included | D | **D-ver** |
| Should update a collection with input: CollectionInput that carries the ID | D | **D-ver** |
| Should send REST and Storefront requests to the configured version too | R | RC `aGetGoesToTheVersionedPathWithTheStoresToken`; SF `aPublicTokenIsSentInItsHeaderToTheStorefrontEndpoint` |

### `CustomerIntegrationTest` (7): R 7

| Legacy test | Fate | Now |
| - | - | - |
| Should merge customers and read resultingCustomerId and the job | R | FD (`customers/customer-merge.json`); GV |
| Should list customers with a cursor | R | CS:customer-list; CS:paging-pages-and-list-all for the cursor |
| Should delete a customer address with the customer ID | R | GV (`customerAddressDelete(customerId, addressId)`) |
| Should create a customer without the input fields that CustomerInput no longer has | R | WT `userErrorsOfCustomerCreateReachTheCaller` (the exact variables); CS:customer-create-update-delete |
| Should update a customer address with the customer ID and read the address | R | FD (`customers/customer-address-update.json`); GV |
| Should report userErrors of customerCreate as ShopifyApiException | R | WT `userErrorsOfCustomerCreateReachTheCaller` |
| Should read a customer in the 2026-10 shape, with new and deprecated fields | R | CS:customer-get; FD (`customers/customer.json`) |

### `DeprecatedMethodsIntegrationTest` (6): R 1, D 5

| Legacy test | Fate | Now |
| - | - | - |
| returnCreate should take returnInput, without notifyCustomer and returnReason | R | GV; FD (`returns/return-create.json`) |
| Customer address update and delete without the customer ID should fail without a request | D | **D-dep** |
| REST location update should fail without a request | D | **D-dep** |
| Blog articles with a search query and delivery promise upsert by title should fail without a request | D | **D-dep** |
| Shop-wide getReturns should fail without a request | D | **D-dep** |
| REST fulfillment creation, completion and opening should fail without a request | D | **D-dep** |

### `DiscountIntegrationTest` (4): R 3, D 1

| Legacy test | Fate | Now |
| - | - | - |
| Should create a basic code discount with context and without customerSelection | R | GV; FD (`discounts/discount-code-basic-create.json`) |
| Should update a REST price rule with PUT at the configured version | D | **D-rest**; RC `writesSendJsonAndADeleteCompletesEmpty` holds `PUT` with a JSON body |
| Should report userErrors of discountCodeBasicCreate as ShopifyApiException | R | UE; FD (`discounts/discount-code-basic-create-user-errors.json`) |
| Should delete a code discount | R | GV |

### `FulfillmentIntegrationTest` (6): R 5, D 1

| Legacy test | Fate | Now |
| - | - | - |
| Should page through the fulfillment orders of an order | R | FD (`fulfillment/order-fulfillment-orders.json`); CS:fulfillment-create-update-tracking step 01; CT (page sizes of that read) |
| Should update REST tracking at fulfillments/{id}/update_tracking.json of the configured version | D | **D-rest** |
| Should report userErrors of fulfillmentCreate as ShopifyApiException | R | WT `userErrorsOfFulfillmentCreateReachTheCaller` |
| Should create a fulfillment with fulfillmentCreate, not fulfillmentCreateV2 | R | WT `aFulfillmentIsCreatedAndItsTrackingUpdatedWithTheMutationsThatAreNotV2` (since Task X3 four requests: the fulfillment is read before its tracking is updated) |
| Should read a fulfillment order with sub-selections of its objects | R | FD (`fulfillment/fulfillment-order.json`); GV `everyAdminSelectionValidatesAgainstTheStoredSchema` |
| Should update tracking with fulfillmentTrackingInfoUpdate, not the V2 mutation | R | WT, same test as the creation |

### `InventoryIntegrationTest` (8): R 5, D 3

| Legacy test | Fate | Now |
| - | - | - |
| Should adjust quantities with inventoryAdjustQuantities, an idempotency key and changeFromQuantity | R | WT `anInventoryAdjustmentIsInventoryAdjustQuantitiesWithANewIdempotencyKeyEachTime` (the exact variables, with `"changeFromQuantity":null`), `inventoryWritesAlwaysCarryChangeFromQuantityAsNullOrAsTheQuantityTheCallerExpects` (set and adjust; the caller's expected quantity from `ShopifyInventory.changeFromQuantity`); CS:inventory-adjust, CS:inventory-set (request fixtures). **Corrected by Task X3**: the row said the adapter sends no `changeFromQuantity` because it is "optional in 2026-10", and the wire test and both fixtures asserted its absence. The stored schema says the opposite ("This field is mandatory - you must explicitly pass in a value (even if it's null)"); the replacement had dropped the wire behaviour of the legacy test |
| Should update a REST inventory item with PUT and snake_case fields | D | **D-rest** |
| Should report userErrors of inventoryAdjustQuantities as ShopifyApiException | R | WT `userErrorsOfAnInventoryAdjustmentReachTheCaller` (code `CHANGE_FROM_QUANTITY_STALE`) |
| Should adjust a REST inventory level with available_adjustment at the configured version | D | **D-rest** |
| Should read inventory levels of a location with named quantities and a cursor | R | FD (`inventory/location-inventory-levels.json`) |
| Should read an inventory item with unitCost and harmonized system codes as a connection | R | FD (`inventory/inventory-item.json`) |
| Should send a new idempotency key for each adjustment | R | WT `anInventoryAdjustmentWithoutAKeyOfTheCallerGetsADifferentKeyEachTime` |
| Deprecated adjustInventoryQuantity should read the inventory level, then adjust | D | **D-dep** |

### `MetafieldIntegrationTest` (6): R 4, D 2

| Legacy test | Fate | Now |
| - | - | - |
| Should set metafields with the lowercase type and without description | R | GV; FD (`metafields/metafields-set.json`) |
| Deprecated deleteMetafield by ID should read the identifier, then delete | D | **D-dep** |
| Should read the metafields of an owner as nodes, with the type in Shopify's lowercase form | R | FD (`metafields/metafields.json`) |
| Should delete a metafield with metafieldsDelete by owner, namespace and key | R | GV; FD (`metafields/metafields-delete.json`) |
| Should update a REST metafield with PUT at the configured version | D | **D-rest** |
| Should report userErrors of metafieldsSet as ShopifyApiException | R | UE; FD (`metafields/metafields-set-user-errors.json`) |

### `MockWebServerTest` (1), `SimpleApiIntegrationTest` (2), `SimplifiedShopifyIntegrationTest` (1): R 2, D 2

| Legacy test | Fate | Now |
| - | - | - |
| Should successfully mock HTTP requests | D | **D-mock** |
| Should connect to MockWebServer | D | **D-mock** |
| Should load Spring context successfully | R | ST-REG `configuresSdkWithoutComponentScanning` |
| Should successfully execute GraphQL query with mock | R | AC `rawSendsAnyDocumentAndReturnsItsData` |

### `MutationReplayIntegrationTest` (8): R 8

| Legacy test | Fate | Now |
| - | - | - |
| Should send a query again when the answer is a 502 | R | RP `aQueryIsSentAgainAfterA502` |
| Should send an inventory adjustment again after a 502, with the same idempotency key | R | AC `aMutationAnsweredWith502IsSentOnceAndWithAnIdempotencyKeyAgain` |
| Should send productCreate again after a 429: Shopify did not process the request | R | RP `aMutationIsSentAgainAfterA429AndAfterTheWaitOfRetryAfter` |
| Should not replay a Storefront mutation after a 502 | R | RP `aStorefrontMutationIsSentOnceAfterA502` |
| Should send productCreate once when the answer is a 502, and report the error | R | AC `aMutationAnsweredWith502IsSentOnceAndWithAnIdempotencyKeyAgain` |
| Should send a usage record again after a 502, with the same idempotency key | R | RP `aUsageRecordWithAnIdempotencyKeyIsSentAgainAfterA502WithTheSameKey` |
| Should decide from the document: a raw mutation sent through query() is not replayed after a 502 | R | RP `aDocumentOfTheCallersOwnIsJudgedByWhatItIs` |
| Should send productCreate again after a THROTTLED error: Shopify did not process the request | R | RP `aThrottledMutationIsSentAgain` |

### `OrderIntegrationTest` (5), `ProductIntegrationTest` (6): R 10, D 1

| Legacy test | Fate | Now |
| - | - | - |
| Should report orderCancelUserErrors as ShopifyApiException | R | WT `userErrorsOfOrderCancelReachTheCaller` |
| Should read an order in the 2026-10 shape, with new and deprecated fields | R | CS:order-get; FD (`orders/order.json`) |
| Should list orders with display statuses and enum values added for 2026-10 | R | CS:order-list; WT `aStatusOfALaterApiVersionIsUnknownAndItsNameStaysInTheExtension` |
| Deprecated cancelOrder should cancel without restock, then read the order | D | **D-dep** |
| Should cancel an order with reason, restock and refundMethod, and return the job | R | WT `anOrderIsCancelledWithReasonRestockAndNotificationAndReadFromTheJobResult`, `aCancellationRefundsAndNotifiesOnlyWhenTheRequestAsksForIt` (`refundMethod.originalPaymentMethodsRefund`, false and true); CS:order-cancel. *Corrected by Task X3: the row still said `refundMethod` is not sent; since the owner's decision 1 (report `53`) it always is* |
| Should page through products with the cursor of the previous page | R | CS:paging-pages-and-list-all; AC `paginateFollowsTheCursorUntilTheLastPage` |
| Should create a product with product: ProductCreateInput | R | AC `userErrorsOfAMutationAreSelectedAndThrown` asserts the document `productCreate(product: $product)`; the adapter creates with `productSet`: WT `aProductWithItsVariantsIsCreatedByOneProductSetAtTheVersionOfTheClient` |
| Should read a product in the 2026-10 shape, with new and deprecated fields | R | CS:product-create-get-delete; FD (`products/product.json`) |
| Should update a product with product: ProductUpdateInput that carries the ID | R | CS:product-update (variables `product: {id, …}`) |
| Should report userErrors of productCreate as ShopifyApiException | R | AC `userErrorsOfAMutationAreSelectedAndThrown`; WT `userErrorsOfAProductWriteReachTheCaller` |
| Should delete a product | R | CS:product-create-get-delete |

### `ResponseMappingIntegrationTest` (4): R 4

The REST-shaped classes these tests mapped into are deleted. Their response fixtures are read into the generated
types instead.

| Legacy test | Fate | Now |
| - | - | - |
| Should map a GraphQL location to the flat, REST-shaped Location | R | FD (`mapping/location.json`); CS:inventory-locations for the unified `Location` |
| Should map shopifyFunction of a validation to functionId and appName | R | FD (`mapping/validation.json`) |
| Should map a GraphQL gift card connection, with a deactivated card | R | FD (`mapping/gift-cards.json`) |
| Should map a GraphQL gift card to the REST-shaped GiftCard | R | FD (`mapping/gift-card.json`) |

### `ShopifyApiIntegrationTest` (5), `ShopifyApiMockIntegrationTest` (4): R 9

| Legacy test | Fate | Now |
| - | - | - |
| Should handle rate limiting correctly | R | RP `aMutationIsSentAgainAfterA429AndAfterTheWaitOfRetryAfter`, `aRest429WithoutRetryAfterIsSentAgainOneSecondLaterAndReportedWhenItDoesNotStop` |
| Should send REST requests to the configured API version | R | RC `aGetGoesToTheVersionedPathWithTheStoresToken` |
| Should handle network timeouts | R | core `ReactorNettyHttpTransportTest.failsOnResponseTimeout` (the transport is the core's) |
| Should handle API errors gracefully | R | RC `errorBodiesAreReadInTheirThreeShapes`; ED `theOtherGraphQlCodesHaveTheirKinds` |
| Should successfully fetch products via GraphQL | R | AC `aQueryIsSentWithTheStoresTokenAndReadIntoTheGeneratedType`; CS:product-list |
| Should successfully handle empty product list | R | WT `aStoreWithoutProductsGivesAnEmptyPageWithoutACursor` |
| Should successfully fetch orders via REST API | R | RC `aGetGoesToTheVersionedPathWithTheStoresToken` |
| Should successfully fetch products via GraphQL | R | CS:product-list |
| Should handle GraphQL errors gracefully | R | WT `aTopLevelGraphQlErrorReachesTheCallerAsItIs` |

### `StorefrontIntegrationTest` (3): R 2, D 1

| Legacy test | Fate | Now |
| - | - | - |
| Should send requests of the Storefront client to the Storefront endpoint of the configured version | R | SF `aPublicTokenIsSentInItsHeaderToTheStorefrontEndpoint` |
| Should map a Storefront shop, with brand images read from MediaImage.image | R | FD `everyStorefrontFixtureIsReadByTheOperationOfItsRootField` (`storefront/shop.json`) |
| Should send storefrontQuery of the Admin client to the Storefront endpoint of the configured version | D | **D-bean**: the Admin client has no Storefront call; `Shopify.storefront(store, access)` is the one way (SF) |

### `ThrottlingIntegrationTest` (12): R 12

| Legacy test | Fate | Now |
| - | - | - |
| Should not retry INTERNAL_SERVER_ERROR in a 200 response | R | RP `aGraphQlErrorThatIsNoThrottleIsNotSentAgain` |
| Should wait as long as Retry-After says after a REST 429, also for a write | R | core `RestClientRetryPolicyTest.waitsForRetryAfter` (a `POST`, the exact wait in virtual time); RC `a429IsSentAgainAfterRetryAfterAlsoForAWrite` (the resend on the wire). *The core test added to the row by Task X3* |
| Should give up after three retries and report the THROTTLED error | R | RP `aRequestThatStaysThrottledGivesUpAfterThreeRetries` |
| Should wait one second when a THROTTLED response has no cost data | R | RP `aThrottledResponseWithoutCostDataWaitsOneSecond` |
| Should wait as long as Retry-After says after a GraphQL 429 | R | core `GraphQLRetryPolicyTest.tooManyRequestsIsRetriedAfterRetryAfter` (the exact wait in virtual time); RP `aMutationIsSentAgainAfterA429AndAfterTheWaitOfRetryAfter` (the resend on the wire, with a lower bound of real time only). *Corrected by Task X3* |
| Should back off one second after a GraphQL 429 without Retry-After | R | RP `a429WithoutRetryAfterIsSentAgainOneSecondLater` |
| Should retry a THROTTLED GraphQL request after the cost bucket has refilled | R | AC `aThrottledResponseIsSentAgain` |
| Should not retry a REST server error | R | RC `aWriteAnsweredWith502IsSentOnce`; changed for `GET` by T1a (see `RestClientImplTest` above) |
| Should not retry MAX_COST_EXCEEDED | R | RP `aGraphQlErrorThatIsNoThrottleIsNotSentAgain`; AC `aSelectionOverTheCostLimitIsRefusedBeforeAnythingIsSent` |
| Should retry a GraphQL request after an HTTP 502, one second later | R | RP `aQueryIsSentAgainAfterA502` |
| Should wait one second after a REST 429 without Retry-After | R | RP `aRest429WithoutRetryAfterIsSentAgainOneSecondLaterAndReportedWhenItDoesNotStop` |
| Should report a REST 429 as ShopifyApiException when it does not stop | R | RP, same test (`RateLimitedException`, HTTP 429, after three resends) |

### `UserErrorsIntegrationTest` (16): R 16

Each of these held by hand that one service method reports the user errors of its mutation. UE holds it for every
generated mutation by reflection: 537 Admin mutations with 542 user error fields, 41 Storefront mutations with 52.

| Legacy test | Fate | Now |
| - | - | - |
| TransactionService: orderCapture | R | UE `everyAdminMutationFailsWithTheUserErrorsOfItsPayload` |
| SubscriptionService: subscriptionContractCancel | R | UE, Admin |
| CollectionService: publishablePublish | R | UE, Admin |
| ReturnService: returnApproveRequest | R | UE, Admin |
| SubscriptionService: subscriptionContractPause | R | UE, Admin |
| CheckoutBrandingService: checkoutBrandingUpsert | R | UE, Admin |
| CollectionService: collectionAddProducts | R | UE, Admin |
| StorefrontCartService: cartCreate | R | UE `everyStorefrontMutationFailsWithTheUserErrorsOfItsPayload`; SF `userErrorsOfAStorefrontMutationAreThrown` |
| ReturnService: returnDeclineRequest | R | UE, Admin |
| CollectionService: collectionCreate | R | UE, Admin |
| CollectionService: collectionDelete | R | UE, Admin |
| RefundService: refundCreate | R | UE, Admin |
| CollectionService: collectionRemoveProducts does not go on to read the collection | R | UE, Admin: a generated mutation is one request, and UE asserts one request per refused mutation |
| CollectionService: collectionUpdate | R | UE, Admin |
| StorefrontCartService: cartDiscountCodesUpdate and cartNoteUpdate | R | UE, Storefront |
| ReturnService: returnClose | R | UE, Admin |

### `WebhookIntegrationTest` (7): R 7

| Legacy test | Fate | Now |
| - | - | - |
| Should read a webhook subscription with uri and apiVersion as an object | R | FD (`webhooks/webhook-subscription.json`) |
| Should process a signed delivery of a topic added for 2026-10 | R | WR `aTopicWithoutUnifiedCounterpartArrivesAsUnknownWithItsRawTopic` |
| Should report userErrors of webhookSubscriptionCreate as ShopifyApiException | R | WT `aWebhookIsSubscribedWithItsAddressAsUriAndUserErrorsReachTheCaller` |
| Should update a webhook subscription with uri, filter and name | R | GV (`webhookSubscriptionUpdate`) |
| Should list webhook subscriptions with a cursor | R | CS:webhook-subscribe-list-unsubscribe; FD (`webhooks/webhook-subscriptions.json`) |
| Should reject a delivery whose HMAC does not match the app secret | R | WR `aForgedDeliveryIsRefused` |
| Should create a webhook subscription and send a callbackUrl as uri | R | WT `aWebhookIsSubscribedWithItsAddressAsUriAndUserErrorsReachTheCaller` |

## The starter's 18 tests

Not part of the 117 and 125, but touched by the same change. All are kept on the new types and the prefix
`commerce.shopify.*`; three were added.

| Test class | Before | After | Note |
| - | - | - | - |
| `ShopifyAutoConfigurationRegistrationTest` | 9 | 9 | Same nine cases. "Should read Shopify responses with a mapper that tolerates unknown fields and enum values" is now `keepsTheSdkMapperApartFromTheApplicationsMapper` and also holds that the application's `ObjectMapper` is Spring Boot's own; the unknown enum value is `UNKNOWN_TO_SDK` instead of null. The missing-property message names `commerce.shopify.client-id` and `client-secret`; `host-name` and `api-version` are no properties any more |
| `ShopifyPropertiesBindingTest` | 3 | 3 | The three cases bound `shopify.api-version`, which does not exist any more (one version per release). They now bind what `ShopifyApp` takes: scopes, redirect URI and grant; relaxed names; the defaults |
| `WebhookControllerTest` | 6 | 7 | Same six cases, plus `answersServerErrorWhenAHandlerFails`. **Two differences to say plainly.** (1) The tests call the controller method with the bytes instead of going through `MockMvc`: with the `shopify` module's Spring dependencies removed, Spring MVC is not on the starter's test classpath, and `spring-boot-starter/build.gradle` is not this Task's to edit (report `40`, "Needed from the starter Task"). The binding `@RequestBody byte[]` itself is therefore not exercised. (2) The case "a body sent in another charset" still verifies over the real bytes and refuses the signature of the re-encoded text, but no longer asserts that the JSON is then decoded with the declared charset: the verifier of phase A reads JSON from the bytes as Jackson detects it (UTF-8, which is what Shopify sends) |
| `ShopifySessionSchedulingTest` | — | 3 | The three Spring cases of `SessionCleanupSchedulingTest`, moved here with the auto-configuration (review finding 6) |

## Evidence

- `git grep -n -E "shopify\.(service|model|client|config|exception|ratelimit|retry|monitoring)\b" -- '*.java'` finds nothing.
- `./gradlew clean build integrationTest --rerun-tasks`: counts in report `40`, section "Contract results and test counts".
