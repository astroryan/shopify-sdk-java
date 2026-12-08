# Fixes for the code review of the Shopify API refresh

Answers `claudedocs/04-codex-review.md`. Branch `feature/shopify-api-refresh`, on top of `4e3bf9f`.
Nothing is committed; all changes are in the working tree.

**Nothing was run against a real Shopify store. No artifact was signed or published, and the
deployment script was not executed** (only `sh -n`).

## Result

| | Before | After |
| - | - | - |
| `./gradlew test --rerun-tasks` | 113 passed | 160 passed, 0 failed, 0 skipped |
| `./gradlew integrationTest --rerun-tasks` | 117 passed | 125 passed, 0 failed, 0 skipped |
| `./gradlew build` | BUILD SUCCESSFUL | BUILD SUCCESSFUL |
| `queries2.py` against the 2026-10 schema | `withErrors=2` | `documents=279 withErrors=2 withDeprecations=59 unparsed=0 dynamic=1 files=59` |

Fixed: 1, 2, 3, 4, 6, 7, 8, 9, 12, 13. Left open on purpose and listed in `CHANGELOG.md` under
"Known issues": 5, 10, 11, 14. Their code and tests are unchanged.

No dependency was added. Paths below are under `src/main/java/com/shopify/sdk/` and
`src/test/java/com/shopify/sdk/` unless they start at the repository root.

## Finding 1: mutation replay

**Change.** The GraphQL client decides from the document whether a request may be sent again
after a failure that leaves open whether Shopify processed it.

- `GraphQLOperationInspector` (new) scans the document, skipping comments and strings. A request
  is replay-safe when the document holds no `mutation` operation, or when the mutation carries an
  idempotency key: the `@idempotent(key: ...)` directive or an `idempotencyKey:` argument, with a
  literal or with a variable whose value is not blank. A document that cannot be read counts as
  not safe. The name of the calling method plays no part: `query()` with a mutation document is
  treated as a mutation.
- `GraphQLRetryPolicy` (new) holds the retry rules. `THROTTLED` and HTTP 429: always, as before.
  HTTP 5xx: only for a replay-safe request. Connection failures and timeouts: not retried. That
  was already so before this change and stays so.
- `GraphQLClient` uses both for the Admin and the Storefront endpoint. Its public API is unchanged.

**Behaviour change.** A mutation without a key that is answered with a 5xx now fails after one
send with the `ShopifyHttpException`. `InventoryService.adjustInventoryQuantities` and
`BillingService.createUsageRecord` are still retried, with the same key.

**REST client.** `RestClientImpl` already retried nothing but HTTP 429 (three times, after
`Retry-After`), for reads and for writes; a 5xx, a connection failure and a timeout were never
sent again. The rule already held, so the behaviour is unchanged. The retry specification was
only extracted into `RestClientImpl.rateLimitRetry()` so that it can be tested in virtual time.

**Files.** `client/graphql/GraphQLClient.java`, `GraphQLOperationInspector.java`,
`GraphQLRetryPolicy.java`, `client/rest/RestClientImpl.java`.

**Tests (MockWebServer).**

| Required case | Test |
| - | - |
| `productCreate` answered with 502 is sent once, the error reaches the caller | `MutationReplayIntegrationTest.testMutationIsNotReplayedAfterServerError`, `GraphQLClientTest.doesNotReplayMutationAfterServerError` |
| A query answered with 502 is retried | `MutationReplayIntegrationTest.testQueryIsRetriedAfterServerError`, `GraphQLClientTest.retriesQueryAfterServerError`, `ThrottlingIntegrationTest.testGraphQLServerErrorIsRetried` |
| A mutation with an idempotency key answered with 502 is retried with the same key | `MutationReplayIntegrationTest.testIdempotentDirectiveMutationIsRetriedAfterServerError` (inventory), `.testIdempotencyKeyArgumentMutationIsRetriedAfterServerError` (usage record), `GraphQLClientTest.retriesIdempotentMutationAfterServerError` |
| A mutation answered with 429 is retried | `MutationReplayIntegrationTest.testMutationIsRetriedAfterTooManyRequests`, `GraphQLClientTest.retriesMutationAfterTooManyRequests` |

Also: `THROTTLED` mutation retried (`testMutationIsRetriedAfterThrottledError`,
`GraphQLClientTest.retriesThrottledMutation`), a raw mutation through `query()` not replayed
(`testRawMutationThroughQueryMethodIsNotReplayed`), a Storefront mutation not replayed
(`testStorefrontMutationIsNotReplayed`), a key variable without a value not replayed
(`GraphQLClientTest.doesNotReplayMutationWithoutKeyValue`), the scanner itself
(`GraphQLOperationInspectorTest`, 6 tests), and the rules in virtual time
(`GraphQLRetryPolicyTest`, 9 tests; `RestClientRetryPolicyTest`, 5 tests).

## Finding 2: webhook bytes

