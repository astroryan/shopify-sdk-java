# 24 — T1a: core runtime

Written on 2026-12-09 on branch `astroryan/mc-t1a-core-runtime`, on top of `06bf7da`. The code is committed in
`feaec68`; this report is the commit after it. Nothing was pushed, merged or published.

Result: the `core` module has the platform-independent runtime of design sections 3.1 to 3.4 and 3.6 to 3.9, and
the legacy Shopify clients send through it. `./gradlew clean build integrationTest --rerun-tasks --no-build-cache`
passes with 215 unit tests and 125 integration tests, none failed, none skipped. The core has no Spring
dependency. **Nothing was run against a real store.**

Four things of the T1a row are not in this branch, by the coordinator's decision of 2026-12-09 (section 5, item
1): `Commerce`, `spi.CommerceAdapter`, the `Capability` overload of `UnsupportedCapabilityException` and
`VerifiedWebhook.unifiedTopic()`. They need types of T1b. Section 6 gives their signatures for the follow-up
after the merge.

## 1. Public types of the core

Root package `io.github.astroryan.commerce`. Everything is plain Java 17; the core has no Lombok.

| Package | Type | What it is |
| - | - | - |
| root | `Platform` | Enum `SHOPIFY`, `SHOPLINE_GLOBAL`, `SHOPLINE_ASIA`, `CAFE24`; `key()` gives `shopify`, `shopline-global`, `shopline-asia`, `cafe24` |
| root | `StoreRef` | `record StoreRef(Platform platform, String storeId)`, `StoreRef.of(...)`; rejects a null platform and a blank ID |
| root | `CommerceRuntime` | `builder().tokenStore(..).transport(..).listener(..).build()`; holds `tokenStore()`, `transport()`, `mapper()`, `listeners()`; `close()` closes the connection pool it created |
| `auth` | `StoreToken` | The record of design 3.2; `nonExpiring(token)`, `expiresWithin(ahead, now)`; `toString()` prints no token |
| `auth` | `TokenStore`, `InMemoryTokenStore` | Design 3.2. `refreshExclusively` re-reads the stored token, calls the refresher only if it still equals `seen`, and saves the result before it returns it |
| `auth` | `TokenRefresher`, `OAuthFlow` | Design 3.2, to be implemented per platform |
| `auth` | `AccessTokenProvider` | `token(store)`, `refreshRejected(store, rejectedToken)`, `refreshNow(store)` |
| `http` | `HttpCall`, `HttpResult`, `HttpTransport`, `ReactorNettyHttpTransport` | Request and response with the body as bytes; the one transport on Reactor Netty |
| `http` | `ApiCallExecutor` | The pipeline of design 3.3: `execute(store, operation, call, replaySafety)` |
| `http` | `RequestAuthorizer`, `Throttle`, `ErrorDecoder`, `RetryPolicy` | The four interfaces a platform supplies. `Throttle.NONE`, `ErrorDecoder.BY_STATUS`, `ErrorDecoder.fromStatus(..)`, `RetryPolicy.STANDARD` are the defaults |
| `http` | `ReplaySafety` | `SAFE`, `UNSAFE`; `ofHttpMethod(method)` |
| `http` | `LeakyBucketThrottle` | The former `RateLimiter`, now a `Throttle` |
| `http` | `RestCall`, `RestResponse`, `RestInvoker` | `<T> Mono<RestResponse<T>> invoke(RestCall, TypeReference<T>)` |
| `http` | `GraphQlCall`, `GraphQlResult`, `GraphQlInvoker` | `Mono<GraphQlResult> invoke(GraphQlCall)` |
| `http` | `GraphQlOperationInspector` | `replaySafety(document, variables)`, `isMutation(document)` for raw documents |
| `error` | `CommerceException`, `ErrorKind`, `FieldError` | Design 3.6. `CommerceException.builder(kind, message)…build()` returns the subclass of the kind. `ErrorKind.ofHttpStatus(status)` |
| `error` | `ReauthorizationRequiredException`, `RateLimitedException`, `ValidationException`, `UnsupportedCapabilityException`, `WebhookVerificationException` | The subclasses. `RateLimitedException.retryAfter()`; `UnsupportedCapabilityException(Platform, String capability, String message)` |
| `webhook` | `WebhookRequest`, `WebhookVerifier`, `VerifiedWebhook` | Design 3.7, without `unifiedTopic()` |
| `json` | `CommerceJson` | `mapper()` builds a new mapper with the settings of design 3.8 |
| `observe` | `CommerceListener`, `CallEvent`, `RetryEvent`, `TokenEvent` | Design 3.9 |
| `spi` | — | `package-info.java` only, until the follow-up adds `CommerceAdapter` |

