# 46 — The Spring Boot starter (Task `ST`)

Written on 2026-12-09 on branch `astroryan/mc-starter`, created from `feature/multi-commerce-sdk` at `4864095`.
The Task wrote the common part of `spring-boot-starter` (design `20`, section 9.2, row `ST`), moved the four
platform auto-configurations onto it and removed what described the 1.x starter. The configuration reference
is `45-starter-configuration.md`. Only `spring-boot-starter/**` and these two documents changed.

**Nothing here was checked against a real store.** Every webhook delivery in the tests is signed by the test
the way the platform's documentation describes.

## 1. Beans and their conditions

"Platform active" is the one activation rule, `CommercePlatformCondition`, used through
`@ConditionalOnCommercePlatform(Platform…)`: the platform's entry class is on the classpath, and
`commerce.<key>.enabled` is `true`, or is not set and one of the platform's activating keys has a value
(`false` always switches off). The keys per platform are in `45`, section 2.

### Common: `CommerceAutoConfiguration`

Ordered before the four platform classes. The whole class needs **any** platform to be active, so an
application without a `commerce.*` property gets none of these.

| Bean (name) | Type | Further condition | What it is |
| - | - | - | - |
| `commerceTokenStore` | `TokenStore` | The application has no `TokenStore` and no `CommerceRuntime` bean | `InMemoryTokenStore` |
| `commerceRuntime` | `CommerceRuntime` | The application has none | Built on the `TokenStore` bean and every `CommerceListener` bean (ordered); closed with the context |
| `commerceObjectMapper` | `ObjectMapper` | No bean of that name | `runtime.mapper()`, `defaultCandidate = false`: never injected by type, and Spring Boot's own mapper is still created |
| `commerce` | `Commerce` | The application has none | `Commerce.of(..)` over every `CommerceAdapter` bean |
| `commerceTokenStoreCheck` | `SmartInitializingSingleton` | — | Logs the Cafe24 warning of section 3, once, after all singletons exist |
| `commerceWebhookController` | `WebhookController` | Servlet web application, `commerce.webhook.enabled=true`, the application has none | The endpoint of section 2, over every `PlatformWebhookVerifier` and `WebhookHandler` bean (ordered) |
| — | `WebhookProperties` | With the controller | `commerce.webhook.*` |

### Per platform

Each class keeps its `@ConditionalOnClass` on the entry class and now carries
`@ConditionalOnCommercePlatform(<its platform>)`. All of them take the common `CommerceRuntime`.

| Class | Beans | Further condition |
| - | - | - |
| `ShopifyAutoConfiguration` | `ShopifyApp`, `Shopify`, `ShopifyWebhookVerifier` (with `webhook-secret` when set), `JwtTokenValidator`, `SessionStore` (`InMemorySessionStore`), `SessionManager` | Each: the application has none |
| | `shopifyCommerceAdapter`, `shopifyPlatformWebhookVerifier` | — |
| `ShoplineGlobalAutoConfiguration` | `ShoplineGlobalApp`, `ShoplineGlobal` | Each: the application has none |
| | `shoplineGlobalCommerceAdapter`, `shoplineGlobalPlatformWebhookVerifier` | — |
| `ShoplineAsiaAutoConfiguration` | `ShoplineAsia` | The application has none |
| | `shoplineAsiaCommerceAdapter` | No bean of that name |
| | `shoplineAsiaPlatformWebhookVerifier` | — |
| | `shoplineAsiaInstallationTokenHandler` (`WebhookHandler`, highest precedence) | `commerce.webhook.enabled=true` |
| `Cafe24AutoConfiguration` | `Cafe24App`, `Cafe24`, `Cafe24WebhookVerifier` | Each: the application has none |
| | `cafe24CommerceAdapter` | No bean of that name |
| | `cafe24PlatformWebhookVerifier` | — |

A partial configuration fails in the bean method that builds the platform's app (`shopifyApp`,
`shoplineGlobalApp`, `shoplineAsia`, `cafe24App`) through `CommercePlatformCondition.requireConfigured`, with
an `IllegalStateException` naming every missing key. An application that defines that bean itself is not
checked.

What changed in the four classes, and what they had stubbed for themselves:

