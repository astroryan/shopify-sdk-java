# 45 — Configuration reference of the Spring Boot starter

Written on 2026-12-09 by Task `ST`. It describes `commerce-sdk-spring-boot-starter` 2.0.0 as the code and its
tests are; the report of the Task is `46-starter.md`. **Nothing here was checked against a real store.**

## 1. What an application adds

The starter and one module per platform it uses. A platform whose module is missing does not exist for the
starter, whatever is configured.

```groovy
implementation 'io.github.astroryan:commerce-sdk-spring-boot-starter:2.0.0'
implementation 'io.github.astroryan:commerce-sdk-cafe24:2.0.0'      // and, or: -shopify, -shopline-global, -shopline-asia
```

Requirements: Spring Boot 3.4 or later (the SDK's mapper bean uses `@Bean(defaultCandidate = false)`, Spring
Framework 6.2); only 3.5.16 was run. The webhook endpoint needs a servlet application (Spring MVC).

## 2. When a platform is active

One rule for the four prefixes `commerce.shopify`, `commerce.shopline-global`, `commerce.shopline-asia` and
`commerce.cafe24` (`CommercePlatformCondition`):

| Situation | Result |
| - | - |
| The platform's module is not on the classpath | Not active, whatever is configured |
| `commerce.<key>.enabled=false` | Not active, also with complete properties |
| `commerce.<key>.enabled=true` | Active. A missing required key stops the start |
| `enabled` not set, one of the activating keys has a value | Active. A missing required key stops the start |
| `enabled` not set, none of the activating keys has a value | Not active. Other keys of the prefix (`scopes`, `redirect-uri` …) switch nothing on |

| Platform | Prefix | Required keys | Activating keys |
| - | - | - | - |
| Shopify | `commerce.shopify` | `client-id`, `client-secret` | the required ones |
| SHOPLINE global | `commerce.shopline-global` | `app-key`, `app-secret` | the required ones |
| SHOPLINE Asia | `commerce.shopline-asia` | `user-agent` | `user-agent`, `client-id`, `client-secret` |
| Cafe24 | `commerce.cafe24` | `client-id`, `client-secret` | the required ones |

- A key with an empty value counts as not set. The keys are read through Spring Boot's binder, so its other
  spellings are the same key (tested: `clientId`, `client_secret`; an environment variable such as
  `COMMERCE_SHOPIFY_CLIENT_ID` was not tested).
- A partial configuration fails at start-up with an `IllegalStateException` that names every missing key:
  `Cafe24 is switched on but not configured: set commerce.cafe24.client-secret, or set commerce.cafe24.enabled=false`.
- The check is skipped for a platform whose app bean (`ShopifyApp`, `ShoplineGlobalApp`, `Cafe24App`) or entry
  bean (`ShoplineAsia`) the application defines itself.
- An application without any `commerce.*` property gets no bean of the SDK and starts. So does one with all
  four modules on the classpath for their types only.

## 3. Common keys and beans

| Key | Type | Default | Meaning |
| - | - | - | - |
| `commerce.webhook.enabled` | boolean | `false` | Registers the webhook endpoint `POST /webhooks/{platform key}` for every active platform (section 6). Servlet applications only; without an active platform it registers nothing |
| `commerce.webhook.max-body-size` | data size | `5MB` | The longest body of a delivery the endpoint reads. A longer one is answered with 413 before it is in memory and before anything is verified, also when it comes in chunks without a length (since Task `X3`) |
| `commerce.http.max-response-size` | data size | `64MB` | The longest response body the SDK reads from a platform, counted after decompression; a longer one fails the call with kind `TRANSPORT`. For the runtime the starter makes, not for a `CommerceRuntime` bean of the application (since Task `X3`) |

The common beans exist when at least one platform is active. An application replaces one by defining a bean
of the same type:

| Bean (name) | Type | Replace it to |
| - | - | - |
| `commerceTokenStore` | `TokenStore` | Keep tokens in shared storage (section 7). Needed with more than one instance |
| `commerceRuntime` | `CommerceRuntime` | Build the runtime yourself. It is built on the `TokenStore` bean and every `CommerceListener` bean, and closed with the context |
| `commerceObjectMapper` | `ObjectMapper` | — It is the mapper of the runtime, not a default candidate: `@Autowired ObjectMapper` is still the application's. Inject it with `@Qualifier("commerceObjectMapper")` |
| `commerce` | `Commerce` | — It holds the `CommerceAdapter` bean of every active platform: `commerce.client(StoreRef.of(Platform.CAFE24, "acmemall"))` |

A `CommerceListener` bean of the application receives the calls, retries and token refreshes of all platforms.
The starter enables no scheduling, scans no packages and starts no thread of its own. The one thread of the SDK
in a Spring application is the cleanup thread of Shopify's `InMemorySessionStore`, which is stopped with the
context and is absent when the application defines a `SessionStore` bean.

## 4. The four prefixes

No store, shop or mall is ever a property: one app serves many stores, each call names its store with a
`StoreRef`, and the store's token is saved in the `TokenStore` by the platform's `auth()` flow. Every prefix
also has `enabled` (section 2).

### 4.1 Shopify: `commerce.shopify`

| Key | Type | Required | Meaning |
| - | - | - | - |
| `client-id` | text | yes | The client ID of the app (formerly "API key") |
| `client-secret` | text | yes | The client secret of the app; also verifies webhooks the app registered through the API |
| `scopes` | list | no | The access scopes asked for in the authorization code flow |
| `redirect-uri` | URI | no | Where Shopify sends the merchant back in the authorization code flow |
| `client-credentials` | boolean | no, `false` | The app and its stores belong to one organisation: tokens come from the client credentials grant |
| `webhook-secret` | text | no | Only for webhooks created by hand in the Shopify admin, which carry a secret of their own. It then replaces the client secret for verification |

```yaml
commerce:
  shopify:
    client-id: ${SHOPIFY_CLIENT_ID}
    client-secret: ${SHOPIFY_CLIENT_SECRET}
```

Beans: `ShopifyApp`, `Shopify`, `shopifyCommerceAdapter`, `ShopifyWebhookVerifier`, `JwtTokenValidator`,
`SessionStore` (`InMemorySessionStore` unless the application defines one), `SessionManager`. The API version is
no property: a release of the SDK speaks one version (2026-10).

### 4.2 SHOPLINE global: `commerce.shopline-global`

For stores at `*.myshopline.com`; the store ID is the handle.

| Key | Type | Required | Meaning |
| - | - | - | - |
| `app-key` | text | yes | The app key from the Partner Portal |
| `app-secret` | text | yes | The app secret: signs the token calls, verifies install requests, callbacks and webhooks |
| `scopes` | list | no | The access scopes, in the order of the authorization URL |
| `redirect-uri` | text | no | One of the app's callback URLs; needed to start authorizations |

```yaml
commerce:
  shopline-global:
    app-key: ${SHOPLINE_GLOBAL_APP_KEY}
    app-secret: ${SHOPLINE_GLOBAL_APP_SECRET}
```

Beans: `ShoplineGlobalApp`, `ShoplineGlobal`, `shoplineGlobalCommerceAdapter`.

### 4.3 SHOPLINE Asia: `commerce.shopline-asia`

For stores at `*.shoplineapp.com`; the store ID is the merchant ID.

| Key | Type | Required | Meaning |
| - | - | - | - |
| `user-agent` | text | yes | The value of the `User-Agent` header the platform requires: the handle of the caller |
| `client-id` | text | no | An app of the Developer Center |
| `client-secret` | text | no | The secret of that app; it also signs the webhooks |
| `scopes` | list | no | Resource names such as `products`, `orders` |
| `redirect-uri` | text | no | As entered in the app's API Keys page |
| `application-id` | text | no | The ID of the app in the Developer Center (not the client ID). Answers the webhook subscription handshake |
| `unsigned-webhook-merchant-id` | text | no | Only for an integration by staff token: the merchant whose webhooks arrive unsigned. **Such deliveries are accepted without any proof of origin** |
| `time-zone` | zone ID (`Asia/Taipei`) | no | The time zone of the stores, for the unified store information. The platform's API names none: without the key `StoreInfo.timeZone` is `null` |