The retry rule in `RetryPolicy.STANDARD`: a throttled response (kind `RATE_LIMITED` with an HTTP status) is sent
again for every call, after `RateLimitedException.retryAfter()` or else after 1, 2 and 4 seconds; an HTTP 5xx
only for a `SAFE` call; nothing else; at most three resends; no wait longer than 30 seconds. `ApiCallExecutor`
itself handles the 401: one refresh through `AccessTokenProvider.refreshRejected`, one more send, and no second
refresh for the same call. A connection failure or timeout becomes `CommerceException` of kind `TRANSPORT` with
status 0 and is never sent again.

## 2. What moved out of `shopify/`, and what replaced `WebClient`

| Before (`shopify/…/shopify/`) | Now | How |
| - | - | - |
| `ratelimit/RateLimiter` | `core …/http/LeakyBucketThrottle` | `git mv`, Lombok removed, implements `Throttle`; same methods |
| `ratelimit/RateLimitPermitException` | `core …/error/RateLimitedException` | `git mv`, now a `CommerceException` of kind `RATE_LIMITED` |
| `client/graphql/GraphQLOperationInspector` | `core …/http/GraphQlOperationInspector` | `git mv`, public, returns `ReplaySafety`; the scanner is unchanged |
| `client/graphql/GraphQLRetryPolicy` (rule and delays) | `core …/http/RetryPolicy.STANDARD` | Rewritten on `CommerceException`; the Shopify part (`isThrottled`, `throttleDelay` from `extensions.cost`) stays in the shopify class |
| `RestClientImpl.rateLimitRetry()` | `core …/http/RetryPolicy.STANDARD` | Same |
| `client/HttpClientConfig` (connection pool, timeouts, compression, redirects) | `core …/http/ReactorNettyHttpTransport` | Rewritten; the shopify class now only creates the transport and builds URLs and the User-Agent |
| `client/HttpClientService`, `GraphQLClient`, `RestClientImpl` (sending, error mapping, retrying) | `core …/http/ApiCallExecutor`, `GraphQlInvoker`, `RestInvoker` | The shopify classes remain as thin facades with their old constructors and methods |