| Class | Removed | Added |
| - | - | - |
| Shopify | Its own `commerceRuntime` bean; `ShopifyConfiguredCondition` (deleted) and the validation code in `shopifyApp` | The common condition and check; `shopifyPlatformWebhookVerifier` |
| SHOPLINE global | `@ConditionalOnProperty(app-key)` | The common condition and check (a missing `app-secret` was an `IllegalArgumentException` "appSecret must not be blank"); the verifier bean; `enabled` |
| SHOPLINE Asia | `@ConditionalOnProperty(user-agent)` | The common condition and check; the verifier bean; the installation token handler; `enabled` |
| Cafe24 | `@ConditionalOnProperty(client-id)`, `@ConditionalOnBean(CommerceRuntime)` | The common condition and check (a missing `client-secret` was a `NullPointerException`); the verifier bean; `enabled` |

`PlatformWebhookVerifier(platform, verifier)` is new: a `WebhookVerifier` does not name its platform, so four
beans of that type could not be told apart (report `42`, section 10, item 3).

## 2. The webhook endpoint

`WebhookController`, `POST /webhooks/{platform}` (and with a trailing slash), `{platform}` being the platform
key. One method, for all platforms:

1. No verifier for the key: **404**, before the body is read.
2. The body is read from the request's input stream as bytes; the headers are copied name by name; the query
   is parsed from the query string itself. The controller has no mapper and parses nothing of the body. It does
   not use `@RequestBody` or the request's parameter map: for a body declared as a form, Spring MVC and the
   servlet container may rebuild the body from parameters, which is not the bytes that arrived. The test
   `WebhookControllerTest.verifiesAFormBodyOverItsBytes` holds the behaviour of the endpoint as built; that
   `@RequestBody` fails it was not tried.
3. `verifier.verify(..)` throws `WebhookVerificationException`: **401**, the reason goes to the log at `WARN`,
   not to the caller. No handler is called.
4. The verified delivery has a `replyBody()`: **200** with those bytes as `text/plain`. No handler is called.
5. Otherwise every `WebhookHandler` bean in order; one throws: **500**, logged at `ERROR`, the rest not called.
6. **200** with an empty body.

There is no second mapping and no path that reaches a handler without step 3
(`WebhookControllerTest.hasNoUnverifiedEndpoint`).

| Platform | Verifier used | Proof checked | Store from | Notes |
| - | - | - | - | - |
| Shopify | The `ShopifyWebhookVerifier` bean | `X-Shopify-Hmac-SHA256`: base64 HMAC-SHA256 of the body with the client secret, or with `commerce.shopify.webhook-secret` | `X-Shopify-Shop-Domain` | No reply body |
| SHOPLINE global | `shoplineGlobal.webhookVerifier()` | `X-Shopline-Hmac-Sha256`: HMAC-SHA256 of the body with the app secret, base64 or hex | `X-Shopline-Shop-Domain` | No reply body |
| SHOPLINE Asia | `shoplineAsia.webhookVerifier()` | `?sign=`: hex HMAC-SHA256 of timestamp, colon and canonical body with the client secret; timestamp from `x-shopline-developer-event-timestamp` | `merchant_id` of the body | **Handshake**: the unsigned body `{"topic":"webhook/verification"}` is answered with the base64 of `application-id` as `text/plain`. The installation token topics are saved or deleted in the `TokenStore` by a handler of the starter that runs first; if that fails the answer is 500 |
| Cafe24 | The `Cafe24WebhookVerifier` bean | `X-API-Key` equals `commerce.cafe24.webhook-key`, in constant time. Without a configured key every delivery is refused | `resource.mall_id` of the body | **The body is not signed.** A changed body with the right key is accepted; `WebhookEndpointTest.cafe24DoesNotSignTheBody` pins that so that it is not overlooked |