**Change.** `WebhookController` receives the body as `byte[]`. `WebhookProcessor.processWebhook(byte[], Map)`
computes the HMAC over exactly those bytes (`ShopifyOAuth.validateWebhook(byte[], String)`) and
parses the JSON only after the check succeeded, decoding with the charset of `Content-Type`
(UTF-8 without one). The `String` methods of the processor and of `ShopifyOAuth` remain; their
Javadoc says that they hash the UTF-8 bytes of the string.

**Files.** `webhook/WebhookController.java`, `webhook/WebhookProcessor.java`, `auth/ShopifyOAuth.java`.

**Tests.** `WebhookControllerTest` (rewritten, MockMvc with the real processor): a non-ASCII body
signed over its UTF-8 bytes is accepted; a body sent as ISO-8859-1 and signed over those bytes is
accepted, and the signature of its UTF-8 form is rejected; a body altered by one byte is rejected;
a wrong and a missing signature are rejected. `WebhookProcessorTest.testNothingIsParsedBeforeVerification`
(the `ObjectMapper` is a spy with no interaction and no handler is called for a delivery that
fails) and `testBytesAndStringBodies`.

## Findings 3 and 4: `scripts/deploy-maven-central.sh`

**Change.** The script is rewritten.

- It requires the argument `release` or `snapshot` and refuses to run when it does not match
  `version` in `build.gradle` (`-SNAPSHOT` suffix or not). It does not change the version. Before,
  `snapshot` was the default and only changed the printed text.
- It takes `MAVEN_CENTRAL_USERNAME`, `MAVEN_CENTRAL_PASSWORD`, `GPG_SIGNING_KEY` (ASCII-armored
  private key) and `GPG_PASSPHRASE` from the environment, optionally `GPG_KEY_ID`, and stops with
  the names of the missing ones.