An integration by staff token needs the first key alone; an app adds its credentials:

```yaml
commerce:
  shopline-asia:
    user-agent: my-handle
    # an app of the Developer Center:
    # client-id: ${SHOPLINE_ASIA_CLIENT_ID}
    # client-secret: ${SHOPLINE_ASIA_CLIENT_SECRET}
    # application-id: ${SHOPLINE_ASIA_APPLICATION_ID}
```

Beans: `ShoplineAsia`, `shoplineAsiaCommerceAdapter`. `client-id` or `client-secret` without `user-agent` is a
partial configuration and stops the start.

### 4.4 Cafe24: `commerce.cafe24`

The store ID is the mall ID.

| Key | Type | Required | Meaning |
| - | - | - | - |
| `client-id` | text | yes | The client ID of the app |
| `client-secret` | text | yes | The client secret of the app |
| `scopes` | list | no | The Admin scopes without the `mall.` prefix: `read_product`, `write_order` |
| `redirect-uri` | text | no | The callback URL registered for the app |
| `webhook-key` | text | no | The webhook verification key of the Developer Center. **Without it every webhook delivery is refused** |
| `front-api-key` | text | no | The Front API key; without it the Front API is called as unauthenticated |
| `orders-since` | time (`2019-03-01T00:00:00Z`) | no | A moment before which no mall of the app has an order. An order list without `createdAfter` stops there; without the key it counts back to 2003, one request per three months |

```yaml
commerce:
  cafe24:
    client-id: ${CAFE24_CLIENT_ID}
    client-secret: ${CAFE24_CLIENT_SECRET}
```

Beans: `Cafe24App`, `Cafe24`, `cafe24CommerceAdapter`, `Cafe24WebhookVerifier`.

Two things an application with Cafe24 must do itself:

- **Define a `TokenStore` bean** when it runs more than one instance, or must keep its malls over a restart
  (section 7). With the in-memory store the starter logs one warning at start-up.
- **Keep idle malls alive.** A Cafe24 refresh token dies after two weeks without use. The starter schedules
  nothing; an application that wants to prevent that calls `cafe24.tokens().refreshNow(store)` for its malls
  from its own scheduler.

## 5. Several platforms in one application

```yaml
commerce:
  webhook:
    enabled: true
  shopify:
    client-id: ${SHOPIFY_CLIENT_ID}
    client-secret: ${SHOPIFY_CLIENT_SECRET}
  cafe24:
    client-id: ${CAFE24_CLIENT_ID}
    client-secret: ${CAFE24_CLIENT_SECRET}
    webhook-key: ${CAFE24_WEBHOOK_KEY}
```

The platforms share one `CommerceRuntime` (connection pool, mapper, token store, listeners) and one `Commerce`.

## 6. The webhook endpoint

With `commerce.webhook.enabled=true` in a servlet application, the address to register at each platform is
`https://<host>/webhooks/<platform key>`: `shopify`, `shopline-global`, `shopline-asia`, `cafe24`.

| Answer | When |
| - | - |
| 200, empty | The platform's verifier accepted the delivery and every `WebhookHandler` bean returned |
| 200, `text/plain` | The verifier gave a reply body: SHOPLINE Asia's subscription handshake. No handler is called |
| 401 | The verifier refused the delivery. No handler saw it, nothing of it was read by the endpoint |
| 404 | The platform is not active in this application, or the name is no platform key. The body is not read |
| 413 | The body is longer than `commerce.webhook.max-body-size`. Nothing was verified and no handler saw it |
| 500 | A handler threw. The handlers after it are not called; the platform delivers again |

An application receives deliveries with beans of `io.github.astroryan.commerce.starter.webhook.WebhookHandler`:

```java
@Bean
WebhookHandler orders() {
    return webhook -> {
        if (webhook.unifiedTopic() == WebhookTopic.ORDER_CREATED) {
            queue.add(webhook.store(), webhook.deliveryId(), webhook.body());
        }
    };
}
```

Every handler gets every authenticated delivery of every platform, in bean order, on the request thread. The
platform waits for the answer and repeats a delivery it counts as failed, so a handler stores or queues the
delivery and returns; de-duplicate with `deliveryId()` (it may be null).

**How a delivery was authenticated** is `webhook.assurance()` (since Task `X3`): `SIGNED_BODY` (Shopify, both
SHOPLINE platforms), `SHARED_KEY` (Cafe24: the sender knew the key, the body is not protected) or `UNSIGNED`.
A handler for several platforms checks it before it acts. An `UNSIGNED` delivery (SHOPLINE Asia with
`unsigned-webhook-merchant-id`) is given only to a handler that overrides `acceptsUnsigned()` to return true:
anyone who knows the endpoint and the merchant ID can send one, so such a handler treats it as a hint and reads
the state from the API. The starter's own handler for installation tokens never acts on one. `webhook.body()`
is a copy with every call, and `json()` a new tree: one handler cannot change what the next one reads.

| Platform | What must be configured | What the verification proves |
| - | - | - |
| Shopify | Nothing more; `webhook-secret` for admin-made webhooks | The body is signed with the secret (`X-Shopify-Hmac-SHA256`) |
| SHOPLINE global | Nothing more | The body is signed with the app secret (`X-Shopline-Hmac-Sha256`, base64 or hex) |
| SHOPLINE Asia | `client-secret` (the signature), `application-id` (the handshake) | Timestamp and the canonical JSON of the body are signed (`?sign=` in the query string); a body with a key twice is refused, and `json()` is the signed representation. The handshake itself is unsigned. With `unsigned-webhook-merchant-id`, deliveries for that merchant prove nothing: assurance `UNSIGNED` |
| Cafe24 | `webhook-key` (a blank key stops the application) | **Only that the sender knows the key** (`X-API-Key`): assurance `SHARED_KEY`. Cafe24 signs nothing, so a changed body with the right key is accepted. Read the resource back through the API before acting on it |

- SHOPLINE Asia: the endpoint must be reachable and `application-id` set before `webhooks().subscribe(..)`,
  or the platform answers 422. The starter saves the app installation token of the topic
  `access_token/app_installation_token_create` into the `TokenStore`, and deletes it on `_revoke`, before the
  application's handlers run: for a signed delivery only, and the revocation deletes only the token it names.
  Since Task `X4` the two events are applied in the order of the time their signature covers, not of their
  arrival: an event older than the last one that was accepted is ignored, so a create that SHOPLINE delivers
  again after the revocation does not bring the token back. That needs the event mark of section 7
  (`TokenStore.updateAtomically`).
- Cafe24 has no subscribe API: the address is entered in the Developer Center.
- The endpoint reads at most `commerce.webhook.max-body-size` of a body (5 MB by default) and answers 413 to more.

## 7. The contract of a shared `TokenStore`

`InMemoryTokenStore` loses every token when the process ends, and its exclusive refresh holds within one
process only. With two instances both refresh a Cafe24 token that is about to expire; Cafe24 revokes the old
refresh token at the first refresh, the second is rejected, and the instance that lost keeps a pair that no
longer works: the merchant must authorize the app again. Shopify's expiring offline tokens and SHOPLINE
Asia's tokens also bring a new refresh token with every refresh (design `20`, section 3.2), so the same holds
for them. An application with more than one instance therefore defines one bean of
`io.github.astroryan.commerce.auth.TokenStore` over storage that all instances share:

| Method | Contract |
| - | - |
| `load(store)` | The stored token, or an empty `Mono` when the store has none |
| `save(store, token)` | Replaces the stored token. All five fields of `StoreToken` are kept: access token, its expiry, refresh token, its expiry, scopes. A null expiry means "does not expire" |
| `delete(store)` | Removes the token and keeps the event mark; a store without a token is no error |
| `deleteIfUnchanged(store, expected)` | Removes it only if the stored token still equals `expected`, as one atomic step (`DELETE … WHERE access_token = :expected`); answers whether it did. For a revocation that names a token (since Task `X3`) |
| `updateAtomically(store, update)` | Reads the token and the **event mark** of the store, calls `update` with them as a `CredentialState`, and writes what it returns, all as one atomic step; answers with the state it left. See "The event mark" below (since Task `X4`) |
| `refreshExclusively(store, seen, refresher)` | See below |

**The event mark** (since Task `X4`, report `63`). Besides the token, a store keeps two more values per store:
`lastEventAt` (a timestamp) and `revokedTokenDigest` (a SHA-256 in hexadecimal, never a token). Together with
the token they are a `CredentialState`. SHOPLINE Asia's installation tokens arrive by webhook, in any order and
more than once; the mark is how an old event is told from a new one. What a shared store must guarantee:

1. `updateAtomically` is atomic for the store: nothing else changes the store's token or mark between its read
   and its write. One transaction with `SELECT … FOR UPDATE` on the row, or a write that is conditional on the
   values read and starts again when it loses. `update` is a pure function and may be called more than once;
   only the result of the last call is written. A result without a token deletes the token.
2. **The mark outlives the token.** `delete`, `deleteIfUnchanged` and an `updateAtomically` whose result has no
   token remove the token and keep the mark; `save` and `refreshExclusively` do not touch the mark. In a table
   that means two nullable token columns beside the mark columns, or a second table; not `DELETE` of the row.
3. The mark is kept without a time limit. It is one timestamp and one digest per store and is replaced by the
   next accepted event. SHOPLINE does not say for how long it delivers an event again, so no age is known
   after which an old create can no longer arrive; without the mark such a create restores a revoked token.
   An application that must forget a merchant altogether deletes the row itself, knowing that.
4. `InMemoryTokenStore` keeps the mark in memory: after a restart an old event is accepted again.

A store that is used for Shopify, SHOPLINE global and Cafe24 only is never asked for a mark, but must implement
the method; reading the token, applying `update` and writing the token back in one transaction is enough.

`refreshExclusively` is the part that protects the grant:

1. Take a lock for this store **that every instance honours** (a row lock, an advisory lock, a distributed lock
   with a lease), keyed by `store.platform().key()` and `store.storeId()`.
2. Inside the lock read the stored token again. None stored: return an empty `Mono`. Not equal to `seen`:
   another caller has refreshed; return the stored one **without** calling `refresher`.
3. Otherwise call `refresher` with the stored token, exactly once. It makes the HTTP call to the platform, so
   the lock is held for the length of one request (seconds).
4. Save the result durably **before** the lock is released and before it is returned: once the platform has
   answered, the old refresh token is dead, and a result that is lost is a lost grant. Save it **only in place
   of the token `refresher` was called with** (since Task `X3`): when that token was deleted or replaced while
   the platform answered (an uninstall, a new authorization from an instance that does not take this lock for
   `save` and `delete`), drop the result and return what is stored now. A lock that `save` and `delete` also
   take gives the same. When the save itself fails, fail with its error: `AccessTokenProvider` reports that as
   kind `TOKEN_NOT_SAVED`, and listeners hear `NOT_SAVED` instead of `REFRESHED`. Since Task `X4` the message of
   that error does not repeat the store's own message (a database error can quote the row, which is the new
   token pair); the store's exception is its cause. A store that lets several callers share one run gives all
   of them the same result or the same error; within one `AccessTokenProvider` the callers that saw the same
   token already share one operation, one notification and one outcome.
5. When `refresher` fails, leave the stored token as it is and pass the failure on.

Also: the methods return `Mono`; run blocking storage calls on a scheduler for blocking work, not on the
caller's thread. Encrypt the tokens at rest. The key of a row is the pair (platform key, store ID); the same
store ID may exist on two platforms.