Differences to the endpoint that was there (`SH-AD`'s, Shopify only): the path variable; registered by the
auto-configuration instead of by a component scan; the switch is `commerce.webhook.enabled` instead of
`commerce.shopify.webhook.enabled`; an accepted delivery is answered with an empty body instead of the text
"Webhook processed successfully" (the Javadoc of `VerifiedWebhook.replyBody()` asks for an empty 200); a
platform that is not active answers 404.

## 3. The in-memory token store and Cafe24 (risk R4)

When the runtime's token store is an `InMemoryTokenStore` and an adapter of Cafe24 is in the context, the
starter logs once at start-up, at `WARN`, from `CommerceAutoConfiguration`:

> Cafe24 is active and the tokens of its malls are kept in memory (InMemoryTokenStore). Cafe24 replaces the
> refresh token with every refresh and revokes the old one at once: with more than one application instance,
> or after a restart, a mall loses its grant and the merchant must authorize the app again. Define a TokenStore
> bean over shared storage that holds a lock per store during refreshExclusively.

It is also logged when the application builds its own `CommerceRuntime` without a token store. It is not
logged when the application defines a `TokenStore`, or when Cafe24 is not active. The contract of a shared
store is `45`, section 7.

## 4. Removed from the legacy starter

| Removed | Why | In its place |
| - | - | - |
| `src/main/resources/META-INF/spring.factories` | The pre-Boot-3 registration of `ShopifyAutoConfiguration` under `EnableAutoConfiguration`. Spring Boot 3 does not read that key; nothing else was in the file | `META-INF/spring/…AutoConfiguration.imports`, now five lines |
| `src/main/resources/application.properties.example` | It listed the 1.x keys `shopify.*`, none of which exists any more | `45-starter-configuration.md` |
| `starter/shopify/ShopifyConfiguredCondition` | Shopify's own activation rule | `CommercePlatformCondition`, the same rule for four prefixes |
| `ShopifyAutoConfiguration.commerceRuntime` | A platform class defining the shared runtime | `CommerceAutoConfiguration.commerceRuntime` |
| `commerce.shopify.webhook.enabled` | A switch per platform for a Shopify-only endpoint | `commerce.webhook.enabled` |

No `shopify.*` key is left in the starter: the generated `spring-configuration-metadata.json` holds the five
groups `commerce.shopify`, `commerce.shopline-global`, `commerce.shopline-asia`, `commerce.cafe24` and
`commerce.webhook` with 28 keys, and there was no hand-written metadata file. The table from old keys to new
ones is `45`, section 8.

Not removed, and why: `src/test/resources/mockito-extensions/org.mockito.plugins.MockMaker` (a test setting,
not a description of the legacy starter); the Lombok lines of `build.gradle` (`ShopifyProperties` and
`ShoplineAsiaProperties` use it); `README.md` and `CHANGELOG.md` at the root, which still describe 1.x and are
Task `REL`'s.

## 5. Tests

`build.gradle` gained the one line report `40` asked for,
`testImplementation 'org.springframework.boot:spring-boot-starter-web'`.

**Starter: 31 tests before, 53 now. None was deleted, skipped or weakened.** Two tests asserted the stubs that
this Task removed, and each is replaced by a test of the same class:

| Was | Asserted | Replaced by | Asserts |
| - | - | - | - |
| `Cafe24AutoConfigurationTest.withoutARuntimeThereIsNoCafe24Bean` | No `Cafe24` bean while no runtime bean exists | `withoutARuntimeOfTheApplicationCafe24RunsOnTheCommonRuntime` | `Cafe24` exists on the one common runtime, whose token store is the `TokenStore` bean |
| `ShoplineAsiaAutoConfigurationTest.failsWithoutARuntime` | The context fails and names `CommerceRuntime` | `runsOnTheCommonRuntime` | The context starts; one runtime; `Commerce` holds SHOPLINE Asia |

Changed assertions in tests that stay, said plainly:

- `ShopifyAutoConfigurationRegistrationTest.keepsTheSdkMapperApartFromTheApplicationsMapper` (finding 8)
  asserted that Spring Boot's `jacksonObjectMapper` is the only `ObjectMapper` bean, because `SH-AD` had
  removed the SDK's mapper bean. The Task asks for that bean again, so the test now asserts the form of the
  original finding: two beans, `context.getBean(ObjectMapper.class)` is Spring Boot's, and
  `commerceObjectMapper` is the runtime's mapper. The rest of the test is unchanged.
- `…configuresSdkWithoutComponentScanning` takes `Commerce` from the context instead of building it, and
  `assertNoSdkBeans` also checks `Commerce`, `TokenStore` and `commerceObjectMapper`.
- `WebhookControllerTest` goes through `MockMvc` again (`standaloneSetup`). Its seven cases keep their
  assertions; the expected mapping paths are the new ones; one case is new (the form body). The difference
  ledger `41` recorded stays: a body in a declared non-UTF-8 charset is verified over its bytes, and its
  decoding with that charset is not asserted (the verifier's behaviour, not the endpoint's).
- The three platform test classes and `ShopifyPropertiesBindingTest` load `CommerceAutoConfiguration` beside
  their own class.

| Class | Before | Now |
| - | - | - |
| `shopify.ShopifyAutoConfigurationRegistrationTest` | 9 | 9 |
| `shopify.ShopifyPropertiesBindingTest` | 3 | 3 |
| `shopify.ShopifySessionSchedulingTest` | 3 | 3 |
| `webhook.WebhookControllerTest` | 7 | 8 |
| `cafe24.Cafe24AutoConfigurationTest` | 3 | 3 |
| `shoplineasia.ShoplineAsiaAutoConfigurationTest` | 3 | 3 |
| `shoplineglobal.ShoplineGlobalAutoConfigurationTest` | 3 | 3 |
| `CommerceAutoConfigurationTest` (new) | — | 11 |
| `webhook.WebhookEndpointTest` (new) | — | 10 |
| **Total** | **31** | **53** |

## 6. Evidence

| Asked | Held by |
| - | - |
| Finding 6: no scheduling switched on; the session store's own thread stops with the context | `ShopifySessionSchedulingTest` (3), unchanged, passing with the common runtime |
| Finding 7: beans only when configured or switched on; a partial configuration names the missing keys | `ShopifyAutoConfigurationRegistrationTest`: `staysInactiveWithoutShopifyProperties`, `staysInactiveWithoutCredentialProperties`, `failsWithPartialProperties`, `failsWhenEnabledWithoutProperties`, `staysInactiveWhenSwitchedOff`, unchanged in what they assert. For the other three prefixes: `CommerceAutoConfigurationTest.partialConfigurationNamesTheMissingKeys`, `switchedOffPlatformsStayOut` |
| Finding 8: the SDK's mapper never replaces the application's | `…keepsTheSdkMapperApartFromTheApplicationsMapper` (section 5) |
| Finding 2: verification over the bytes received | `WebhookControllerTest` through `MockMvc` (8) |
| Only the Cafe24 module on the classpath: starts, no Shopify bean | `CommerceAutoConfigurationTest.onlyCafe24OnTheClasspath`: the other three platforms are configured as well and their packages hidden; `Cafe24` and `Commerce` with `CAFE24` only; no bean whose name contains `shopify` or `shopline` |
| The same shape for one other platform | `…onlyShopifyOnTheClasspath`; and `noModuleOnTheClasspath` (all four hidden: no bean of the SDK) |
| No `commerce.*` property: no bean of the SDK | `…noCommercePropertyNoSdkBean` (23 types checked, with every module on the classpath; also with non-credential keys, `commerce.webhook.enabled=true` and legacy `shopify.*` keys) and `ShopifyAutoConfigurationRegistrationTest.staysInactiveWithoutShopifyProperties` under full `@EnableAutoConfiguration` |
| Webhook per platform through `MockMvc`: valid accepted, altered rejected | `WebhookEndpointTest`: `shopify`, `shoplineGlobal`, `shoplineAsia`, `cafe24`, in a servlet context with `WebMvcAutoConfiguration` and the controller from the auto-configuration. **Cafe24: an altered body cannot be rejected** (nothing signs it); a wrong key, no key, a body without a mall and a non-JSON body are (`cafe24`, `cafe24WithoutAKey`) |
| A platform that is not configured is refused | `…refusesAPlatformThatIsNotConfigured`: with only Cafe24 configured, correctly signed deliveries for the other three, their handshake, an unknown name and `CAFE24` in capitals answer 404, and no handler is called; the control delivery to `cafe24` is accepted |
| The SHOPLINE Asia handshake is answered | `…shoplineAsiaHandshake`: 200, `text/plain`, base64 of the application ID, no handler. Also `shoplineAsiaInstallationToken` |
| The endpoint exists only when switched on | `CommerceAutoConfigurationTest.theWebhookEndpointIsOptIn`; `WebhookEndpointTest.offersOnlyThePostEndpoint` |
| The Cafe24 in-memory warning is logged once | `CommerceAutoConfigurationTest.warnsOnceAboutCafe24OnTheInMemoryStore` (exactly one `WARN` event of the class's logger) and `doesNotWarnWithoutCause` |

`./gradlew clean build integrationTest --rerun-tasks` at `3f2b9e6`: **BUILD SUCCESSFUL in 1m 33s**, 100 tasks,
98 executed, no failed test. It ran once. Counts from the test reports:

| Module, `test` | Expected | Run | Skipped | Failed |
| - | - | - | - | - |
| `core` | 256 | 256 | 2 | 0 |
| `shopify` | 144 | 144 | 2 | 0 |
| `shopline-global` | 139 | 139 | 2 | 0 |
| `shopline-asia` | 125 | 125 | 2 | 0 |
| `cafe24` | 108 | 108 | 0 | 0 |
| `spring-boot-starter` | at least 31 | **53** | 0 | 0 |
| `build-logic` | 38 | 38 | 0 | 0 |
| `openapi-client-test` | 8 | 8 | 0 | 0 |

The skipped tests are not this Task's: `git diff 4864095 HEAD` shows no change outside `spring-boot-starter/`
and `claudedocs/`, and the three platform modules skip two tests each as the core does (the kit's assumption
on a capability that requires no extension, guide `27`, section 7). The Task text lists the skips for the core
only; the count per module is as the reports show it. `integrationTest` ran in every module and has no test
tagged `integration` in the starter.

## 7. Asked by the platform reports: done, and not done

| Report | Asked | Done |
| - | - | - |
| `40`, 1 | The Spring MVC test dependency; `WebhookControllerTest` back on `MockMvc` | Yes |
| `40`, 2; `42`, 1 and 2; `43`, 1 and 2; `44` | The common `CommerceRuntime` ordered before the platform classes; `Commerce` of all adapters | Yes |
| `40`, 3; `42`, 4; `43`, 6; `44` | One activation condition | Yes. Shopify's rule, for all four. SHOPLINE Asia is also activated by `client-id` or `client-secret`, so that credentials without `user-agent` fail with a message instead of doing nothing |
| `40`, 4; `42`, 3; `43`, 3; `44`; `34`, request 8 | The unified endpoint with handshake and key check | Yes, section 2 |
| `43`, 4 | The installation token of SHOPLINE Asia | Yes: a handler of the starter, before the application's |
| `43`, 5 | Endpoint live before `subscribe` | Documented (`45`, section 6); nothing to build |
| `40`, 5 | The legacy files of the starter | Yes, section 4. `README.md` and `CHANGELOG.md` are not this Task's |
| `44` | A scheduler that refreshes idle Cafe24 malls | **No.** The Task says no application-wide scheduling, and design 3.2 leaves it to the application. Documented in `45`, section 4.4 |
| `40`, question 5 | A hint when a legacy `shopify.*` key is seen | **No.** It is an open question for the owner; today such keys are ignored silently |

## 8. Needed from the core or a platform module, and not got

Nothing was asked for and nothing blocked the Task. Three things would be cleaner with a change that is not
mine to make:

1. **`WebhookVerifier` does not name its platform.** The starter wraps each verifier in
   `PlatformWebhookVerifier`. A `platform()` method on the core interface would make the wrapper unnecessary.
2. **`WebhookRequest.query` is a `Map<String, String>`.** The endpoint therefore percent-decodes the query
   string and keeps the first value of a repeated name. No verifier needs more today (`sign` is hexadecimal).
3. **The required keys of a platform are written twice**: in each `…App` class (which fails with its own
   message) and in `CommercePlatformCondition` (which fails first, with the key names). A platform that gains a
   required field must be added in both places.

## 9. Not verified

- No delivery of a real platform reached the endpoint. Header names, the encoding of SHOPLINE global's
  signature, SHOPLINE Asia's signature and handshake, and whether Cafe24 really sends `X-API-Key` on every
  delivery are the verifiers' open points (reports `30` to `33`); the endpoint passes on what arrives.
- "Only the Cafe24 module on the classpath" is a context whose class loader hides the packages of the other
  three modules (`FilteredClassLoader`). The modules are on the test's own classpath; no build with a reduced
  dependency set and no sample application was run.
- Only Spring Boot 3.5.16. The floor of 3.4 is stated, not run.
- The endpoint ran under `MockMvc` only: no servlet container, so no real request parsing, no container body
  limit, no filter chain of an application. It was not run in a WebFlux application; there it is not registered.
- An environment variable as the source of an activating key (`COMMERCE_CAFE24_CLIENT_ID`) was not tested;
  `clientId` and `client_secret` were.
- The `TokenStore` sketch of `45`, section 7, was not compiled.
- The warning is logged when all singletons exist. An application with `spring.main.lazy-initialization=true`
  was not run; the check may then not be created at start-up.
- `./gradlew javadoc`, the publish tasks and a build on JDK 17 were not run.

## 10. Open points

1. **Cafe24 webhooks are authenticated by a static key only.** The endpoint cannot do better. Whether the SDK
   should say more than the documentation and one pinned test is the owner's.
2. **404 for a platform that is not active** (not 401 or 403): it tells a caller which platforms an
   application uses. Chosen because the address does not exist for that application; one constant to change.
3. **No body size limit of the endpoint's own.** The body of an unauthenticated request is read whole before
   verification. A cap (for example 1 MB, configurable) is a few lines if wanted.
4. **A handler runs on the request thread.** No asynchronous dispatch and no de-duplication were built; the
   design leaves both to the application.
5. **Legacy `shopify.*` keys are ignored silently** (report `40`, question 5).
6. **The idle-mall refresh for Cafe24** stays with the application (section 7).
7. **`CommercePlatformCondition` is public** because the platform classes are in sub-packages and call its
   check. The design wants the starter's public API to be the properties and the bean types only; the class is
   not meant for applications.