Tests that moved with them: `RateLimiterTest` → `core …/http/LeakyBucketThrottleTest` (6 tests),
`GraphQLOperationInspectorTest` → `core …/http/GraphQlOperationInspectorTest` (6), `RestClientRetryPolicyTest` →
`core …/http/RestClientRetryPolicyTest` (5, plus 2 new), `GraphQLRetryPolicyTest` → `core
…/http/GraphQLRetryPolicyTest` (8 of 9; the ninth, `throttleDelayComesFromCostExtension`, stays in a
`GraphQLRetryPolicyTest` of the shopify module because it reads Shopify's response).

What replaced `WebClient`:

- **Sending**: `HttpClient` of Reactor Netty directly, in `ReactorNettyHttpTransport`. One connection pool
  (`commerce-http-pool`, 100 connections, the limits of the old `HttpClientConfig`), connect timeout 10 s, response
  timeout 30 s, compression on, redirects followed.
- **JSON**: direct calls to the mapper the caller passes (`mapper.writeValueAsBytes`, `readValue`). The legacy
  Shopify clients pass the Shopify mapper of `JacksonConfiguration`; new platform code passes
  `CommerceRuntime.mapper()`.
- **Error statuses**: `WebClient.retrieve()` threw `WebClientResponseException`; now the transport returns every
  response and the `ErrorDecoder` of the pipeline decides.
- **Retry**: `retryWhen(Retry.from(..))` on a `WebClient` call is now the explicit loop in `ApiCallExecutor`.

How the legacy Shopify clients work now (all in `shopify/…/client/`, signatures unchanged):

| Class | Now |
| - | - |
| `HttpClientConfig` | Holds one `ReactorNettyHttpTransport`. `getTransport()`, `buildUserAgent(context)`, `buildAdminApiUrl(context, shop)`, `buildStorefrontApiUrl(context, shop)`, `getUserAgent()`. The four methods that returned a `WebClient` are gone; nothing outside `client/` called them |
| `GraphQLClient` | Builds a `GraphQlInvoker` per request with an authorizer for the token and version headers and a decoder that reads Shopify's `errors` and `THROTTLED`. Maps `CommerceException` back to `ShopifyGraphQLException`, `ShopifyHttpException` and, for a 4xx other than 429, `WebClientResponseException` |
| `RestClientImpl` | One `ApiCallExecutor`; every call is `UNSAFE` (section 5, item 3). Maps a failed response to `ShopifyApiException` with a `WebClientResponseException` of that status as cause |
| `HttpClientService` | One call through `ApiCallExecutor` with `ReplaySafety.ofHttpMethod`; returns `ShopifyHttpResponse`, fails with `ShopifyHttpException` |
| `ShopifyGraphQLClient`, `StorefrontGraphQLClient`, `ShopifyRestClient`, `RestClient`, `GraphQLRequest`, `GraphQLResponse`, `ShopifyHttpRequest`, `ShopifyHttpResponse` | Not changed |
| `ratelimit/RateLimitService` | Uses `LeakyBucketThrottle` instead of `RateLimiter` |

Not changed: `retry/*`, `ratelimit/RateLimitConfig`, `exception/*`, `monitoring/*`, `shopify/build.gradle`, every
file outside the paths of the T1a row, and the starter. `ShopifyAutoConfiguration` needed no edit, because the
constructors it calls are the same.

## 3. Evidence

| Check | Command | Result |
| - | - | - |
| Build and all tests | `./gradlew clean build integrationTest --rerun-tasks --no-build-cache` | BUILD SUCCESSFUL in 55s, 48 tasks executed |
| Core without Spring | `./gradlew :core:dependencies --configuration runtimeClasspath` and `compileClasspath`, searched for `springframework` | 0 lines in each. The runtime classpath is Reactor 3.7.19, Reactor Netty 1.2.18, Jackson 2.21.4 (databind, jsr310), SLF4J 2.0.18 |
| No Spring or Lombok in core sources | `git grep -n 'springframework\|lombok' -- core/src` | no match |

Test counts, summed from the JUnit XML files per module by `count_tests.py` (in the session scratchpad directory).
"Before" is `06bf7da` as the Task and `23-t0-module-split.md` state it; it was not measured again.

| Module | Unit before | Unit after | Integration before | Integration after |
| - | - | - | - | - |
| `core` | 0 | 80 (12 classes) | 0 | 0 |
| `shopify` | 142 | 117 (20 classes) | 125 | 125 (22 classes) |
| `spring-boot-starter` | 18 | 18 (3 classes) | 0 | 0 |
| **Total** | **160** | **215** | **125** | **125** |

Failed 0, skipped 0 in every row. The 25 tests fewer in `shopify`: 26 moved to `core` (6 + 6 + 5 + 9), and one of
the nine `GraphQLRetryPolicyTest` cases stays in `shopify`, so `shopify` + starter + the moved tests is 117 + 18 +
25 = 160. The core's 80 are those 25 moved cases, 2 added to `RestClientRetryPolicyTest`, and 53 in new classes.

The tests of table 7.3, each in its place and passing:

| Test of 7.3 | Where it is now | Changed? |
| - | - | - |
| `MutationReplayIntegrationTest`, `ThrottlingIntegrationTest` | `shopify`, integration | No. They run on the new transport |
| `GraphQLClientTest` (12) | `shopify …/client/graphql` | No |
| `GraphQLRetryPolicyTest` | `core …/http` (8) and `shopify …/client/graphql` (1) | Yes, see below |
| `RestClientRetryPolicyTest` | `core …/http` (5 + 2 new) | Yes, see below |
| `GraphQLOperationInspectorTest` | `core …/http/GraphQlOperationInspectorTest` (6) | Calls `replaySafety(document, variables)`; the documents and expectations are the same. The case "null request" is now "empty document" |
| `RateLimiterTest` | `core …/http/LeakyBucketThrottleTest` (6) | Class names only; messages and numbers asserted as before |
| `RateLimitServiceTest`, `RetryServiceTest` | `shopify` | One type name in `RateLimitServiceTest` |
| `WebhookControllerTest`, `WebhookProcessorTest`, `WebhookIntegrationTest`, `JacksonConfigurationTest`, `ShopifyAutoConfigurationRegistrationTest`, `SessionCleanupSchedulingTest`, `ShopifyPropertiesBindingTest` | Where T0 left them | No |

What changed inside the two moved retry tests, because the statics they called no longer exist:

- They now run a real `ApiCallExecutor` over a scripted in-memory transport (`StubTransport`), still in virtual
  time. Every delay assertion is the same (`expectNoEvent(delay − 1 ms)`, then the result): 400 ms for a
  throttled response, `Retry-After` in either case of the header name, 1 s, 2 s and 4 s without it, the 30 s cap,
  1 s after a 5xx for a safe call, four sends when the throttle does not stop.
- Failure types are the core's: `RateLimitedException` where the old tests expected `ThrottledException` or
  `WebClientResponseException.TooManyRequests`; `CommerceException` with the HTTP status where they expected
  `ShopifyHttpException`.
- A connection failure used to reach the caller as the same object; it now reaches the caller as the cause of a
  `CommerceException` of kind `TRANSPORT`, and the test asserts `getCause()` is that object.
- The old REST test listed 500, 502, 503 and 404 as "not sent again" without a method. The moved test asserts it
  for a `POST`; for a `GET` the new cases assert the resend after 1 s and after 1 s + 2 s.

The new tests the T1a row asks for:

| Required | Test |
| - | - |
| One refresh for two concurrent callers | `AccessTokenProviderTest.twoConcurrentCallersCauseOneRefresh` (the refresh is held open until both callers wait; one refresher call, both get the same token, a late caller with the old token gets the stored one), `.manyThreadsCauseOneRefresh` (16 threads) |
| 401, then refresh, then exactly one resend | `ApiCallExecutorTest.refreshesTokenAfterUnauthorizedAndSendsOnceMore` (MockWebServer, a `POST`: two requests, the second with the new token and the same body, the new pair stored), `.doesNotLoopOnUnauthorized` (a second 401: two requests, one refresh), `.failsWhenRefreshIsRejected`, `.unauthorizedWithoutTokenProvider` |
| Per-store throttle isolation | `ApiCallExecutorTest.throttleIsPerStore` (the second call of an exhausted store fails without a request; another store is served; one throttle made per store) |
| REST `GET` resent after 5xx, REST `POST` not | `RestInvokerTest.resendsGetAfterServerError`, `.doesNotResendPostAfterServerError` (MockWebServer), `RestClientRetryPolicyTest.serverErrorIsRetriedForRead`, `.readIsNotRetriedWithoutServerError` (virtual time) |

Other new test classes: `InMemoryTokenStoreTest` (5), `GraphQlInvokerTest` (5), `ReactorNettyHttpTransportTest`
(7: headers and bytes, error status as a result, empty body, gzip, connection reuse, response timeout, connection
failure), `CommerceJsonTest` (6), `CommerceExceptionTest` (5).

## 4. What needs a live store

Nothing here was checked against a platform. All HTTP tests use MockWebServer or the in-memory transport.

- That each platform's 401 really means "not processed", which is what makes the resend of a write after a
  refresh safe (design 3.2, item 3).
- That each platform sends `Retry-After` as seconds (the parser accepts decimals such as `2.0`, not an HTTP date).
- The concurrency of refresh against a real rotating refresh token (Cafe24, Shopify, SHOPLINE Asia): only
  `InMemoryTokenStore` was tested, in one process.
- Timeouts and connection reuse against the real hosts, HTTP/2 included: MockWebServer speaks HTTP/1.1 here.
- Everything the four pipeline interfaces isolate: throttle signals, bucket sizes, error bodies (design 3.4, 3.6
  and 8.5). The core has only the defaults.

## 5. Deviations from the design, with the reason

1. **`Commerce`, `spi.CommerceAdapter`, the `Capability` constructor of `UnsupportedCapabilityException` and
   `VerifiedWebhook.unifiedTopic()` are not written.** They reference `CommerceClient`, `Capability` and
   `WebhookTopic`, which T1b creates in parallel, so this branch could not compile with them. The coordinator
   chose this on 2026-12-09 (answer to question `msg_4dbafa03601e`). `core.spi` holds a `package-info.java` only.
2. **The legacy Shopify classes stay in `shopify` as facades, with their Spring annotations.** Design 7.1 moves
   `client/*`, `exception/*`, `retry/*` and `ratelimit/*` into the core and removes `monitoring/*`. The 69
   services, `ShopifyApi`, `ShopifyOAuth`, `TestApplication` and the integration tests use these classes by name,
   constructor and exception type, and none of them is in the paths of the T1a row. So: the logic moved to the
   core, the names stayed. `ShopifyApiException` and its subclasses, `RetryService`, `RetryConfig`,
   `RateLimitService`, `RateLimitConfig`, `MonitoringService` and `ApiMetrics` are unchanged and go when `SH-AD`
   deletes `ShopifyApi` and the services.
3. **The legacy `RestClientImpl` does not send a `GET` again after a 5xx.** The core does (design 3.4), but
   `ThrottlingIntegrationTest.testRestServerErrorIsNotRetried` asserts one request for a `GET` answered with 503,
   and that test is in table 7.3 and outside my paths. The legacy client marks every call `UNSAFE`, which is its
   behaviour of before. `SH-RT`'s generic REST client should use `RestCall`'s default (`GET` and `HEAD` safe).
4. **The legacy clients still create `WebClientResponseException` objects** as the failure type callers know:
   `ThrottlingIntegrationTest` asserts `WebClientResponseException.TooManyRequests` as the cause of a REST 429.
   No request goes through `WebClient`. `RetryService` still recognises the type. This keeps `spring-webflux` on
   the `shopify` classpath until `SH-AD`.
5. **`JacksonConfiguration` and `ShopifyObjectMapper` stay in `shopify/config/`** (7.1 sends them to
   `core.json`; `23-t0-module-split.md` expected T1a to move the first). `config/` is not in the T1a row, and
   the two mappers must differ while the legacy models exist: `CommerceJson` omits null fields and reads unknown
   enum values as the default constant, which would change the request bodies and the enum handling the legacy
   tests assert. `CommerceJson.mapper()` is new and has its own test.
6. **`CommerceJson` reads an unknown enum value as null when the enum has no `@JsonEnumDefaultValue` constant.**
   The design names only the default constant. Without the fallback, one hand-written enum without the constant
   would fail a whole response.
7. **`CommerceJson` writes null values of a `Map`.** Null properties of objects are omitted as designed. A map is
   how a raw GraphQL call passes variables, and design 3.8 says a raw call is the way to send an explicit null.
8. **The idempotency-key detection stays in the core's `GraphQlOperationInspector`** (7.1 puts it in `shopify`).
   It is one scanner pass together with the mutation detection; splitting it means two scanners. SHOPLINE global
   must not use `replaySafety(..)` for its raw client, because a SHOPLINE mutation with an argument named
   `idempotencyKey` would count as safe: it should set `UNSAFE` from `isMutation(..)`.
9. **`CallEvent` carries the response headers instead of request ID, throttle state and deprecation notice.**
   The three values are in headers whose names differ per platform, and the core does not know them.
10. **`ErrorDecoder.decode` is called for every response and returns null for a success.** The design calls it
    for failures, but Shopify and SHOPLINE report throttling in a 200 response. The wait before a resend comes
    from the decoder (`retryAfter` on the builder), so a platform normally needs no `RetryPolicy` of its own.
11. **`TokenStore.refreshExclusively` saves the refresher's result.** The design's Javadoc does not say who
    saves. Saving inside the exclusive section is what `C24-RT`'s evidence needs ("stored before the access
    token is used"), so it is part of the contract, and a custom `TokenStore` must do the same.
12. **The throttle of `ApiCallExecutor` is `Throttle.NONE` unless the platform passes a factory.** "On by
    default" (3.4) is therefore the job of each entry class in the `-RT` Tasks. The legacy Shopify clients have
    no client-side throttle, as before.
13. **`ReactorNettyHttpTransport` has a response timeout only and no size limit.** The old client also added
    Netty read and write timeout handlers and `WebClient`'s 5 MB limit on a response body. The response timeout
    covers the wait for an answer, which is what the existing timeout test asserts; the limit was a setting of
    `WebClient`'s codecs and has no counterpart yet. A platform that needs one adds it in the transport.
14. **Small additions the design does not list**: `Platform.key()`, `StoreToken.nonExpiring` and
    `expiresWithin`, `AccessTokenProvider.refreshRejected`, `RestCall.builder`, `GraphQlCall.raw`,
    `ErrorKind.ofHttpStatus`, `CommerceListener.each`, `WebhookRequest.header`. Each is used by the pipeline or
    saves every platform the same few lines.
15. **`ErrorKind.ofHttpStatus` knows 402 and 423 as `STORE_UNAVAILABLE`, not SHOPLINE global's 433 to 436.**
    Those are one platform's codes and belong in its decoder.
16. **No dependency was removed from `shopify/build.gradle`** (7.2). The file belongs to `SH-GEN`.

Behaviour of the legacy Shopify clients that changed. No existing test covered these cases:

| Where | Before | Now |
| - | - | - |
| `HttpClientService` (used by `ShopifyOAuth` for the code exchange) | Sent any request again after 429 and after 5xx, up to three times, and then failed with `ShopifyHttpException(500, "Max retries exceeded")` | The core rule: a `POST` is sent again after 429 only; the failure is the `ShopifyHttpException` of the last status, without response headers |
| `GraphQLClient`, request body | `{"query":…,"variables":null,"operationName":null}` when there are none | The two keys are left out when null |
| `GraphQLClient`, a 200 response with an empty body | Completed without a value | Fails with `ShopifyGraphQLException` ("Failed to parse GraphQL response") |
| `GraphQLClient` and `RestClientImpl`, connection failure or timeout | `WebClientRequestException` | GraphQL: `CommerceException` of kind `TRANSPORT` with the Netty exception as cause. REST: `ShopifyApiException` with the Netty exception as cause |
| `RestClientImpl`, request body | Written by `WebClient`'s own Jackson encoder | Written by the Shopify mapper |
| `GraphQLClient` | — | Builds an `ApiCallExecutor` and a `GraphQlInvoker` per request, because the token and headers are arguments of each call. Small objects, no connection setup |

## 6. The follow-up after the merge

Mechanical once T1b's types are in the module. `<api>` and `<model>` stand for the packages T1b chose.

```java
// core.spi
public interface CommerceAdapter {
    Platform platform();
    CommerceClient client(StoreRef store);          // <api>.CommerceClient
}

// root package
public final class Commerce {
    /** @throws IllegalArgumentException when two adapters are for the same platform */
    public static Commerce of(CommerceAdapter... adapters);
    public Set<Platform> platforms();
    /** @throws IllegalArgumentException naming the registered platforms, when none is for store.platform() */
    public CommerceClient client(StoreRef store);
}

// core.error.UnsupportedCapabilityException: a second constructor, delegating with capability.name()
public UnsupportedCapabilityException(Platform platform, Capability capability, String message);

// core.webhook.VerifiedWebhook: one more method
WebhookTopic unifiedTopic();                        // UNKNOWN when the topic has no unified counterpart
```

Also in the follow-up: a test for `Commerce` (two platforms, duplicate platform, unknown platform), and the line
about `CommerceAdapter` in `spi/package-info.java`.

## 7. What later Tasks can rely on, and what they must not assume

**T1b**

- Can rely on: `Platform` (with `key()` for the JSON keys of 6.4), `StoreRef`, the exceptions of section 1,
  `CommerceListener.onExtensionIgnored(Platform, Class<?>)`, `CommerceJson.mapper()`.
- `ValidationException` has no public constructor: build it with
  `CommerceException.builder(ErrorKind.VALIDATION, message).platform(..).fieldErrors(..).build()`, which returns
  a `ValidationException`.
- `UnsupportedCapabilityException` takes the capability name as a `String` until the follow-up.
- Must not assume: that `CommerceJson.mapper()` knows the extension types of 6.4. It registers the `java.time`
  module and nothing else; the `ExtensionTypes` lookup is T1b's to add, as a Jackson module that
  `CommerceJson.mapper()` registers at the merge, or as a mapper T1b derives.
- Must not assume that `core/build.gradle` changed: it is as T0 left it.

**The `-RT` Tasks (`SH`, `SG`, `SA`, `C24`)**

- Build one `ApiCallExecutor` per API of the platform (Admin, Storefront, …) in the entry class, with:
  `transport(runtime.transport())`, an `authorizer`, `throttle(store -> new …Throttle(..))`, an `errorDecoder`,
  `tokens(new AccessTokenProvider(runtime.tokenStore(), refresher, runtime.listeners()))`,
  `listeners(runtime.listeners())`. Keep the executor: it holds the throttle of each store.
- An authorizer gets the store's current `StoreToken`, or null when the executor has no token provider (an API
  with a fixed key, such as a Storefront token).