- It exports them as `ORG_GRADLE_PROJECT_mavenCentralUsername`, `...mavenCentralPassword`,
  `...signingInMemoryKey`, `...signingInMemoryKeyPassword` and `...signingInMemoryKeyId` and runs
  `./gradlew publishToMavenCentral`. No `-P` argument, no `--info`. The names were checked in the
  plugin documentation (<https://vanniktech.github.io/gradle-maven-publish-plugin/central/>) and
  are the ones the workflows already use.
- The OSSRH task and the S01 instructions are gone. A release is uploaded and then published by
  hand at `central.sonatype.com/publishing/deployments`, which corresponds to the manual release
  step the old script described.

`PUBLISHING.md` is rewritten for the Central Portal: tasks, credentials, the script, the three
publishing workflows. It says that GitHub Packages is not configured and that
`publishShopifySdkPublicationToGitHubPackagesRepository` does not exist. `MAVEN_CENTRAL_SETUP.md`
gained the environment variable names, the tasks, the script, and `--armor` in the key export
(the plugin documents an armored key).

**Files.** `scripts/deploy-maven-central.sh`, `PUBLISHING.md`, `MAVEN_CENTRAL_SETUP.md` (repository root).

**Check.** `sh -n scripts/deploy-maven-central.sh` reports no syntax error. **The script was not
run and publishing was not exercised**: neither the mode check, nor the upload, nor signing has
been executed.

**Seen and not changed** (`.github/` is outside what this task may edit):

- `ci.yml:183` calls `publishShopifySdkPublicationToGitHubPackagesRepository`, a task the build
  does not have, and `release.yml:108` calls `./gradlew publish`. What `publish` does with this
  build was not checked.
- `publish-maven-central.yml` prints the first 50 characters of the signing key to the job log.
  That is the armor header plus a few characters of key material.
- `README.md` "Installation" still describes GitHub Packages.

## Finding 6: scheduling

**Change.** `@EnableScheduling` is removed from `ShopifyAutoConfiguration`. `InMemorySessionStore`
no longer has a `@Scheduled` method; it runs its cleanup on its own single-thread scheduler
(daemon thread `shopify-session-cleanup`), started in `@PostConstruct` and shut down in
`@PreDestroy`. An application that relied on the SDK to run its own `@Scheduled` methods must now
add `@EnableScheduling` itself; `CHANGELOG.md` says so.

**Files.** `config/ShopifyAutoConfiguration.java`, `session/InMemorySessionStore.java`.

**Tests.** `SessionCleanupSchedulingTest`: an application `@Scheduled` method does not run with
the SDK active and no `ScheduledAnnotationBeanPostProcessor` exists
(`doesNotEnableSchedulingForTheApplication`); the same method runs once the application adds
`@EnableScheduling` (control, `applicationCanEnableSchedulingItself`); an expired session is
removed by the store's scheduler alone (`cleanupRunsOnOwnScheduler`); the scheduler is shut down
when the context closes (`shutsCleanupSchedulerDownWithContext`).

## Finding 7: activation

**Change.** `ShopifyAutoConfiguration` is conditional on `ShopifyConfiguredCondition` (new): it
matches when `shopify.api-key` or `shopify.admin-api-access-token` has text, or when
`shopify.enabled=true`; `shopify.enabled=false` switches the SDK off. Once active, the whole
configuration is validated as before and an incomplete one fails with the existing
`ShopifyConfigException`. `ShopifyProperties` has the new property `enabled`.

**Files.** `config/ShopifyConfiguredCondition.java`, `config/ShopifyAutoConfiguration.java`,
`config/ShopifyProperties.java`, `src/main/resources/application.properties.example`.

**Tests.** `ShopifyAutoConfigurationRegistrationTest`: no `shopify.*` property, the context starts
without SDK beans (`staysInactiveWithoutShopifyProperties`, also with a blank key and a
non-credential property in `staysInactiveWithoutCredentialProperties`); partial properties fail
with the validation error (`failsWithPartialProperties`); full properties give the beans
(`configuresSdkWithoutComponentScanning`, existing); `shopify.enabled=true` without properties
fails with the validation error; `shopify.enabled=false` with full properties gives no beans.
The former `failsWithoutRequiredProperties` expected a failure without any property and is
replaced by these.

**Seen and not changed.** `shopify.admin-api-access-token` alone activates the SDK and then fails
validation, because `ConfigValidator` requires API key, secret and host name. `README.md`
recommends exactly that token-only configuration. This was so before; the test asserts the
current behaviour.

## Finding 8: Spring Boot floor

`README.md` (badge and "Requirements") and `CHANGELOG.md` ("Requirements" under Unreleased) state
Spring Boot 3.4 as the minimum, with the reason (`@Bean(defaultCandidate = false)` needs Spring
Framework 6.2). The mapper wiring is unchanged. The line "Spring Boot 3.2.0+" in the 1.0.0 entry
of the changelog is history and stays. **No Spring Boot version other than 3.5.16 was run, 3.4
included.**

## Finding 9: rate limiter

**Change.** `RateLimiter.acquire` rejects at once a request for more tokens than the bucket
capacity, and waiting has a deadline: the maximum wait of the limiter (`RateLimitConfig.maxWaitTime`,
one minute by default, passed in by `RateLimitService`) or of the new `acquire(int, Duration)`.
The capacity is read again at every attempt, so a throttle update that lowers it below a waiting
request fails that request. Both cases fail with the new `RateLimitPermitException`, whose message
names limiter, requested tokens and capacity or deadline.

**Files.** `ratelimit/RateLimiter.java`, `ratelimit/RateLimitService.java`,
`ratelimit/RateLimitPermitException.java`.

**Tests.** `RateLimiterTest`: `rejectsRequestAboveCapacity`, `failsWhenDeadlineCannotBeMet`,
`usesMaxWaitOfLimiter`, `waitsForPermitWithinDeadline`, `rejectsWaitingRequestWhenCapacityIsLowered`,
`failsAtDeadlineWhenBucketIsEmptiedWhileWaiting`.

## Finding 12: retry jitter

`RetryService.calculateDelay` applies the maximum again after the jitter.
`RetryServiceTest.testJitterDoesNotExceedMaxDelay` covers the saturated case (base delay equal to
the maximum, 50 % jitter: 2000 computed delays and one retry in virtual time after exactly the
maximum); `testJitterAndCapBelowSaturation` covers the range below it.

**Files.** `retry/RetryService.java`.

## Finding 13: timing assertions

No test has an upper bound on elapsed wall-clock time any more.

- Delay policy in virtual time: `GraphQLRetryPolicyTest`, `RestClientRetryPolicyTest`,
  `RetryServiceTest.testRetryAfterHeaderDecidesDelay`.
- HTTP tests keep request count, order and payload: `GraphQLClientTest`, `RestClientImplTest`,
  `ThrottlingIntegrationTest` (7 assertions), `ShopifyApiIntegrationTest.testRateLimiting`. Where
  they still read the clock it is a lower bound. The delays Shopify dictates in these tests were
  raised to 1.3 s, above the client's own 1 s, so the lower bound still shows that the dictated
  delay was used.
- `TEST_SETUP.md` describes the rule.

`RateLimiterTest` uses real time with lower bounds and generous deadlines; two of its tests depend
on a timer firing within about 500 ms of its due time.

## Left open (CHANGELOG "Known issues")

- 5: a failed product assignment after `collectionCreate` loses the ID of the created collection.
- 10: a missing resource (`{"data":{"product":null}}`) ends in a `NullPointerException`.
- 11: `removeProductsFromCollection` reads the collection before the removal job has finished.
- 14: `ShopifyApiMockIntegrationTest` asserts that unmapped REST order fields stay null.

## Not verified

- No request went to a real Shopify store. All HTTP tests run against MockWebServer; webhook
  tests sign their own bodies. A real webhook delivery was not received.
- Publishing and signing: not exercised (see findings 3 and 4). The workflows were read, not run.
- Spring Boot versions below 3.5.16: not run.
- The build targets Java 17 and ran on JDK 23; it was not run on a JDK 17.
- Whether Shopify really deduplicates a repeated `inventoryAdjustQuantities` or
  `appUsageRecordCreate` with the same key is taken from Shopify's documentation of these keys,
  not observed.
- The idempotency detection is a scanner, not a GraphQL parser. It is covered by
  `GraphQLOperationInspectorTest`; a document it misreads would be treated as either safe or not
  safe to replay, and only the cases in that test are known.
