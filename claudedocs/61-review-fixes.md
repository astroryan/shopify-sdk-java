# 61 — The fixes of the independent code review (Task `X3`)

Written on 2026-12-09 on branch `feature/multi-commerce-sdk`, on top of `9d474f2`. The Task fixed the findings of
`60-codex-review.md`, which the owner decided to fix in full (`22-owner-decisions.md`, "Decisions of 2026-12-09
on the code review").

**Nothing here was checked against a store.** Every fixture is written from documentation or the stored
specifications. Short names: SH = Shopify, SG = SHOPLINE global, SA = SHOPLINE Asia, C24 = Cafe24. "Kit" is the
contract kit (`core/src/testFixtures/.../contract`), which the four adapters and the fake run.

## 1. One row per finding

Every test named here was written or corrected by this Task and fails on the code before its fix, unless the row
says otherwise. Commits are in section 7.

| # | Finding (severity) | State | Commit | What changed | Tests |
| - | - | - | - | - | - |
| 1 | Unsigned SA deliveries can replace a merchant credential (critical) | Fixed | `92b6cad`, `cd692e0`, `e044989` | `VerifiedWebhook.assurance()` (`SIGNED_BODY`, `SHARED_KEY`, `UNSIGNED`). `ShoplineAsiaAuth.acceptInstallationToken` acts on `SIGNED_BODY` only and deletes on revocation with `TokenStore.deleteIfUnchanged`. The starter gives an `UNSIGNED` delivery only to a `WebhookHandler` whose `acceptsUnsigned()` is true; its own token handler is none. The unsigned handshake is unchanged and reaches no handler | `WebhookEndpointTest.shoplineAsiaUnsignedTokenEventsChangeNoCredential` (endpoint and unsigned mode on: a forged create and a forged revoke for a known merchant leave the token store as it was), `.shoplineAsiaSignedRevocationDeletesOnlyTheTokenItNames`, `.deliveriesSayHowTheyWereAuthenticated`; `ShoplineAsiaAuthTest.anUnsignedTokenEventChangesNothing`, `.aRevocationDeletesOnlyTheTokenItNames`, `.keepsInstallationTokens` (corrected); kit `WebhookReceiveContract.aGenuineDeliverySaysHowItWasAuthenticated` on all four and the fake |
| 2 | Raw Shopify GraphQL can repeat an unkeyed mutation after 5xx (critical) | Fixed | `2b34207`, `19bb474` | `GraphQlOperationInspector` reads the document with a parser of its own: safe only when every root field of every mutation has `@idempotent(key:)` or `idempotencyKey:` with a non-blank string literal or a variable whose value is a non-blank string. An alias, a selection, `null`, `""`, a key below the root field, a fragment as a root selection and a document it cannot read are unsafe | `GraphQlOperationInspectorTest.aliasOrSelectionIsNoKey`, `.emptyLiteralsAreNoKey`, `.everyRootFieldNeedsItsKey`, `.unreadableDocument`; over the wire `ShopifyReplayTest.aRawMutationWithoutARealKeyOnEachOfItsRootFieldsIsSentOnceAfterA502` |
| 3 | Credentialed writes follow redirects (high) | Fixed | `c6735fb` | The transport follows no redirect; `ApiCallExecutor` fails a 3xx with kind `TRANSPORT`, its status, and the origin of `Location` only in the message | `RedirectTest` (3): a 307 to a second mock server, which gets no request; 301 to 308 for a safe read; the transport itself returns the 3xx |
| 4 | An empty Cafe24 key authenticates an empty header (high) | Fixed | `92b6cad` | `Cafe24App` refuses a blank `webhookKey`; the verifier refuses a blank header whatever is configured; assurance `SHARED_KEY` | `Cafe24WebhookReceiveContractTest.aBlankKeyIsRefusedWhenTheAppIsConfigured…`, `.aBlankHeaderIsRefusedWhateverIsConfigured`; `WebhookEndpointTest.cafe24WithABlankKeyDoesNotStart` |
| 5 | SH updates whichever fulfillment ID is supplied (high) | Fixed on SH; no kit scenario (section 6) | `8461bfc` | `updateTracking` always reads the fulfillment first and fails with `NOT_FOUND` when its order is not the one named, for a complete and a partial update. It is two requests now also for a complete update | `ShopifyAdapterWireTest.aTrackingUpdateForAFulfillmentOfAnotherOrderWritesNothingWhetherItIsCompleteOrPartial`, `.aFulfillmentIsCreatedAndItsTrackingUpdatedWithTheMutationsThatAreNotV2` (corrected: 4 requests) |
| 6 | Both SH inventory mutations omit a field required on the wire (high) | Fixed | `8461bfc` | `changeFromQuantity` is always sent: `ShopifyInventory.changeFromQuantity(n)` of the caller, otherwise an explicit `null`. Generated GraphQL inputs can send an explicit null (section 2) | `ShopifyAdapterWireTest.anInventoryAdjustmentIs…` (corrected), `.inventoryWritesAlwaysCarryChangeFromQuantityAsNullOrAsTheQuantityTheCallerExpects`; kit scenarios `inventory-set`, `inventory-adjust` (4 request fixtures corrected) |
| 7 | A shop currency change invalidates the money guard (high) | Fixed, with the race the decision accepts | `1e70612` | `spi.StoreFactCache`: a value is trusted for `STORE_CURRENCY_MAX_AGE` (five minutes) on `CommerceRuntime.clock()` and read again with the first use after that. SH (currency), SG (currency), SA (language and currency), C24 (shops). The Javadoc of `StoreFactCache` and of the four holders says what race remains | Kit `ProductContract.theStoresCurrencyIsReadAgainForAWriteAfterFiveMinutes`, scenario `product-create-currency-reread` on all four (it failed on all four before the adapters changed) and the fake; `StoreFactCacheTest` (4) |
| 8 | Concurrent deletion or reauthorization can lose to an old refresh (high) | Fixed | `2e6d2a2` | `InMemoryTokenStore.refreshExclusively` replaces only the token the refresh started from and otherwise returns what is stored; `TokenStore` Javadoc defines the same for a shared store; new `deleteIfUnchanged` | `InMemoryTokenStoreTest.aRefreshThatEndsAfterADeleteDoesNotResurrectTheToken`, `.aRefreshThatEndsAfterANewAuthorizationDoesNotOverwriteIt`, `.deletesOnlyTheTokenNamed`; `AccessTokenProviderTest.aRefreshOvertakenByADeleteIsNotReportedOrStored`, `.aRefreshOvertakenByANewAuthorizationYieldsTheNewGrant` |
| 9 | SH can silently ship a subset of requested lines (high) | Fixed | `8461bfc` | `allocate` checks every requested line by itself: a quantity must be met in full, "all that is left" needs at least one unit | `ShopifyAdapterWireTest.aFulfillmentOfSeveralLinesIsNotCreatedWhenOneOfThemCannotBeFulfilledAsRequested` (4 requests, no mutation), `.aFulfillmentOfTheLinesThatCanAllBeFulfilledIsCreated` |
| 10 | Credentials are exposed by diagnostic objects (high) | Fixed | `c6735fb`, `e0344fc` | Redacted `toString` of `HttpCall`, `HttpResult`, `RestCall`, `RestResponse`, `GraphQlCall`, `GraphQlResult`, `WebhookRequest`. `CallEvent.responseHeaders` holds the headers of `CallEvent.DIAGNOSTIC_HEADERS` and those an executor adds with `diagnosticHeaders(..)`. Generated models print no value (rule in section 2) | `SecretsInDiagnosticsTest` (6: a token, a client secret and a refresh token in a query, the Cafe24 key, a cookie, a password); `GeneratedClientOnCoreTest.aGeneratedModelPrintsTheNamesOfItsMembersAndNoValue` (a generated password and access token); fixture `GeneratedClientTest.aGeneratedRecordPrintsTheNamesOfItsFieldsAndNoValue` |
| 11 | SA OAuth accepts an uncorrelated callback (high) | Fixed | `cd692e0` | With an expected state, the callback must carry the same non-blank state. `complete(Map, state)` (merchant not known) requires a state and throws `IllegalArgumentException` without one | `ShoplineAsiaAuthTest.refusesACallbackThatIsNotCorrelatedWithTheSession`, `.namesTheStoreFromTheTokenAnswer` (corrected) |
| 12 | SA signs one representation and exposes another (medium) | Fixed as far as the documentation decides (section 4) | `cd692e0` | `ShoplineAsiaCanonicalJson`: a duplicate key is refused; numbers as JavaScript writes the parsed number; keys in the order of a JavaScript object. `json()` and `payloadAs` read the canonical text | `ShoplineAsiaCanonicalJsonTest.writesNumbersAsJavaScriptDoes` (corrected), `.spellsNumbersLikeJavaScript`, `.refusesDuplicateKeys` (corrected), `.ordersIntegerLikeKeysNumerically`, `.refusesMalformedNumbers`; `ShoplineAsiaWebhookVerifierTest.numbersAreSignedAsJavaScriptWritesThem` (corrected), `.refusesADuplicateKeyEvenWhenTheSignatureOfTheLastValueMatches`, `.consumersReadTheSignedRepresentation` |
| 13 | Unbounded buffering before verification (medium) | Fixed | `e044989`, `c6735fb` | Endpoint: `commerce.webhook.max-body-size` (5 MB), checked on the declared length and while reading, 413. Transport: a response is read up to `maxResponseBytes` (64 MiB; `commerce.http.max-response-size`), counted after decompression | `WebhookControllerTest.refusesABodyOverTheLimitBeforeBufferingIt` (a chunked body of 5 MB: 1,001 bytes are read), `WebhookEndpointTest.refusesABodyOverTheConfiguredLimit`; `ReactorNettyHttpTransportTest.refusesAResponseOverTheLimit` (gzip and chunked) |
| 14 | Refresh success is observable before durable storage succeeds (medium) | Fixed | `2e6d2a2` | `REFRESHED` is reported after the store returned the new token. A store failure after the platform answered is `ErrorKind.TOKEN_NOT_SAVED` and `TokenEvent.Outcome.NOT_SAVED` | `AccessTokenProviderTest.aStoreFailureAfterTheRotationIsItsOwnError`, `.aStoreFailureBeforeTheRefreshIsPassedOn` |
| 15 | Token refill can count elapsed time twice (medium) | Fixed | `321d435` | Permits and restore time are one immutable value behind one `AtomicReference`; a request below one token, a capacity or rate that is not positive and a negative wait throw `IllegalArgumentException` | `LeakyBucketThrottleTest.restoresElapsedTimeOnceUnderConcurrency` (8 threads, 3,000 rounds; failed before), `.rejectsInvalidArguments`, `.grantsEachPermitOnceUnderConcurrency` |
| 16 | Normalisation can change the wire media type (medium) | Fixed | `e0344fc` | `CommonRules.keepJsonBodies` keeps the JSON media type under its own name and marks the operation, and the generated method sends it as `Content-Type` or `Accept`; several JSON media types fail generation unless they are the same schema and one is `application/json` | `SpecNormaliserTest.aBodyKeepsItsJsonMediaTypeOnlyAndUnderItsOwnName` (corrected), `.aBodyWithSeveralJsonMediaTypesIsRefused…`; `GeneratedClientOnCoreTest.anExplicitNullIsSentAsAKeyAnUnsetMemberIsAbsentAndTheMediaTypeIsTheSpecifications` |
| 17 | Release automation still targets the old publication (medium) | **Not this Task's** | — | Belongs to the release Task (`.github/workflows/ci.yml`, `scripts/deploy-maven-central.sh`) | Open |
| 18 | Create success can identify the wrong variant or silently skip requested data (medium) | Fixed | `31354ea` | `ErrorKind.PARTIAL_WRITE` and `CommerceException.resourceId()`. SA: the new variation is the one with the request's option values (in any order) or else its SKU; otherwise the call fails with the product's ID. C24: a create whose read-back or SKU write fails, or that finds no single variant for the SKU, fails with the product's number | `ShoplineAsiaAdapterTest.aCreatedVariationIsIdentifiedByItsOptionValuesOrItsSku`, `.aCreatedVariationThatCannotBeIdentifiedIsAPartialWrite`; `Cafe24AdapterTest.aCreateThatWroteTheProductButNotItsSkuFails…`, `.aCreateWhoseSkuWriteFailsNamesTheProductThatExists` |
| 19 | GraphQL one-of and OpenAPI requiredness can disappear at the Java boundary (medium) | Fixed | `e0344fc` | Section 2 | `GeneratedClientOnCoreTest.aRequestWithoutARequiredQueryValueBodyOrMemberIsNotBuilt`, `.anExplicitNullIsSentAsAKey…`; fixture `GeneratedClientTest.aOneOfInputTakesExactlyOneField`, `.anInputFieldCanBeSentAsAnExplicitNullAndAnUnsetOneIsAbsent`; `SpecNormaliserTest.aSchemaWithANullableMemberIsMarkedForTheModelTemplate` |
| 20 | Verified deliveries retain mutable body bytes (medium) | Fixed | `c6735fb`, `92b6cad` | `WebhookRequest` copies the body when it is made and with every `body()`, and its maps are immutable; the four verifiers keep one copy and hand out copies; `json()` is a new tree with every call | `WebhookRequestTest` (2); kit `WebhookReceiveContract.aVerifiedDeliveryIsASnapshotThatAHandlerCannotChange` on all four and the fake; `Cafe24WebhookReceiveContractTest.theParsedBodyCannotBeChangedForTheNextHandler` |
| 21 | Worker permissions travel with the repository (low) | **Not this Task's** | — | The coordinator removes the tracked `.claude/settings.json` before the merge | Open |

The notes of the review's coverage table:

| Note | Promise it was checked against | State |
| - | - | - |
| Reactor Netty's own retry: "use `disableRetry(true)` for strict policy ownership" | The Task | **Fixed** (`c6735fb`). The transport's retry is off. `RetryPolicy.STANDARD` now sends a `SAFE` call again after a dropped connection (reset, or closed before the response), otherwise a read on a stale pooled connection would fail. A write in that situation fails with kind `TRANSPORT`, also when nothing of it was written. `TransportResendTest` (6, two of them new, one corrected: `aSafeGetOnAPooledConnectionThatIsResetIsSentOnceToo` held the old rule), `TransportRetryPolicyTest` (3), `RestClientRetryPolicyTest.droppedConnectionIsRetriedForRead` |
| A `Retry-After` above 30 seconds is declined, and retries stop after three | Guide `27`, section 5 rule 1, and the decision of Task `F2` (`34-foundation-changes.md`): a wait is never cut short | **Not a defect, by design.** Unchanged. The Javadoc of `RetryPolicy` states both limits |
| The per-store throttle map never removes entries | Design: one throttle per store for the life of the executor | **Declined.** The map has one small object per store that was ever called, so it is bounded by the number of stores; removing an entry would drop the bucket state the platform reported, and the next call would start from a full bucket. The Javadoc of `ApiCallExecutor` now says it |
| OpenAPI unknown enum values lose their raw value | Design `20`, lines 758 and 942: "the platform's raw value is always in the extension" | **A defect, fixed** (`801126d`). A generated model keeps the raw text of an enum member (`get<Member>Raw()`), also through a copy with the SDK's mapper. SA's order and fulfillment mapping reads it. `ShoplineAsiaAdapterTest.anUnknownStatusKeepsItsRawValueInTheExtension`; `GeneratedClientOnCoreTest.aGeneratedReadGoesThroughThePipeline…`. Not covered: an enum inside a list (SA's webhook topics) still reads an unknown value as `UNKNOWN_TO_SDK` without its text |
| Money inputs mapped to `BigDecimal` can be serialised as strings | Report `26`, type table: `string` with format `number` is a `BigDecimal` written as a JSON string, which is how a rule types money that the platform sends as a string | **Not a defect, by design**; whether Cafe24 accepts it in a request is live item C-23 |
| Legacy sample row 66 (null callback parameters): "No" | Ledger `41` | **A defect, fixed** (`19bb474`): a signed callback without a code was sent to the token endpoint. Section 3 |
| Legacy sample rows 80 and 89: "Partial"; 72: "Indirectly"; 90: "generated calls only" | Ledger `41` | Assertions restored or the ledger corrected, section 3 |
| "The starter currently does expose a named, replaceable mapper" (a dropped-row explanation) | Ledger `41`, row "An application replaces the SDK mapper …" | **Not changed.** The row is about replacing the mapper the SDK itself uses; the bean `commerceObjectMapper` hands that mapper out and replacing the bean does not change the runtime's. Left as written; the review's remark is recorded here |

## 2. What a caller notices

### Public API of the core and the platform modules

| Change | Who is affected |
| - | - |
| `VerifiedWebhook.assurance()` (new abstract method) and `webhook.WebhookAssurance` | An application's own `VerifiedWebhook` or `WebhookVerifier` implementation |
| `VerifiedWebhook.body()` and `WebhookRequest.body()` return a copy; `WebhookRequest.headers()` and `.query()` are immutable; `json()` is a new tree with every call (Cafe24 returned the same tree) | Code that kept or changed the arrays |
| SA: `json()` and `payloadAs` read the canonical text, so a number written `10.0` reads as `10`; a body with a duplicate key is refused | SA webhook handlers |
| `TokenStore.deleteIfUnchanged(store, expected)` (new abstract method); the contract of `refreshExclusively` (replace only the token the refresh started from) | Every `TokenStore` an application wrote. `45-starter-configuration.md`, section 7, has the new contract and sketch |
| `ErrorKind.TOKEN_NOT_SAVED`, `ErrorKind.PARTIAL_WRITE`; `CommerceException.resourceId()`; `TokenEvent.Outcome.NOT_SAVED` | A `switch` over the enums |
| A 3xx fails with kind `TRANSPORT` and the status; it was followed | Nobody on the four platforms as documented; live item all-3 |
| A `SAFE` call is sent again after a dropped connection; a write on a stale pooled connection fails with `TRANSPORT` where Reactor Netty had silently used another connection | Callers that count requests; live item all-2 |
| `CallEvent.responseHeaders` is an allowlist (`CallEvent.DIAGNOSTIC_HEADERS` plus `ApiCallExecutor.Builder.diagnosticHeaders`) | A listener that read another header |
| `toString` of `HttpCall`, `HttpResult`, `RestCall`, `RestResponse`, `GraphQlCall`, `GraphQlResult`, `WebhookRequest` prints names and lengths only | Logs |
| `LeakyBucketThrottle` throws `IllegalArgumentException` for a request below one token, a capacity or rate that is not positive, a negative wait | A caller that passed 0 |
| `CommerceRuntime.Builder.clock(..)`, `.maxResponseBytes(..)`; `CommerceRuntime.clock()`; `ReactorNettyHttpTransport(connect, response, maxResponseBytes)`; `spi.StoreFactCache`; `graphql.GeneratedRecords` | New |
| `GraphQlOperationInspector.isMutation` answers true for a document it cannot read; `replaySafety` is `UNSAFE` for more documents (finding 2) | Raw GraphQL callers: fewer automatic resends |
| `Cafe24App` throws for a blank `webhookKey` | A configuration with `commerce.cafe24.webhook-key=` (empty) no longer starts |
| `ShoplineAsiaAuth.complete(Map, state)` throws without a state; a callback without the expected state is refused | SA OAuth, live item SA-28 |
| `ShopifyInventory` has a third component `changeFromQuantity`; factories `changeFromQuantity(int)`, `withIdempotencyKey(..)` | Code that called the two-argument constructor |
| SH `fulfillments().updateTracking` is always two requests and fails with `NOT_FOUND` for a fulfillment of another order; `fulfillments().create` fails where it shipped a subset | SH callers |
| SH `ShopifyAuth.complete` refuses a null parameter map and a callback without a code | — |
| SA `variants().create` and C24 `products().create` can fail with `PARTIAL_WRITE` where they reported success | Callers: read `resourceId()` before trying again |
| Starter: `WebhookHandler.acceptsUnsigned()` (default false); 413; keys `commerce.webhook.max-body-size`, `commerce.http.max-response-size`; `WebhookController(verifiers, handlers, maxBodyBytes)` | An SA integration by staff token: its handlers get nothing until they override `acceptsUnsigned()` |
| Kit: `WebhookReceiveContract.assurance()` (abstract), two more scenarios there; `ProductContract.theStoresCurrencyIsReadAgainForAWriteAfterFiveMinutes`; `ContractBackend.advanceClock`; `MockContractBackend.clock()` | A platform's kit subclasses |

### The generated clients (regenerated: SG Admin, SA OpenAPI and Storefront, C24 Admin, Front and Customer; SH Admin and Storefront GraphQL, SG Storefront GraphQL)

**The rule for `toString`**, the smallest that is safe: a generated OpenAPI model and a generated GraphQL record print the
name of their type and the names of the members that are set, never a value: `UpdateACustomerBody[set: email, password]`.

OpenAPI clients:

| Change | Extent |
| - | - |
| `<Operation>Request.Builder.build()` throws `NullPointerException` when a query parameter the specification requires, or a required body, is missing (it did so for path parameters only) | 45 API classes have such a check |
| `<Model>.Builder.build()` throws `NullPointerException` when a member the specification requires in a request is missing. Schemas no request uses have no required member, as before | 380 model classes |
| For a `nullable` member: `Builder.<member>SentAsNull()` sends `"key": null`; a member that is not set, or set to a Java null, is absent, as before. A member that is required and nullable needs a value or `…SentAsNull()` | SA only: 54 model classes (27 schemas of the OpenAPI and 27 of the Storefront specification declare a `nullable` member); SG and C24 declare none. Only a property the specification declares `nullable` gets the method, not every property the generator calls nullable (one without a type) |
| For a member whose type is a generated enum: `get<Member>Raw()`, the text the platform wrote, also for a value without a constant. Such a member is written back as it was read | 189 model classes |
| Media types | No operation of the three platforms changed: every body is `application/json` |
| SG: `DeleteAVariantRequest` has no `body` any more and `DeleteAVariantBody` is gone. The published specification declares a required request body there whose schema is the error envelope (`code`, `message`); with required bodies checked, every delete would have had to send it. `ShoplineGlobalRules` removes it and fails the build if the schema changes | 1 operation |
| SG: `PaymentSuccessfulNoticeRequest` needs its body and the body its five members | 1 operation; other operations with a required body likewise |

Not checked: a required header parameter (none is left after the authorizer's headers are removed).

GraphQL clients:

| Change | Extent |
| - | - |
| Every input record has one more component, `Set<String> sentAsNull`, last in its constructor; `Builder.sentAsNull("field")` names a nullable field to send as an explicit null. A name that is no nullable field, or a field that also has a value, throws `IllegalArgumentException` | Every input type. Code that called a record constructor directly must add the argument (`null` for none); builders are unchanged |
| A `@oneOf` input throws `IllegalArgumentException` when it is made with none or several fields, from the builder and from the constructor | SH Admin and Storefront one-of inputs |
| `toString` as above, for object types, inputs and `Unknown` | All |

## 3. The ledger of replaced Shopify tests (`41-shopify-test-ledger.md`)

All 193 rows marked "R" were read against the behaviour their legacy test names. For the rows below the replacement
did not assert the same wire behaviour; the others stand as written. The audit read the test names and the
assertions it knew from this Task's work and from the review's sample, not every replacing test line by line
(section 6).

| Ledger row (legacy test) | What was wrong | Now |
| - | - | - |
| Should adjust quantities with inventoryAdjustQuantities, an idempotency key and changeFromQuantity (`InventoryIntegrationTest`) | The row said the adapter sends no `changeFromQuantity` because it is optional; the wire test and the fixtures `inventory-set/04-request.json`, `inventory-adjust/04`, `06`, `08` asserted its absence | Behaviour restored (finding 6), the test and four fixtures corrected, the row corrected |
| Should adjust quantities with inventoryAdjustQuantities and an idempotency key (`InventoryServiceTest`) | The same replacement | Row notes the key on the wire |
| Should reject null parameters in validateCallback (`ShopifyOAuthTest`; review sample row 66, "No") | The replacement sent no callback with a part missing, and a signed callback without a code went to the token endpoint | `ShopifyAuth.complete` refuses it; `ShopifyAuthTest.aCallbackWithAMissingPartIsRefusedBeforeAnyRequest`; row corrected |
| Should validate HMAC signature correctly (sample row 72, "Indirectly") | One accepted callback only | `ShopifyAuthTest.theSignatureCoversEveryParameterOfTheCallbackInTheOrderOfTheirNames` added (it passed at once: the code was right); row extended |
| shouldUseConfiguredApiVersionInStorefrontUrl (sample row 80, "Partial") | Read as an unchanged replacement; there is no version to configure | Row marked "changed by design" (`D-ver`); no assertion possible |
| Should wait as long as Retry-After says after a 429 (sample row 89, "Partial"), and the three other Retry-After rows | The replacement named has a lower bound of real time only | Rows now name the core tests that hold the exact wait in virtual time (`RestClientRetryPolicyTest.waitsForRetryAfter`, `GraphQLRetryPolicyTest.tooManyRequestsIsRetriedAfterRetryAfter`), which existed |
| Should not send a mutation again after a 502 when its idempotency key has no value (sample row 90) | True for generated operations only; the raw classification was defective | Finding 2; row names the inspector tests |
| Should handle concurrent REST requests (`RateLimitServiceTest`) | Named `LeakyBucketThrottleTest`, which had no concurrent test | Two concurrent tests added; the second found finding 15 |
| Should cancel an order with reason, restock and refundMethod | Said `refundMethod` is not sent; since decision 1 it always is | Row corrected (wording only) |
| Should create a fulfillment with fulfillmentCreate, not fulfillmentCreateV2 | — | Row notes the four requests |

## 4. SHOPLINE Asia's canonical JSON: what the documentation decides

Source: https://shopline-developers.readme.io/docs/webhook-signature.md (read again on 2026-12-09; the page is of
2025-11-12). It defines the signed text by the code of a JavaScript receiver: `sortByKeys(req.body)`, then
`JSON.stringify`, then `timestamp + ":" + text`, HMAC-SHA256 in hex. It says the payload "should be sorted by its
key alphabetically", names no sort function, says nothing of arrays, duplicate keys or key order beyond that, and
has one statement on numbers: a receiver that parses `"quantity": 10` into `10.0` computes another signature. Its
table of escapes (`<` to `<`, `>` to `>`, `&` to `&`) is headed "example for ref.". Its test
vector has strings and lower-case keys only.

What was implemented: the text the documented receiver computes. So a number is written as JavaScript writes the
number it parsed (`10.0` is `10`, as the review said, and as the page's own warning implies), and keys are in the
order of a JavaScript object filled in sorted order (integer-like keys first, by number). The test that held
`10.0` as `10.0` is corrected. The documented test vector still verifies.

Only a live delivery can settle (live item SA-27):

1. whether `sortByKeys` sorts the objects inside an array (done here: they are sorted);
2. the order of keys that are not lower-case ASCII (code units here), and whether an integer-like key occurs at all;
3. whether SHOPLINE sends a fraction, an exponent or an integer beyond 2^53, and whether its own signer writes them
   as a JavaScript receiver does (if its signer is not JavaScript, `10.0` may be signed as `10.0`);
4. whether `<`, `>`, `&` and characters outside ASCII are signed literally;
5. that no genuine delivery has a key twice (such a body is now refused).

## 5. Evidence

`./gradlew clean build integrationTest --rerun-tasks` at `0a89a50` (the last commit that changes code or tests;
this report changes documents only), three times in a row: BUILD SUCCESSFUL in 1m 35s, 1m 31s and 1m 37s, 100
tasks executed each, no failed test. Three runs at `b937994` had passed in a row before that (1m 36s, 1m 37s,
1m 42s); they were repeated because writing this report found one more defect of this Task's own generator
change, fixed in `0a89a50`: a generated model offered `…SentAsNull()` for every member the generator calls
nullable (88 classes of C24 and SA with a member without a type), and only the 54 classes with a declared
`nullable` member could send the null, so in the other 88 the method did nothing.

One run before all of them failed, and the failure is not hidden: `TransportResendTest.anUnsafePostOnAPooledConnectionThatIsResetIsSentOnce`
found the POST answered as the first request of a second connection. It had been sent once. The test assumed that
the pool has the warm-up's connection back when the next request starts; the pool gets it back a moment after the
response reaches the caller, and under load the next request can open a second connection. The five tests of
that kind now repeat such a round (every round still asserts that the request reached the server once) and fail
if no round in 50 uses a pooled connection (`b937994`). No assertion on duplicates was removed.

Test counts from the result files of the third run:

| Module, task | Before (`9d474f2`) | After | Skipped | Why |
| - | - | - | - | - |
| `core` `test` | 278 | 318 | 2 | Inspector 4; `RedirectTest` 3; `TransportRetryPolicyTest` 3; `TransportResendTest` +2; transport limit 1; `RestClientRetryPolicyTest` +1; `SecretsInDiagnosticsTest` 6; `WebhookRequestTest` 2; token store 3 and provider 4; throttle 3; `StoreFactCacheTest` 4; kit on the fake: webhook 2, currency 2 (two profiles) |
| `shopify` `test` | 155 | 165 | 2 | Kit 3 (webhook 2, currency 1); wire tests 4; auth 2; replay 1 |
| `shopline-global` `test` | 148 | 151 | 2 | Kit 3 |
| `shopline-asia` `test` | 130 | 145 | 2 | Kit 3; canonical JSON 4; verifier 2; auth 3; adapter 3 |
| `cafe24` `test` | 115 | 123 | 0 | Kit 3; webhook 3; adapter 2 |
| `spring-boot-starter` `test` | 56 | 62 | 0 | Endpoint 5; controller 1 |
| `build-logic` `test` with its fixtures | 38 + 12 + 11 | 40 + 15 + 11 | 0 | Normaliser 2; GraphQL fixture 3 |
| `openapi-client-test` `test` | 8 | 11 | 0 | 3 |
| every `integrationTest` | 0 | 0 | 0 | no test has the tag |
| **Sum** | **951** | **1041** | 8 | |

No count is lower. The 8 skips are the kit's assumption about required extensions, as before. No test was
disabled or deleted.

Tests that asserted a defect and were corrected (each carries a comment "Corrected by the review of 2026-12-09"):

| Test | Asserted | Now |
| - | - | - |
| `ShoplineAsiaCanonicalJsonTest.copiesNumberText` | `10.0` stays `10.0` | `.writesNumbersAsJavaScriptDoes` |
| `ShoplineAsiaCanonicalJsonTest.keepsLiterals` | the last value of a repeated key stays | literals only; `.refusesDuplicateKeys` |
| `ShoplineAsiaWebhookVerifierTest.numbersAreSignedAsWritten` | `10.0` does not carry the signature of `10` | `.numbersAreSignedAsJavaScriptWritesThem` |
| `ShoplineAsiaAuthTest.namesTheStoreFromTheTokenAnswer` | a callback without a state completes the flow | the callback carries the state |
| `ShoplineAsiaAuthTest.keepsInstallationTokens` | unsigned deliveries save and delete tokens | signed deliveries do; `.anUnsignedTokenEventChangesNothing` |
| `ShopifyAdapterWireTest.anInventoryAdjustmentIs…` and the four request fixtures | variables without `changeFromQuantity` | with `"changeFromQuantity":null` |
| `ShopifyAdapterWireTest.aFulfillmentIsCreatedAndItsTrackingUpdated…` | three requests | four: the read before the tracking update; fixture pair 04 added, the former 04 is 05 |
| `SpecNormaliserTest.aBodyKeepsItsJsonMediaTypeOnly` | `application/vnd.api+json` becomes `application/json` | it stays, and the operation is marked |
| `TransportResendTest.aSafeGetOnAPooledConnectionThatIsResetIsSentOnceToo`, `RestClientRetryPolicyTest.readIsNotRetriedWithoutServerError`, `GraphQLRetryPolicyTest.otherFailuresAreNotRetried` | a safe read is not sent again after a connection reset | it is, by the policy; a timeout and a refused connection are not |
| `ShoplineGlobalAdminApiTest.anOperationOfThePaymentsAppServerGoesToItsOwnBasePath` | a request without its required body is built | the body is given; without it the build fails |

## 6. Still open

- **Finding 17**, the release automation, and **finding 21**, the tracked `.claude/settings.json`: not this Task's.
- **No kit scenario for the fulfillment parent check (finding 5).** It is fixed and tested on Shopify, where the
  review found it. A scenario for all four adapters needs a fulfillment that belongs to another order than the
  one named, which the kit's seeds do not have, and per platform the platform's own refusal as a fixture (SG and
  C24 name the order in the request, SA's fulfillment is the order). Not written; the review's inspection table
  found no such defect on the other three.
- **No kit scenario that changes the store's currency.** The kit scenario shows the second read after five
  minutes; that the new value is then the one compared is held by `StoreFactCacheTest`, not per adapter.
- **The ledger audit** (section 3) covered all 193 replaced rows by their descriptions and the review's sample by
  their assertions; it did not re-read every replacing test. The rows that name `GV`, `FD` and `UE` (validation
  against the schema and reading of fixtures) assert that an operation is valid and a response readable, not what
  the adapter sends: for the operations the adapter does not use that is all the SDK has.
- **An enum inside a list** of a generated OpenAPI model keeps no raw value (SA's webhook topics).
- **A write on a stale pooled connection** fails with `TRANSPORT` and is not sent again, also when nothing of it
  was written. The transport cannot tell the caller that nothing was written. Live item all-2 measures how often.
- **A required header parameter** of a generated request is not checked.
- **SA OAuth**: if the authorization server does not return `state`, the flows that pass one fail (SA-28).
- **The pool timing** that the resend tests no longer depend on is still assumed by `ReactorNettyHttpTransportTest.reusesConnection`
  and Shopify's `consecutiveRequestsReuseTheConnection`: they can fail under load for the same reason. Not changed:
  they are about reuse itself.
- The live items of this Task are in `52-live-checklist.md`, section 5a (13 items).
- `./gradlew javadoc`, the publish tasks and a build on JDK 17 were not run. `46-starter.md` and the adapter
  reports `40` to `44` were not edited and describe the state before this Task.

## 7. Commits

| Commit | What |
| - | - |
| `96a4fc5` | The review and the owner's decision (the coordinator's two files) |
| `2b34207` | Finding 2 |
| `c6735fb` | Findings 3, 10 (core), 13 (transport), 20 (`WebhookRequest`); retry ownership |
| `2e6d2a2` | Findings 8, 14 |
| `321d435` | Finding 15 |
| `92b6cad` | Findings 1 (assurance), 4, 20 (verifiers) |
| `cd692e0` | Findings 1 (credential handler), 11, 12 |
| `1e70612` | Finding 7 |
| `e044989` | Findings 1 (handlers), 13 (endpoint) |
| `e0344fc` | Findings 10 (generated models), 16, 19 |
| `8461bfc` | Findings 5, 6, 9 |
| `31354ea` | Finding 18 |
| `801126d` | Coverage note: raw enum values |
| `19bb474` | The ledger and the assertions it restored |
| `b937994` | The resend tests no longer depend on the pool's timing |
| `f710941` | Live checklist, starter reference, foundation guide |
| `0a89a50` | Finding 19: the explicit null only where the specification declares `nullable` |

The full build ran at the end of the work and at several points in between, not at every commit. `92b6cad` alone
does not compile `shopline-asia` (its verifier gets `assurance()` in `cd692e0`).

## 8. Deviations

| What | Why |
| - | - |
| `RetryPolicy.STANDARD` changed: a `SAFE` call is sent again after a dropped connection | The Task: with the transport's retry off, a safe read on a stale pooled connection must still succeed. Report `53` had left that rule to the owner |
| Two new error kinds and `CommerceException.resourceId()` | The Task asked for an error kind of its own for a save that failed after a rotation, and for an error that carries the created product's ID |
| `WebhookHandler.acceptsUnsigned()` in the starter, default false | Finding 1 asks for unsigned events to reach the application through a distinct, untrusted way. An integration by staff token must opt each handler in |
| `ShopifyInventory.changeFromQuantity` | Finding 6 offers "a caller-approved expected quantity"; without it the explicit null is the only value |
| `ShoplineGlobalRules` removes the request body of `delete-a-variant` | With required bodies checked (finding 19) the published declaration would make the adapter's delete fail or send the error envelope |
| The fulfillment parent check has no kit scenario | Section 6 |
| The SHOPLINE Asia documentation was read through the `web-fetch` agent, which stands in for WebFetch | This session has no WebFetch tool of its own |
| One shell `for` loop (over `git show`) was used to read twelve existing fixture files | Against the working rules; noticed afterwards. Nothing in the repository was changed through the shell |
| A few `git grep --no-index` calls read generated files and test results under `build/` | Read-only; the Grep tool was not offered in this session |
| The owner's knowledge base was not used | `~/kb/projects/shopify-sdk-graphql-java.md` (the name of the remote) does not exist |