- A decoder returns null for a success and starts a failure from `ErrorDecoder.fromStatus(store, result)`, which
  already has kind, status, body and the `Retry-After` wait. For a throttle signal in a 200 response it returns
  kind `RATE_LIMITED` with `retryAfter(..)` and the HTTP status; the resend then follows without a `RetryPolicy`.
- A `TokenRefresher` fails with kind `REAUTHORIZATION_REQUIRED` when the platform rejects the refresh or the
  token cannot be refreshed, and with any other kind when the outcome is unknown. It does not save the token.
- Must not assume: that anything throttles by default (item 12); that a `LeakyBucketThrottle` corrects itself
  from headers (call `updateFromHeaders` or `updateFromThrottleStatus` from `Throttle.update`); that the core
  refreshes tokens in the background; that `InMemoryTokenStore` is safe for more than one process; that
  `GraphQlOperationInspector.replaySafety` fits a platform without idempotency keys (item 8).
- `SH-RT`: the Shopify-specific throttle reading is in `shopify/…/client/graphql/GraphQLRetryPolicy`
  (`isThrottled`, `throttleDelay`) with its test; `GraphQLClient.decode` shows the decoder shape. Both are
  legacy code to copy from, not to depend on.

**`SH-GEN`, `SG-GEN`, `SA-GEN`, `C24-GEN` and T2**