A sketch over JDBC, to show the shape. It was not compiled or run:

```java
@Bean
TokenStore tokenStore(TransactionTemplate tx, StoreTokenDao dao) {   // dao: the application's own table access
    return new TokenStore() {
        public Mono<StoreToken> load(StoreRef store) { return blocking(() -> dao.find(store)); }
        public Mono<Void> save(StoreRef store, StoreToken token) { return blocking(() -> { dao.upsert(store, token); return null; }); }
        public Mono<Void> delete(StoreRef store) { return blocking(() -> { dao.delete(store); return null; }); }
        public Mono<Boolean> deleteIfUnchanged(StoreRef store, StoreToken expected) {   // DELETE ... WHERE access_token = ?
            return blocking(() -> dao.deleteWhereAccessToken(store, expected.accessToken()) == 1);   // sets the token columns to NULL
        }
        public Mono<CredentialState> updateAtomically(StoreRef store, UnaryOperator<CredentialState> update) {
            return blocking(() -> tx.execute(status -> {
                CredentialState before = dao.findStateForUpdate(store);  // token, last_event_at, revoked_token_digest; EMPTY for no row
                CredentialState after = update.apply(before);
                if (!after.equals(before)) {
                    dao.upsertState(store, after);                       // token columns NULL when after.token() is null; the mark stays
                }
                return after;
            }));
        }

        public Mono<StoreToken> refreshExclusively(StoreRef store, StoreToken seen, Function<StoreToken, Mono<StoreToken>> refresher) {
            return blocking(() -> tx.execute(status -> {
                StoreToken stored = dao.findForUpdate(store);            // SELECT ... FOR UPDATE: the lock of step 1
                if (stored == null || !stored.equals(seen)) {
                    return stored;                                       // step 2
                }
                StoreToken fresh = refresher.apply(stored).block();      // step 3; a failure rolls back: step 5
                dao.upsert(store, fresh);                                // step 4, committed with the lock's release
                return fresh;
            }));
        }

        private <T> Mono<T> blocking(Callable<T> work) {
            return Mono.fromCallable(work).subscribeOn(Schedulers.boundedElastic());   // a null result is an empty Mono
        }
    };
}
```

## 8. Keys of the 1.x starter

The `shopify.*` keys of `shopify-spring-sdk` 1.x are gone. An application that still sets only them starts
without any bean of the SDK. Since Task `X2` the starter says so once at start-up, at `WARN`, from
`LegacyShopifyPropertiesHint` (an application listener of `META-INF/spring.factories`, not a bean): the message
names every property under `shopify.` that a property source of the application holds, never a value, and the
two new keys of the credentials. Environment variables such as `SHOPIFY_API_KEY` are not looked at, because
Shopify's own tools set variables of that form.

| 1.x key | 2.0 |
| - | - |
| `shopify.enabled` | `commerce.shopify.enabled` |
| `shopify.api-key` | `commerce.shopify.client-id` |
| `shopify.api-secret-key` | `commerce.shopify.client-secret` |
| `shopify.scopes` | `commerce.shopify.scopes` |
| `shopify.webhook-secret` | `commerce.shopify.webhook-secret` |
| `shopify.webhook.enabled` (and `commerce.shopify.webhook.enabled` of the builds before this Task) | `commerce.webhook.enabled`. The controller is now registered by the auto-configuration; it need not be imported or scanned |
| `shopify.admin-api-access-token` | No key. A store's token is saved in the `TokenStore`: `runtime.tokenStore().save(store, StoreToken.nonExpiring(token))` |
| `shopify.api-version` | No key. The version is fixed per release |
| `shopify.host-name`, `shopify.host-scheme`, `shopify.is-embedded-app`, `shopify.is-custom-store-app`, `shopify.user-agent-prefix`, `shopify.logging.*`, `shopify.is-testing` | No counterpart |

New in 2.0: `commerce.shopify.redirect-uri`, `commerce.shopify.client-credentials`.
