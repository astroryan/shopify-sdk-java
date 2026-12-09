# 63 — The fixes of the second independent code review (Task `X4`)

Written on 2026-12-10 on branch `feature/multi-commerce-sdk`, on top of `c9f9c8f`. The Task fixed the 12
findings of `62-codex-rereview.md`, which the owner decided to fix in full (`22-owner-decisions.md`, "Decisions
of 2026-12-10"), and the four extra items the coordinator took from the review's coverage section.

**Nothing here was checked against a store.** Short names: SH = Shopify, SG = SHOPLINE global, SA = SHOPLINE
Asia, C24 = Cafe24. "Kit" is the contract kit. Commits are in section 9.

## 1. One row per finding and per extra item

Every test named here was written or corrected by this Task. For each fix at least one of them fails on the
code before the fix; where a test of the row does not, the row says so. That was established by reading the
old code against the test, not by running the old revision.

| # | Finding (severity) | State | Commit | What changed | Tests |
| - | - | - | - | - | - |
| 1 | Raw GraphQL can replay an unkeyed write: a comment ended by a carriage return hid the mutation (critical) | Fixed | `c06664a` | `GraphQlOperationInspector` is rewritten as a lexer and a parser of the GraphQL specification (October 2021) for an executable document. Ignored between tokens are exactly BOM, tab, space, LF, CR, comma and comments, which end at LF or CR; `Character.isWhitespace` is not used for the grammar. Everything else is unsafe: a character or token the grammar does not have, a token at a place it does not allow, a definition that is not an operation or a fragment (also a description), input left over, an end of input inside a construct, nesting deeper than 200. It still judges every mutation of the document, whichever `operationName` selects (the conservative case the review accepts) | `GraphQlOperationInspectorTest.commentsEndWithEveryLineTerminator` (LF, CR, CRLF before and inside a mutation), `.commentsAtEveryPosition` (a comment between any two tokens, three line endings), `.stringsAndBlockStrings` (`#`, braces and the key's name in 13 strings), `.grammarOfAnExecutableDocument`, `.invalidDocuments` (more than 150 invalid documents, each unsafe and counted as a mutation); `GraphQlInvokerTest.doesNotReplayAMutationBehindACommentWithAnyLineEnding` and `ShopifyReplayTest.aRawMutationBehindACommentThatEndsWithACarriageReturnIsSentOnceAfterA502` (mock server: one request after a 502) |
| 2 | Replay safety can describe other variables than those sent; the directive counted on any field (high) | Fixed | `c06664a` | `GraphQlInvoker` writes the body once and judges a raw document by reading **those bytes** back (document and variables). A raw mutation is safe only for a root field that a `GraphQlIdempotency` names: the generator writes the names into `<Client>Mutations` (`IDEMPOTENCY_DIRECTIVE_FIELDS`: the mutations whose description names the directive; `IDEMPOTENCY_KEY_ARGUMENT_FIELDS`: those with a scalar argument of the key's name), and `Shopify` passes them. Core names no platform; an invoker without the list sends no raw mutation again. From `shopify/spec/admin-2026-10.json`: 16 of 537 mutations document `@idempotent`, 2 have the argument; Storefront: no directive, 1 argument. The directive twice, either form on a field of the other list, and a key inside an input object are unsafe (section 3) | `GraphQlInvokerTest.judgesTheVariablesThatAreSent` (a map that answers differently after it was written), `.replaysARawMutationWithAKeyTheSchemaSupports`; `GraphQlOperationInspectorTest.onlyFieldsTheSchemaNames`; `ShopifyReplayTest.aRawMutationIsSentAgainOnlyForARootFieldTheSchemaNamesForItsKey`, `.theMutationsThatTakeAKeyAreThoseTheStoredSchemaDocuments`; fixture `GeneratedClientTest.theMutationsThatTakeAnIdempotencyKeyAreListedFromTheSchema` |
| 3 | An older signed installation event can overwrite a newer credential (high) | Fixed as the owner decided | `a639c8a` | `VerifiedWebhook.signedAt()` (SA: the timestamp header the signature covers). `TokenStore.updateAtomically` and `CredentialState`: the token with an event mark (`lastEventAt`, `revokedTokenDigest`) that outlives the token. `ShoplineAsiaAuth.acceptInstallationToken` applies both events in one atomic step by the rule of section 3 | `ShoplineAsiaAuthTest.anOlderCreateDoesNotReplaceANewerOne` (B, A leaves B), `.aRepeatedCreateAfterTheRevocationRestoresNothing`, `.eventsOfTheSameSecondAreDecidedByARule` (three pairs, both orders each), `.anEventThatCannotBeOrderedChangesNothing`, `.theTimeOfADeliveryIsTheOneItsSignatureCovers`; `InMemoryTokenStoreTest.updatesTheTokenAndTheMarkTogether`, `.theMarkOutlivesTheToken`, `.updatesOfOneStoreDoNotOverwriteEachOther` (8 threads) |
| 4 | Variation identity ignores option dimensions (high) | Fixed | `31cf130` | The created variation is the one whose options equal the request's per platform type (`color`, `size`, `custom_n`) and value in the default language (`ShoplineAsiaProductMapper.optionsByType`), and, when the request has a SKU, which carries that SKU. Anything else is `PARTIAL_WRITE` with the product's ID. The SKU alone no longer identifies a variation | `ShoplineAsiaAdapterTest.aCreatedVariationIsToldFromOneWithTheSameValuesOnTheOtherDimensions` (the review's case), `.aConflictOfOptionsAndSkuIsAPartialWrite` (four answers), `.aCreatedVariationIsIdentifiedByItsOptionsAndItsSkuTogether` (corrected, section 7) |
| 5 | Credential-bearing URLs and error detail reach diagnostics (high) | Fixed | `96ec455` | `model.DiagnosticText`: a record's text with every address in it reduced to scheme, host, port and path (`?***` for a query or fragment, user information removed). All 30 records of `model` print with it, so do `OpaqueExtension` and `ShopifyProduct`, and `Extensions.toString` applies it to whatever it holds. `AccessTokenProvider`'s `TOKEN_NOT_SAVED` message names the class of the store's exception and no longer its message; the exception is the cause. Search of the extension records: one URL member (`ShopifyProduct.onlineStoreUrl`, fixed), one key (`ShopifyInventory.idempotencyKey`, which is no credential and is printed), no token or secret | `SecretsInDiagnosticsTest.addressesOfTheUnifiedModel`, `.everyRecordOfTheUnifiedModel` (finds the records of the package on the class path and fills every String, URI, list, map, extension and nested record with an address that carries markers), `.tokenStoreFailure`, `.storeToken` (extended); `DiagnosticTextTest` (4); `ShopifyExtensionTextTest` |
| 6 | Concurrent refresh consumers can see different outcomes (medium) | Fixed | `96ec455` | `AccessTokenProvider` keeps one operation per (store, token seen): not cancelled with a caller, one notification, the same token or the same error object for every caller. `TokenStore` Javadoc: a store that shares a run gives all its callers the same result | `AccessTokenProviderTest.aCommitFailureIsTheSameErrorForEveryCaller`, `.aRefreshOutlivesTheCallerThatStartedIt`, `.aRefreshWithoutAnyCallerLeftIsStillReported` (these three fail before), `.twoCallersOfOneRefreshShareItsOutcome`, `.anEndedRefreshIsNotReused` (these two hold the new sharing in place and pass before) |
| 7 | Canonical numbers can reject a genuine signature (medium) | Fixed | `70da894` | `ShoplineAsiaCanonicalJson.javaScriptNumber`: the shortest digits are found exactly (the decimals below and above the exact value at each length, searched by halving; closest, then even). Short cuts that are exact: an integer below 2^53, and a token of at most 15 significant digits of a normal number. Overflow is refused, on purpose (section 3). Checked against node (section 4) | `ShoplineAsiaCanonicalJsonTest.writesNumbersAsAJavaScriptEngineDoes` (2,588 values, five spellings each), `.writesTheNumberOfTheReview`, `.decidesNumbersBeyondTheRange`, `.readsALongNumber` |
| 8 | Canonicalisation accepts text outside the JSON grammar (medium) | Fixed | `70da894`, `a639c8a` | A control character below U+0020 in a string is refused; a `\u` escape is exactly four of `0-9a-fA-F`. The Javadoc of `VerifiedWebhook.body()` and `.json()` and of the SA delivery says what each is, also for an integer beyond 2^53 | `ShoplineAsiaCanonicalJsonTest.refusesStringsOutsideTheGrammar`, `.followsTheGrammarOfJson` (more than 70 texts outside the grammar, 22 inside); `ShoplineAsiaWebhookVerifierTest.refusesBytesOutsideTheJsonGrammarWhateverTheirSignature`, `.anIntegerBeyondTheExactRangeIsSignedAsTheNumberItRoundsTo` |
| 9 | An explicit quantity can silently become "all available" (medium) | Fixed | `408bf4c` | `ShopifyFulfillmentOperations.allocate` keeps per order line a flag "all that is left" apart from a `long` sum of the quantities | `ShopifyAdapterWireTest.aQuantityIsNeverTakenForAllThatIsLeftHoweverLargeItIs` (`Integer.MAX_VALUE` once, twice, with 4 more; repeated lines) |
| 10 | An authoritative throttle update can be undone immediately (medium) | Fixed | `de087f1` | `LeakyBucketThrottle.updateFromHeaders` stores the level with the time of its arrival, in one step | `LeakyBucketThrottleTest.theLevelOfAHeaderIsTheLevelAtItsArrival` |
| 11 | Equal generated records can represent different platform statuses (low) | Fixed; the list part declined (section 8) | `98caffe` | `commercePojo.mustache`: the raw text of a scalar enum member is part of `equals` and `hashCode` | `GeneratedClientOnCoreTest.twoModelsThatDifferOnlyInAnEnumValueWithoutAConstantAreNotEqual` |
| 12 | Handshake reply bytes are mutable (low) | Fixed | `a639c8a` | `replyBody()` of the SA delivery returns a copy | `ShoplineAsiaWebhookVerifierTest.theHandshakeReplyIsACopy` |

The extra items:

| Item | State | Commit | What |
| - | - | - | - |
| `TRANSPORT` after a write is no proof that it did not arrive | Done | `c06664a`, `8d53e70` | Javadoc of `ErrorKind.TRANSPORT` and of `RetryPolicy`, guide `27` section 5 rule 1: look the resource up by its ID or an own reference before sending again |
| SH partial tracking update merges values it read before | Done, Javadoc only | `408bf4c` | Class Javadoc of `ShopifyFulfillmentOperations`: a concurrent change of a field the request does not set is lost; a caller that cannot rule it out sets all three fields |
| C24 builds native models with `mapper.convertValue` | Validated after conversion | `98caffe` | Every generated model has `requireRequiredMembers()` (the members the specification requires, in the model, in the models it holds and in the elements of its lists). `Cafe24CommerceClient.body`, the one place that converts a map into a request body (7 bodies: product create and update, variant update, inventory, cancellation, shipment create and update), calls it. All C24 tests pass with it. The other two conversions of the module (`Cafe24Mapping.view`, `payloadAs`) read responses, which are not checked by design. `GeneratedClientOnCoreTest.aModelThatWasNotBuiltCanBeCheckedForItsRequiredMembers`, `Cafe24RequiredMembersTest` (2) |
| The third request of `ShopifyAdminClientTest.aThrottledResponseIsSentAgain` | Not explained; section 5 | — | 30 runs of the class, all with two requests. The test is unchanged |

## 2. What a caller notices

### `TokenStore`: one more method, and a mark that outlives the token

| Change | Who is affected |
| - | - |
| `TokenStore.updateAtomically(StoreRef, UnaryOperator<CredentialState>)` is a new abstract method | **Every `TokenStore` an application wrote must implement it.** `45-starter-configuration.md`, section 7, has the contract and the sketch |
| `auth.CredentialState(token, lastEventAt, revokedTokenDigest)` | New. The last two are the event mark |
| What a shared store must guarantee: (1) the step is atomic for the store, a transaction with a row lock or a conditional write that starts again (`update` is pure and may run more than once); (2) `delete`, `deleteIfUnchanged` and an update without a token remove the token and **keep the mark**, `save` and `refreshExclusively` leave it; (3) the mark has no time limit | A store over a database needs two more columns (or a second table) and must no longer delete the row of a store |
| `InMemoryTokenStore` keeps token and mark as one value per store; its marks are lost at a restart | — |
| SA `acceptInstallationToken` answers false for an event that is older than the last accepted one, and fails for a signed event whose timestamp is not a time | The starter's handler is unchanged; an application that calls it itself |
| A refresh is one operation per (store, token seen) inside `AccessTokenProvider`: `onTokenRefresh` is heard once per refresh, also when the caller that started it cancelled; all callers get the same error object | Listeners that counted events per caller |
| The message of `TOKEN_NOT_SAVED` has the class of the store's exception, not its message | Code that read the store's message from it: read the cause |

### The rest of the core and the platform modules

| Change | Who is affected |
| - | - |
| `GraphQlOperationInspector.replaySafety(document, variables)` is gone; `replaySafety(document, variables, GraphQlIdempotency)` replaces it. `GraphQlInvoker` has a fourth constructor argument for it; with three arguments no raw mutation is sent again | Raw GraphQL callers: fewer automatic resends. On SH a raw mutation with `@idempotent` is sent again only when it is one of the 16 that document the directive, and one with `idempotencyKey:` only when it is one of the 2 that have the argument |
| A raw document that is not valid by the grammar (a description before an operation, `\u{…}`, a type definition, anything left over) is unsafe and counts as a mutation | SG raw clients treat such a document as a mutation (they did so for an unreadable one before) |
| `VerifiedWebhook.signedAt()` (default: empty) | An application's own `VerifiedWebhook` needs no change |
| `toString` of every record of `model`, of `OpaqueExtension`, `Extensions` and `ShopifyProduct`: an address loses its query, fragment and user information (`https://host/path?***`). Also inside free text such as `descriptionHtml`, and a `gid://…?v=1` loses its query in the text | Logs. The values themselves are unchanged |
| `model.DiagnosticText` (`of(Record)`, `withoutUrlSecrets(String)`) | New; for an application's own records |
| SA: a webhook body is refused when it has a bare control character in a string or a `\u` escape that is not four hexadecimal digits; numbers of 16 and 17 digits are written as JavaScript writes them (a genuine signature that was refused now matches) | SA webhook receivers |
| SA: `replyBody()` returns a copy | — |
| SA `variants().create`: an answer whose option value is not the one sent, or whose variation with those options has another SKU, fails with `PARTIAL_WRITE` where a unique SKU used to identify the variation | Callers: read `resourceId()` and the product's variants |
| SH `fulfillments().create`: a quantity is a quantity whatever its size; `Integer.MAX_VALUE` no longer means "all that is left" (a line without a quantity does) | Callers that passed the largest int on purpose |
| `LeakyBucketThrottle.updateFromHeaders` restarts the restore time | C24 and SH REST wait a little longer after a slow request, as the platform's count requires |
| Generated OpenAPI models: `requireRequiredMembers()`; two models that differ only in the raw text of an enum member are no longer equal | Sets and maps keyed by models |
| Generated GraphQL clients: `<Client>Mutations.IDEMPOTENCY_DIRECTIVE`, `.IDEMPOTENCY_KEY_ARGUMENT`, `.IDEMPOTENCY_DIRECTIVE_FIELDS`, `.IDEMPOTENCY_KEY_ARGUMENT_FIELDS` | New |
| C24: a request body without a member its specification requires fails before it is sent, with a `NullPointerException` that names the member | Not reachable through the unified API as tested: the adapter validates those members first with a `ValidationException` |
| Kit: `WebhookReceiveContract.aGenuineDeliverySaysHowItWasAuthenticated` also holds that only a signed delivery has a `signedAt()` | A platform's kit subclasses |

## 3. Decisions this Task made

**The order of SA installation events** (finding 3; the Javadoc of `ShoplineAsiaAuth.acceptInstallationToken` is
the reference). The time is the header `x-shopline-developer-event-timestamp` of a signed delivery, read as
seconds (10^11 and more as milliseconds). In one atomic step of the store:

1. An event older than the last accepted one is ignored.
2. A newer event is applied and becomes the last accepted one. A create stores its token. A revocation deletes
   the stored token when it is the one it names, and always leaves the SHA-256 of the token it names.
3. The same second: a revocation is applied. A create is ignored when its token is the one the last revocation
   named, and when a token is stored that is not smaller than its own by `String.compareTo`; otherwise it is
   applied. So a create and its revocation end with no token, two creates end with the same token, and "old
   token revoked, new token created" ends with the new token, each in either order of arrival.

The digest exists for rule 3 only: without it "revoke A, create B" and "revoke A, create A again" in one second
cannot be told apart. What the rule cannot decide: three events in one second, and a create that is older than
the revocation of another token and arrives after it (it is ignored and the token stored before stays; the
safe side, since no revoked token comes back).

**How long the revocation mark lives:** without limit, until the next accepted event replaces it. It is one
timestamp and one digest per store. SHOPLINE does not document for how long it delivers an event again, so no
age is safe; live items SA-31 and SA-32 ask for it.

**The smallest change to `TokenStore`:** one method. A field on `StoreToken` could not mark a store whose token
is deleted, and would have changed the constructor every caller uses. A companion entry with a generic atomic
read-modify-write keeps the rule in the SDK and asks the store for atomicity only.

**An argument-style key** (finding 2): a raw mutation is safe by `idempotencyKey:` only as an argument of a
root field that the schema gives that argument (`appUsageRecordCreate`, `orderCreateMandatePayment`; Storefront
`shopPayPaymentRequestSessionSubmit`). A key inside an input object (`subscriptionBillingAttemptCreate`) is not
read from a raw document: unsafe. The generated operation of that mutation still reads it, as before.

**Overflow** (finding 7): a number JavaScript reads as `Infinity` is refused. `JSON.stringify` writes it as
`null`, so the signature would cover `null` where the body has a number, which is one body with two meanings,
the reason a duplicate key is refused. A number too small is zero, as in JavaScript.

**A blank key** is judged more widely than any platform does (white space, control and format characters), on
purpose: a key of invisible characters is no key.

## 4. The number fixture

`shopline-asia/src/test/resources/webhook/javascript-numbers.tsv`: 2,588 lines, each the 64 bits of a double and
what `JSON.stringify` writes for it. Written by `shopline-asia/spec/tools/javascript_numbers.py` with **node
v25.2.1 (V8 14.1.146.11)**, which was on this machine; the script checks in node that the text reads back as
the same number. The values: zero and negative zero; both sides (two neighbours each way) of every fifth power
of two from 2^-1074 to 2^1023 and of 2^-24, 2^52, 2^53, 2^54, 2^63, 2^64; subnormals and the smallest normal
numbers; the largest number; 1e21, 1e-7, 1e-6 and their neighbours, with both signs; integers around and above
2^53; powers of ten; everyday decimals; 160 fixed pseudo-random bit patterns. The test reads each value in five
ways: from the double, and from four JSON spellings of it (JavaScript's, Java's `Double.toString`, 18 digits,
all its digits). All agree with node. The build does not need node; the fixture is committed.

The algorithm was not adapted from Ryu or Schubfach: it uses `BigDecimal` rounding and `Double.parseDouble`, so
no licence is involved, and it does not depend on `Double.toString` of the JDK.

## 5. The third request of `ShopifyAdminClientTest.aThrottledResponseIsSentAgain`

Not explained. What was done, within the bound the Task set:

- **A second throttled answer from the queue:** ruled out. The test enqueues one throttled answer and one
  product; `MockShopify` enqueues nothing itself.
- **A 401 and a refresh:** ruled out. No 401 is queued, and the token does not expire, so
  `AccessTokenProvider.token` does not refresh.
- **The wall-clock bound** (at least 400 ms): it can pass for an unrelated reason, as the review says, but it
  sends nothing. The wait comes from the fixture (100 asked, 60 there, 100 per second: 400 ms).
- **The one path in the code that gives exactly "three counted, product returned":** the second send is counted
  by the mock server without being answered (report `53` found that MockWebServer counts a request whose read
  failed and takes no answer for it), the client sees a dropped connection, and the request is sent again:
  by Reactor Netty's own retry on 2026-12-09, by `RetryPolicy.STANDARD` since Task `X3` (the query is `SAFE`).
  A third complete request, by contrast, would have found the queue empty and the call would have hung. What
  would cut a loopback connection in the middle of a request was not found.
- **A request from another test's client** on a port that was reused (report `53`): still possible, not shown.
- **30 runs of the class**, one Gradle invocation each: 30 times 12 tests, no failure,
  `aThrottledResponseIsSentAgain` between 0.52 and 0.58 s. With the 300 rounds of report `53` and the review's
  nine runs the failure has not been seen again since the one build.

The assertion still prints every recorded request with its number on its connection, its `User-Agent` and
"read failed", so the next occurrence decides between the two.

## 6. Evidence

`./gradlew clean build integrationTest --rerun-tasks` at `8d53e70` (the last commit that changes code or tests;
this report changes a document only), one run at a time. Ten runs in this order:

| Run | Result |
| - | - |
| 1 | BUILD SUCCESSFUL in 1m 48s, 100 tasks |
| 2 | **BUILD FAILED** in 1m 34s, 98 tasks executed. **Which test failed is not known**: only the last lines of the output were kept, and the next run's `clean` removed the result files before they were read. That was this Task's mistake |
| 3, 4 | BUILD SUCCESSFUL in 1m 44s and 1m 40s |
| 5 to 10 | Six runs in a row by a script that stops at the first failure and keeps its output: each exit 0, 1,092 tests, none failed, 102 to 110 s |

So the build passed six times in a row, and nine times of ten. The one failure is an intermittent test that this
report cannot name. Known candidates are the tests the earlier reports already call sensitive to timing
(`61`, section 6: the two connection-reuse tests; the unexplained third request of section 5), and the new
tests of this Task that use real time (the mock-server tests that wait 1.5 s for a second request that must not
come, and the two 10-second bounds of `ShoplineAsiaCanonicalJsonTest.readsALongNumber`); none of them failed
in any run whose results were read.

One earlier run, before `8d53e70`, failed for a known reason that is fixed there:
`GraphQlClientPluginFunctionalTest.theGeneratedClientPassesItsTests` expected 15 fixture tests and found 16.

Test counts from the result files:

| Module, task | Before (`c9f9c8f`) | After | Skipped | Why |
| - | - | - | - | - |
| `core` `test` | 318 | 343 | 2 | Inspector 6; invoker 3; throttle 1; provider 5; token store 3; `SecretsInDiagnosticsTest` 3; `DiagnosticTextTest` 4 |
| `shopify` `test` | 165 | 170 | 2 | Replay 3; `ShopifyExtensionTextTest` 1; wire 1 |
| `shopline-global` `test` | 151 | 151 | 2 | — |
| `shopline-asia` `test` | 145 | 161 | 2 | Auth 5; canonical JSON 6; verifier 3; adapter 2 |
| `cafe24` `test` | 123 | 125 | 0 | `Cafe24RequiredMembersTest` 2 |
| `spring-boot-starter` `test` | 62 | 62 | 0 | — |
| `build-logic` `test` with its fixtures | 40 + 15 + 11 | 40 + 16 + 11 | 0 | GraphQL fixture 1 |
| `openapi-client-test` `test` | 11 | 13 | 0 | 2 |
| every `integrationTest` | 0 | 0 | 0 | no test has the tag |
| **Sum** | **1041** | **1092** | 8 | |

No count is lower. The 8 skips are the kit's assumption about required extensions, as before. No test was
disabled or deleted.

## 7. Tests that asserted a defect or a removed path, and were corrected

Each carries a comment "Corrected by the re-review of 2026-12-10".

| Test | Asserted | Now |
| - | - | - |
| `ShoplineAsiaAdapterTest.aCreatedVariationIsIdentifiedByItsOptionValuesOrItsSku` | A variation whose option value is not the one sent is the new one when it alone has the request's SKU | `.aCreatedVariationIsIdentifiedByItsOptionsAndItsSkuTogether`: that case, and a variation with the options and another SKU, are `PARTIAL_WRITE`; without a SKU the options identify it |
| `ShoplineAsiaAuthTest.aRevocationDeletesOnlyTheTokenItNames` | Made its race through `TokenStore.load`, which the handler no longer calls | The same outcome (the token saved meanwhile stays) with a store that runs the atomic update a second time |
| `GraphQlClientPluginFunctionalTest.theGeneratedClientPassesItsTests` | 15 tests of the fixture | 16 |

Every existing call of `replaySafety(document, variables)` in `GraphQlOperationInspectorTest` now passes the
list of the test's schema; no expectation changed.

## 8. Still open, and what was declined

- **Declined: the raw text of an unknown enum value inside a list** (the item `X3` left open). It is not small:
  the model template needs a second accessor shape for a collection (a setter and a getter pair that map a
  list, with sets, maps and nested lists as further cases), the synthetic specification that three test
  classes read has no list of an enum and would have to get one, and it concerns 53 members of generated
  classes, 48 of them in SA's Open API client (`Webhook.topics`, `ProductReviewSetting.hide` among the ones a
  response fills), none in SG. Such a value still reads as `UNKNOWN_TO_SDK` without its text.
- **Findings 17 and 21 of the first review** (release automation, the tracked `.claude/settings.json`): not this
  Task's.
- **A `TokenStore` that shares one run between callers that saw different tokens** and fails its write can
  still give the joiner its raw error; the contract now forbids it, and `InMemoryTokenStore` cannot fail a write.
- **The mark of `InMemoryTokenStore` is lost at a restart.** An application with SA installation tokens needs a
  store of its own for this protection to last.
- **SA ordering, undecidable cases**: section 3. If SHOPLINE gives a redelivery a new timestamp, the ordering
  does not protect at all (SA-31).
- **SA variation identity is stricter than the platform may be**: if SHOPLINE returns an option value otherwise
  than it was sent, or renames a `custom_n` type, every create fails with `PARTIAL_WRITE` although the variation
  exists (SA-33).
- **A raw GraphQL document is read by the 2021 grammar.** A description before an operation, which newer drafts
  allow, makes a query unsafe (not sent again) and, on SG, a mutation. Whether Shopify rejects `@idempotent` on a
  mutation that does not document it is unknown (SH-31); the SDK does not rely on it.
- **`DiagnosticText` is a net of text patterns**: an address with a raw space in its query is cut at the space,
  and an address without a scheme is not recognised. The extension records of SG, SA and C24 hold no address
  and print as records do; only through `Extensions` are they covered.
- **`requireRequiredMembers` cannot see an explicit null** that only a builder records: a model with a required
  nullable member that was converted from a map fails the check (SA only has such members; its adapter builds
  with builders).
- **The third request**: section 5.
- The live items of this Task are in `52-live-checklist.md`, section 5b (10 items).
- `./gradlew javadoc`, the publish tasks and a build on JDK 17 were not run. The reports `40` to `46` were not
  edited, except `45`, section 6 and 7.

## 9. Commits

| Commit | What |
| - | - |
| `c06664a` | The re-review and the owner's decision (the coordinator's two files); findings 1 and 2; the `TRANSPORT` Javadoc |
| `de087f1` | Finding 10 |
| `96ec455` | Findings 5 and 6 |
| `70da894` | Findings 7 and 8 (canonical JSON), the number fixture and its script |
| `a639c8a` | Findings 3 and 12; the verifier's part of 8 |
| `31cf130` | Finding 4 |
| `408bf4c` | Finding 9; the tracking Javadoc |
| `98caffe` | Finding 11; `requireRequiredMembers` and its use in C24 |
| `8d53e70` | Live checklist, starter reference, foundation guide; the kit's assertion on `signedAt()`; the fixture test count |
| this report | `63-rereview-fixes.md` |

Each commit compiles. Two are not complete by themselves: `c06664a` holds an early copy of `DiagnosticText`
that nothing uses yet (it was staged when the commit was made; `96ec455` gives it its package and its users),
and from `c06664a` to `98caffe` the functional test of `build-logic` expects 15 fixture tests where there are
16 (`8d53e70` corrects the number). The full build ran at the end, not at every commit.

## 10. Deviations

| What | Why |
| - | - |
| The number fixture was written by the Python script, not with the Write tool | It is 2,588 generated lines, and the working rules allow a script under a module's `spec` directory; the script is committed and the fixture names it |
| Three helper scripts in the session's scratch directory ran Gradle or node in a loop (30 runs of one test class; repeated full builds; a first trial of the fixture) and read build output | The rules allow a Python script there; shell loops were not used. Nothing in the repository was changed by them |
| Two Gradle calls were piped through `grep` before `tail` | Against the working rules; noticed afterwards. Read-only |
| `GraphQlOperationInspector.replaySafety(String, Map)` was removed, not kept | With a list of fields as the third argument, a two-argument form could only mean "no mutation is safe"; a caller should see that at compile time |
| `DiagnosticText` is in `model`, not in `observe` | The 30 records use it; in their own package it needs no import in each |
| SA `variants().create` no longer falls back to the SKU | The owner's instruction for finding 4: options and SKU must agree |
| A new public method on every generated model (`requireRequiredMembers`) | The extra item asked to validate after conversion or to say why not; validating needed it |
| The owner's knowledge base was not used | `~/kb/projects/shopify-sdk-graphql-java.md` (the name of the remote) does not exist |
