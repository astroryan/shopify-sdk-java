# 34 — Foundation changes after phase A (Task `F2`)

Written on 2026-12-09 on branch `feature/multi-commerce-sdk`, on top of `feb69d7`. Phase A of the four
platforms asked for changes of the core and the pipelines in its reports (`30` section 8, `31` section 8 and
deviation 6, `32` section 8, `33` section 8). This file decides each request, names the commit of every change
made, reports on the one test failure of report `30`, and tells each adapter Task what it must know. The
guide `27-foundation-guide.md` is corrected to match and has the new section "Writing the adapter".

**Nothing here was checked against a real store.** All HTTP tests use MockWebServer.

## 1. The decisions

The rule: a request is done now when it is a defect of the core or a pipeline (wrong behaviour), when two or
more platforms need it, or when an adapter cannot be written cleanly without it. It is declined when one
platform wants it and can keep it in its own module, or when it is a feature nobody needs for 2.0.

22 requests and notes in the four reports (Shopify 5, SHOPLINE global 5 and one deviation, SHOPLINE Asia 8,
Cafe24 3), 19 after merging the three that two platforms made. Nine are done, one was checked and needed no
change, seven are declined, and two are no foundation matter.

| # | Request | Who asked | Decision | Reason | Commit |
| - | - | - | - | - | - |
| 1 | `RetryPolicy.STANDARD` sends a 429 again after 30 s when `Retry-After` is longer | Cafe24 (1) | **Done** | Defect of the core: the wait was cut short and the retry kept, so the resend reached a platform that still blocked. A wait over 30 s now ends the retries; the caller gets `RateLimitedException` with the platform's wait | `dc6e482` |
| 2 | A generated operation whose parameters are all optional throws on a null request | Cafe24 (2) | **Done** | Defect of the pipeline, on every OpenAPI platform. An operation without a path parameter takes `null` as an empty request; with a path parameter `null` still fails | `2f77841` |
| 3 | The four shared GraphQL classes belong in the core | Shopify (2) | **Done** | Two platforms need them (Shopify, SHOPLINE global's Storefront client). Section 2 | `673a38a` |
| 4 | `CommerceException.Builder` cannot take the platform's message after `ErrorDecoder.fromStatus` | SHOPLINE Asia (F6) | **Done**: `Builder.message(String)` | No decoder of the four could follow the guide's "start from `fromStatus`"; all repeat its lines | `a21373b` |
| 5 | `components.requestBodies` named `…Body` become `…BodyBody` | SHOPLINE Asia (F3) | **Done** | Defect of the pipeline's naming. Only SHOPLINE Asia's file has request body components, so no other generated name changes | `2f77841` |
| 6 | A `$ref` into the middle of a component passes the normaliser and becomes the missing type `Schema` | SHOPLINE Asia (F2) | **Done**, as a failure that lists every such reference | Defect: wrong output, found only when the generated sources are compiled. A common copy rule was not written: the one platform that has such references copies them in its rules already | `2f77841` |
| 7 | The guide says "remove a multipart body in the overrides", but the build fails before the overrides apply | SHOPLINE Asia (F1) | **Done**, by correcting the texts, not the order | The order is right (the overrides patch the normalised document). The guide and the two failure messages that said `overrides.json` were wrong; they name the platform's `NormaliserRules` now | `2f77841`, guide |
| 8 | `VerifiedWebhook.store()` can be null for a handshake; the endpoint must answer `replyBody()` | SHOPLINE Asia (F7) | **Done** for the Javadoc. The endpoint: **declined now** | The contract is written down. The starter's `WebhookController` is still Shopify's legacy endpoint; a unified endpoint is the starter Task's | `a21373b` |
| 9 | `RestInvoker.create` Javadoc gives a base URL with a path as the example | SHOPLINE global (2) | **Done** | Wrong documentation | `a21373b` |
| 10 | MockWebServer and `localhost`: 10 s per connection | SHOPLINE global (5) | **Checked, no code change** | `MockContractBackend` already hands out `127.0.0.1`. Measured again: 20 connections to `localhost` took up to 10.3 s each on this machine. One line added to the guide (4.3) | guide |
| 11 | A cost hint for `Throttle` (`GraphQlCall.cost`, `Throttle.acquire(call, cost)`) | Shopify (1) | **Declined** | Only Shopify has a cost, and `ShopifyAdminClient` reserves it before the pipeline. It would change the `Throttle` interface that all four runtimes implement. What is lost: a call the pipeline sends again after `THROTTLED` is not reserved a second time; it waits the time the decoder computed, which is the bucket's refill time | — |
| 12 | A streaming read in `HttpTransport` | Shopify (3) | **Declined** | Who needs it: only the download of a bulk result, which is not part of the unified API and of no adapter. What it costs: a second method on the transport interface; a way around the throttle update and the error decoder, which read the whole body (every decoder calls `result.body()`); a decision on a size limit; tests. The bulk file is at a signed URL outside the store's API, so it needs no token and no throttle: the caller opens it and gives the stream to `BulkJsonlReader` | — |
| 13 | Pass the parsed tree to `ErrorDecoder` (a GraphQL response is parsed three times) | Shopify (4) | **Declined** | An optimisation without a measurement that shows a need; it changes the `ErrorDecoder` interface of four platforms | — |
| 14 | `jacocoTestCoverageVerification` counts the generated classes | Shopify (5), SHOPLINE global (4) | **Declined** | The task is not part of `check` and nothing runs it. Whether a coverage gate exists in 2.0, at what level and without which packages is the owner's decision, not a repair | — |
| 15 | Merged identical schemas take the shortest name across operations (`GetProductCountResponse` for every count, `UpdateGiftQuantityResponse` from `updateProductQuantity`) | SHOPLINE global (1), SHOPLINE Asia (F5) | **Declined** | Changing the rule renames classes of three merged native clients, which the phase A tests and the reports `31` to `33` name, just before four Tasks write mappers on them. The names are stable and the fields are right. The way to name one schema exists: declare it in `components.schemas` in the rules (`ErrorResponse` in `ShoplineGlobalRules`); the guide says so now | — |
| 16 | `oneOf`/`anyOf` → untyped, enums only on strings, as common rules | SHOPLINE Asia (F4) | **Declined** | SHOPLINE Asia has them in its rules. As common rules they would change what is generated for Cafe24 (`oneOf` in its error schemas) and SHOPLINE global without anyone having asked. The guide lists them as "not handled" with the repair | — |
| 17 | A multipart or raw request body in `RestCall` | SHOPLINE Asia (F8) | **Declined** | One operation (`POST /media`), with two JSON alternatives that are generated (`POST /staged_uploads`, `POST /media/bulk`), and no use in the unified API. Cost: a body type through `RestCall`, `HttpCall`, the transport and the mock backend's comparison | — |
| 18 | The generator's warnings appear in the build output | SHOPLINE global (3), Cafe24 (3) | **Nothing to do** | Both reports say so themselves. The lines are the generator's; the output is complete | — |
| 19 | No reading `POST` of SHOPLINE global is marked replay-safe | SHOPLINE global (deviation 6) | **Not a foundation change** | The mark exists (`x-commerce-replay-safety`); which operation only reads is a fact of the platform that its Task decides from the documentation. Section 5 | — |

Not requested, done because the final build needed it: `ShoplineAsiaTest.throttlesPerStore` failed in two of
the first three full builds of this Task (1.34 s against a bound of 900 ms). It is the first test of its class
and measured 21 calls including the first call of the JVM, while the other modules compiled. One call to the
other store now comes before the clock starts; the bound and what it proves are unchanged (`99f5d7a`).

## 2. The GraphQL classes and the plugin

- `Operation`, `Selection`, `Arguments` and `Connection` are hand-written sources of the core, in
  `io.github.astroryan.commerce.graphql`. They use the JDK and Jackson only.
- The plugin `commerce.graphql-client` no longer writes them: the task `generateGraphQlRuntime`, its class
  `GenerateGraphQlRuntimeTask` and the property `graphQlClients.runtimePackage` are removed. Generated code
  extends the core's classes.
- **The plugin contains nothing of Shopify.** Checked by search (`shopify` occurs nowhere in
  `build-logic/src/main/**/graphql/**`) and by its inputs: the schema file, the package, the client name, the
  scalar map, and three optional names (`idempotencyDirective`, `idempotencyKeyArgument`, `userErrorInterface`).
  Its functional test runs on a synthetic schema.
- The plugin's test project has no core. It now compiles the core's four source files, copied by the test,
  with Jackson alone, so a dependency of these classes on the rest of the core fails `:build-logic:test`.
- The SHOPLINE global Storefront client was **not** generated here. Guide `27`, section 3.1, says how its
  adapter Task applies the plugin.

## 3. The legacy `GraphQLClientTest` failure of report `30`, section 6

**Not reproduced, cause not found, test unchanged, no timeout raised.**

What failed once: `honoursRetryAfter` ("Should wait as long as Retry-After says after a 429") ended with a
`ReadTimeoutException`, in the first of three full runs of the Shopify Task.

How the test is set up, as read: a new `MockWebServer` and a new `HttpClientConfig` per test. The legacy client
sends through the core's `ReactorNettyHttpTransport` and `ApiCallExecutor`. With the system property `test.mode`
the connect and the response timeout are 5 s instead of 10 s and 30 s. The server is addressed as `127.0.0.1`
(unchanged by the Shopify Task). The server answers 429 with `Retry-After: 1.3` and no body, then 200; the
pipeline waits 1.3 s and sends again on the pooled connection. A read timeout therefore means: the mock
server did not answer one of the two requests within 5 s.

Runs, all in the test JVM of `:shopify:test` through a temporary probe class that is not committed:

| What ran | Times | Failures |
| - | - | - |
| The failed scenario with `Retry-After: 0.01`, a new client each time | 400 | 0 |
| The same with one client for all | 400 | 0 |
| The failed scenario as the test has it (1.3 s) | 40 | 0 |
| The same while 40 threads, then 160 threads, burn CPU and allocate (512 MB heap) | 40 + 40 | 0; one round took 8.4 s and 17.8 s instead of 1.35 s, still without a timeout |
| The same while 4 threads open connections to a mock server addressed as `localhost` | 40 | 0; each `localhost` connection took up to 10.3 s |
| All 12 scenarios of `GraphQLClientTest`, each with its own set-up and tear-down | 30 each, 360 | 0 |
| The class as it is, in `:shopify:test` of the final full build | 1 | 0 |

Ruled out:

1. **A race in the retry path or in the reuse of the pooled connection after an empty 429.** 840 fast and 160
   real-time repetitions without a failure.
2. **The slow `localhost` of the first Shopify run blocking the shared event loop.** The 10 s per connection
   are real on this machine, and other requests in the same JVM are not delayed by them (slowest round 1.57 s).
3. **Load alone.** Under 16 busy threads per core a round took up to 17.8 s, but the mock server always
   answered within the 5 s.
4. **A request of an earlier test reaching this test's server through a reused port.** 2,000 mock servers in
   a row got 2,000 different ports.
5. **A second retry layer.** The legacy client has none: the one resend is the core pipeline's.

Not ruled out, and not testable here: a stall of the whole machine or of the JVM for more than 5 s between the
request and the answer, in the one run that took five minutes. If the failure comes back, keep
`shopify/build/test-results/test/*.xml` of that run: the times of the tests before it say more than a rerun.

## 4. Evidence

One failing-then-passing test per change. "Before" is the test run without the change (for 2, 5, 6 and 7 with
the four changes switched off again after they were written).

| # | Test | Before | After |
| - | - | - | - |
| 1 | `RestClientRetryPolicyTest.aWaitBeyondTheLongestIsNotCutShort`, `GraphQLRetryPolicyTest.aWaitBeyondTheLongestIsNotRetried` | Both failed: the call was sent a second time after 30 s | Pass |
| 2 | `GeneratedClientOnCoreTest.anOperationWhoseParametersAreAllOptionalTakesNoRequest` | `NullPointerException` in generated code | Pass |
| 3 | `core` `GraphQlRuntimeTest` (2); `GraphQlClientPluginFunctionalTest.theGeneratedClientIsBuiltOnTheCoresClassesAndThePluginWritesNoCopyOfThem` | Do not compile: the package does not exist in the core | Pass; the Shopify module compiles on the core's classes and its 172 + 125 tests pass |
| 4 | `CommerceExceptionTest.messageCanBeReplaced` | Does not compile: no `message(..)` | Pass |
| 5 | `SpecNormaliserTest.aRequestBodyComponentWhoseNameEndsInBodyKeepsItsName` | Failed: `CreateProductBodyBody` | Pass |
| 6 | `SpecNormaliserTest.aReferenceIntoTheMiddleOfAComponentIsRefusedWithEveryPlace` | Failed: nothing thrown | Pass |
| 7 | `SpecNormaliserTest.aFailureOfTheFirstPassNamesThePlatformRulesBecauseTheOverridesComeLater` | Failed: the message names `overrides.json` | Pass |

Two tests of the core asserted the defect of row 1 ("A wait is never longer than 30 seconds": a 429 with
`Retry-After: 600` or `120` is sent again after 30 s). They are replaced by the tests of row 1 and by one that
keeps the boundary (a wait of exactly 30 s is still waited for). No other existing test was changed in what it
asserts; `OpenApiClientPluginScaleTest` is untouched and passes.

`./gradlew clean build integrationTest --rerun-tasks` at `99f5d7a`: **BUILD SUCCESSFUL in 1m 59s**, 92 tasks
executed, no failed test. Counts from the result files:

| Module, task | Before (`feb69d7`) | After | Skipped | Failed |
| - | - | - | - | - |
| `core` `test` | 252 | **256** | 2 | 0 |
| `shopify` `test` | 172 | 172 | 0 | 0 |
| `shopify` `integrationTest` | 125 | 125 | 0 | 0 |
| `shopline-global` `test` | 80 | 80 | 0 | 0 |
| `shopline-asia` `test` | 62 | 62 | 0 | 0 |
| `cafe24` `test` | 57 | 57 | 0 | 0 |
| `spring-boot-starter` `test` | 18 | 18 | 0 | 0 |
| `build-logic` `test` | 34 | **38** | 0 | 0 |
| `openapi-client-test` `test` | 7 | **8** | 0 | 0 |
| The OpenAPI fixture project, run inside `build-logic` | 11 | 11 | 0 | 0 |
| The GraphQL fixture project, run inside `build-logic` | 12 | 12 | 0 | 0 |

- `core` +4: `GraphQlRuntimeTest` 2, `CommerceExceptionTest` +1, `RestClientRetryPolicyTest` +1 (one test
  replaced by two; in `GraphQLRetryPolicyTest` one replaced by one).
- `build-logic` +4: `SpecNormaliserTest` +3, `GraphQlClientPluginFunctionalTest` +1.
- The 2 skipped tests of the core are the ones of guide `27`, section 7, by the same correct assumption.

The full builds of this Task, all of them: two failed and two passed. Both failures were the one test
`ShoplineAsiaTest.throttlesPerStore` (end of section 1): once in `./gradlew build integrationTest` and once in
the first run with `clean` and `--rerun-tasks`. After `99f5d7a` the build above passed. It ran once.

## 5. Your adapter Task must know

### Shopify (`SH-AD`)

- **Imports moved.** `Operation`, `Selection`, `Arguments`, `Connection` are in
  `io.github.astroryan.commerce.graphql`; `shopify/build.gradle` has no `runtimePackage` any more. Nothing else
  of the native client changed (same operations, same generated classes).
- **Workaround left in place: the cost reservation.** `ShopifyAdminClient` calls `ShopifyCostThrottle.reserve(cost)`
  before the pipeline (declined request 11). A resend after `THROTTLED` is not reserved again. Keep the
  adapter's page-size caps so that one request stays under the limit.
- **Declined: streaming** (12). The unified API has no bulk operation. A caller downloads a bulk result
  itself and uses `BulkJsonlReader`.
- **Declined: the parsed tree for the decoder** (13) and **the coverage task** (14). Do not run
  `jacocoTestCoverageVerification`.
- **Retry.** A throttle wait over 30 s is no longer waited for. Shopify's computed wait is
  `(requested − available) / restoreRate`; a request of 1,000 points on a 50/s bucket is 20 s at most.
  The legacy clients go through the same pipeline, so the same holds for them.
- **The starter.** `starter/shopify/**` and `starter/webhook/**` are yours alone (the controller calls the
  legacy `WebhookProcessor`, which you delete).
- **Section 3 above** if `GraphQLClientTest` fails again before you delete it.

### SHOPLINE global (`SG-AD`)

- **The Storefront GraphQL client is yours to generate**: guide `27`, section 3.1. The four shared classes come
  from the core; do not add a copy.
- **Declined: better names for merged schemas** (15). The names of report `31`, section 10.1, stay. To name
  one, declare it in `ShoplineGlobalRules` as `ErrorResponse` is; that renames a generated class, so do it
  before the mapper is written and correct the phase A tests that name the old class.
- **Reading `POST`s are not replay-safe** (19). `LOCATION_LIST` is `POST /locations/list.json`: it is not sent
  again after a 5xx. Mark an operation `"x-commerce-replay-safety": "SAFE"` in `ShoplineGlobalRules` only where
  the documentation says it only reads, and name the page in `spec/PROVENANCE.md`.
- **`null` request**: `location().getLocations(null)` works for an operation without a path parameter.
- **Retry.** SHOPLINE sends no `Retry-After`, so nothing changes: 1, 2, 4 s.
- `ShoplineGlobalErrorDecoder` chooses its own kinds (`kindOf`), so it keeps its own builder; `message(..)`
  does not help there.
- The generator's two log lines (18) are harmless. Use `127.0.0.1` in tests of your own (10).

### SHOPLINE Asia (`SA-AD`)

- **Workaround now without effect: `ShoplineAsiaRules.shortenRequestBodyNames`.** The pipeline keeps a
  `…Body` name itself. Left in place because removing it changes the keys of `components.requestBodies` in the
  normalised file; remove it when you next touch the rules and compare the generated file names before and after.
- **Workarounds that stay needed**: `copyPartialReferences` (the normaliser now refuses such references
  instead of copying them, request 6), the removal of `oneOf`/`anyOf` and the enum repairs (declined 16), the
  list `['POST /media']` (declined 17: no multipart body; use `POST /staged_uploads` or `POST /media/bulk`
  through the native client).
- **`ShoplineAsiaErrorDecoder`** can be `ErrorDecoder.fromStatus(store, result).message(..).platformCode(..)`
  now; its comment about the builder is out of date. Optional.
- **The handshake.** `VerifiedWebhook.store()` is null and `replyBody()` is set; the Javadoc says what an
  endpoint does. You write no endpoint (guide `27`, section 4.5): put the need into your report for the starter
  Task. `webhooks().subscribe` still needs the receiving endpoint to be live.
- **Declined: names of merged schemas** (15): `searchOrders` returns `GetOrdersResponse`, as report `32` says.
- **Retry.** A 429 has no wait: 1, 2, 4 s, unchanged.
- **`ShoplineAsiaTest.throttlesPerStore`** has one call before its clock starts (`99f5d7a`). Give a test of
  your own that bounds wall-clock time the same warm-up, or it fails in a full build.

### Cafe24 (`C24-AD`)

- **Workaround left in place: `Cafe24Throttle`.** The core no longer sends a 429 again when `Retry-After` is
  over 30 s (request 1). The throttle's pause is kept because it does more than the workaround did: it holds
  back the *other* calls of the mall for `Retry-After` and for the quota headers, and fails a call at once when
  the pause is over a minute. No code of it had to change and its 8 tests pass.
- **What a caller of your adapter sees**: `Retry-After` up to 30 s: the call is sent again after it. Longer:
  `RateLimitedException` with `retryAfter()`, at once, and nothing is sent while the mall is paused. Say so in
  the adapter's Javadoc; do not wait or retry in the adapter.
- **`null` request**: `storeStore().getStore(null)` works. Item 8 of report `33`, section 10, is settled.
- **Unchanged**: the generated names, the example-driven rules, the `Object` type of embedded sub-resources.
  All three Cafe24 specifications pass the new reference check.
- **Still open, not a foundation change**: request scope (`Cafe24Shop`) on operations that take only IDs
  (guide `27`, section 8).
- The generator's warnings (18) are harmless.

## 6. Still open

- The owner decides: a coverage gate (14); a unified webhook endpoint in the starter and who writes it (8).
- For a later Task if a need shows: streaming and multipart bodies (12, 17), a cost hint for the throttle (11),
  preferred names for merged schemas (15).
- The cause of the one `GraphQLClientTest` failure (section 3).