- Generated REST code builds a `RestCall` (`RestCall.builder(store, method, path).operation(id).query(name,
  value).body(object).build()`) and calls `RestInvoker.invoke(call, new TypeReference<T>() {})`. The path is
  appended to the base URL the entry class gives the invoker; query values are percent-encoded by the invoker;
  a null query value is skipped; the body is written with the invoker's mapper. `RestResponse` has status,
  headers and the typed body (null for an empty response).
- Generated GraphQL code builds a `GraphQlCall` with its `ReplaySafety` set from the schema. `GraphQlResult`
  holds `data`, `errors` and `extensions` as `JsonNode`.
- T2 wrote its templates without these classes. If its `RestCall` or `RestInvoker` stand-ins differ from the
  signatures above, the templates need the adjustment at the merge.

**`ST` (starter)**

- `CommerceRuntime` has no Spring type and is `AutoCloseable`: a bean with `destroyMethod = "close"` (Spring's
  default inference finds `close`).
- `CommerceRuntime.mapper()` is the mapper to expose as the non-default-candidate bean. The Shopify services
  still need the mapper of `JacksonConfiguration` under `@ShopifyObjectMapper` until `SH-AD`; the two are
  different objects with different settings (item 5).
- `ShopifyAutoConfiguration` still defines `HttpClientConfig`, `HttpClientService`, `GraphQLClient`,
  `RestClient`, `RateLimitService`, `RetryService` and `MonitoringService` beans, unchanged. Each
  `HttpClientConfig` creates its own connection pool and nothing closes it; before T1a the pool was not closed
  either.
- There is no `Commerce` bean to define until the follow-up of section 6.

## 8. Not verified

- No request went to a real store (section 4).
- `./gradlew javadoc` and the publish tasks were not run. The core's POM was not regenerated or read.
- The build ran on the machine's JDK with a Java 17 target; it was not run on a JDK 17.
- `InMemoryTokenStore.refreshExclusively` was tested with two callers held at a gate and with 16 threads, not
  with a stress or model-checking tool.
- The legacy behaviour changes of section 5 are stated from reading the old and the new code; no test compares
  the two.
- The baseline counts at `06bf7da` were taken from the Task, not measured.
