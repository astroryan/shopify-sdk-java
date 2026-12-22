# commerce-sdk 사용 가이드

대상: commerce-sdk 를 자기 서비스에 붙이는 내부 개발자. 기준 버전: `2.0.0-SNAPSHOT` (2026-12-10 배포).

commerce-sdk 는 Shopify, SHOPLINE global(`*.myshopline.com`), SHOPLINE Asia(`*.shoplineapp.com`), Cafe24 를 하나의 Java API 로 호출하는 SDK 입니다.

## 1. 먼저 알아둘 것

**이 버전은 실제 스토어에서 검증되지 않았습니다.** 모든 테스트는 mock 서버, 플랫폼 문서로 만든 픽스처, 저장된 스키마를 상대로 돌았습니다. 실제 스토어로 나간 요청은 아직 한 건도 없습니다.

- 인증과 서명, 웹훅 서명, 토큰 갱신, 속도 제한 헤더, 필드와 상태 매핑이 실제 플랫폼 동작과 다를 수 있습니다.
- 개발 스토어나 테스트 몰에서 먼저 흐름을 확인하세요. 쓰기 호출을 운영 스토어에 먼저 보내지 마세요.
- 어긋나는 동작을 발견하면 플랫폼, 호출한 메서드, `requestId()`, 기대한 결과와 실제 결과를 적어 SDK 담당자에게 알려 주세요.
- 스냅샷은 다시 배포되면 내용이 바뀝니다. 정식 `2.0.0` 은 실제 스토어 검증 뒤에 나옵니다.

## 2. 요구 사항

- Java 17 이상
- Spring Boot 3.4 이상 (스타터를 쓸 때만. 웹훅 엔드포인트는 Spring MVC 필요)
- API 는 Reactor 기반입니다. 메서드는 `Mono` 나 `Flux` 를 돌려주고, 블로킹 코드에서는 `.block()` 을 호출합니다.

## 3. 설치

그룹은 `io.github.astroryan` 이고 여섯 아티팩트가 같은 버전을 씁니다.

| 아티팩트 | 넣는 경우 |
| - | - |
| `commerce-sdk-shopify` | Shopify 를 호출할 때 |
| `commerce-sdk-shopline-global` | SHOPLINE global 을 호출할 때 |
| `commerce-sdk-shopline-asia` | SHOPLINE Asia 를 호출할 때 |
| `commerce-sdk-cafe24` | Cafe24 를 호출할 때 |
| `commerce-sdk-spring-boot-starter` | Spring Boot 애플리케이션일 때 |
| `commerce-sdk-core` | 직접 넣지 않습니다. 위 아티팩트가 끌어옵니다 |

쓰는 플랫폼의 모듈을 하나씩 넣고, Spring Boot 면 스타터를 추가합니다. 스타터는 플랫폼 모듈을 끌어오지 않습니다.

Gradle:

```groovy
repositories {
    mavenCentral()
    maven {
        url 'https://central.sonatype.com/repository/maven-snapshots/'
        mavenContent { snapshotsOnly() }
    }
}

dependencies {
    implementation 'io.github.astroryan:commerce-sdk-shopify:2.0.0-SNAPSHOT'
    implementation 'io.github.astroryan:commerce-sdk-cafe24:2.0.0-SNAPSHOT'
    // Spring Boot 일 때만
    implementation(
        'io.github.astroryan:commerce-sdk-spring-boot-starter:2.0.0-SNAPSHOT')
}
```

Maven:

```xml
<repositories>
    <repository>
        <id>central-snapshots</id>
        <url>https://central.sonatype.com/repository/maven-snapshots/</url>
        <releases><enabled>false</enabled></releases>
        <snapshots><enabled>true</enabled></snapshots>
    </repository>
</repositories>

<dependency>
    <groupId>io.github.astroryan</groupId>
    <artifactId>commerce-sdk-shopify</artifactId>
    <version>2.0.0-SNAPSHOT</version>
</dependency>
```

Gradle 은 스냅샷을 기본 24시간 캐시합니다. 새 스냅샷을 바로 받으려면 `--refresh-dependencies` 를 붙입니다. 정식 릴리스가 나오면 스냅샷 저장소 설정을 지우고 버전을 `2.0.0` 으로 바꾸면 됩니다.

## 4. 기본 개념

- **`CommerceRuntime`**: 애플리케이션에 하나. HTTP 클라이언트, JSON 매퍼, 토큰 저장소를 가집니다.
- **플랫폼 진입 객체**: `Shopify`, `ShoplineGlobal`, `ShoplineAsia`, `Cafe24`. 앱 자격 증명으로 만들고, 인증(`auth()`), 웹훅 검증(`webhookVerifier()`), 네이티브 클라이언트를 제공합니다.
- **`Commerce` 와 `CommerceClient`**: 통합 API. 상품, 옵션(variant), 재고, 주문, 배송, 고객, 웹훅 구독, 스토어 정보를 모든 플랫폼에서 같은 모델과 메서드로 다룹니다.
- **`StoreRef`**: 호출 대상 스토어. 스토어는 설정에 넣지 않고 호출할 때마다 `StoreRef` 로 지정합니다. 앱 하나가 여러 스토어를 처리합니다.

| 플랫폼 | `StoreRef` 의 스토어 ID | 예 |
| - | - | - |
| Shopify | 샵 도메인 | `StoreRef.of(Platform.SHOPIFY, "acme.myshopify.com")` |
| SHOPLINE global | 핸들 | `StoreRef.of(Platform.SHOPLINE_GLOBAL, "acme")` |
| SHOPLINE Asia | 머천트 ID | `StoreRef.of(Platform.SHOPLINE_ASIA, "5d3594c276e7ec003b7021bf")` |
| Cafe24 | 몰 ID | `StoreRef.of(Platform.CAFE24, "acmemall")` |

통합 API 의 공통 규칙:

- 단건 `get` 은 대상이 없으면 빈 값으로 끝납니다. 식별자는 플랫폼의 것을 그대로 씁니다.
- 다른 플랫폼의 확장 객체는 무시됩니다. 그래서 같은 요청을 어느 플랫폼에나 보낼 수 있습니다. 플랫폼이 요구하는 확장 필드가 빠지면 요청을 보내기 전에 실패합니다.
- 요청이 명시하지 않으면 돈을 움직이거나 고객에게 연락하지 않습니다. `refund` 와 `notifyCustomer` 는 지정하지 않으면 "아니오" 입니다.
- 플랫폼에 없는 기능은 `UnsupportedCapabilityException` 으로 실패하고 아무것도 보내지 않습니다.

## 5. Spring Boot 로 시작하기

스타터와 플랫폼 모듈을 넣고 자격 증명을 설정합니다. 모듈이 클래스패스에 있고 자격 증명이 설정된 플랫폼만 활성화됩니다. 자격 증명은 환경 변수로 넣고 저장소에 커밋하지 마세요.

```yaml
commerce:
  webhook:
    # POST /webhooks/{shopify|shopline-global|shopline-asia|cafe24}
    enabled: true
  shopify:
    client-id: ${SHOPIFY_CLIENT_ID}
    client-secret: ${SHOPIFY_CLIENT_SECRET}
    scopes: read_products,write_products,read_orders
    redirect-uri: https://app.example/shopify/callback
  shopline-global:
    app-key: ${SHOPLINE_GLOBAL_APP_KEY}
    app-secret: ${SHOPLINE_GLOBAL_APP_SECRET}
  shopline-asia:
    user-agent: my-handle
    client-id: ${SHOPLINE_ASIA_CLIENT_ID}
    client-secret: ${SHOPLINE_ASIA_CLIENT_SECRET}
    application-id: ${SHOPLINE_ASIA_APPLICATION_ID}
  cafe24:
    client-id: ${CAFE24_CLIENT_ID}
    client-secret: ${CAFE24_CLIENT_SECRET}
    webhook-key: ${CAFE24_WEBHOOK_KEY}
```

스타터가 `CommerceRuntime`, 활성 플랫폼의 진입 객체, 전체를 묶은 `Commerce` 를 빈으로 제공합니다.

```java
@Service
class OrderSync {

    // 활성 플랫폼 전체에 대한 통합 API
    private final Commerce commerce;
    // 플랫폼 진입 객체: 네이티브 클라이언트, auth(), webhookVerifier()
    private final Shopify shopify;

    OrderSync(Commerce commerce, Shopify shopify) {
        this.commerce = commerce;
        this.shopify = shopify;
    }

    Flux<Order> ordersSince(StoreRef store, Instant since) {
        return commerce.client(store).orders()
                .listAll(OrderQuery.builder().createdAfter(since).build());
    }

    URI install(String shopDomain, String state) {
        StoreRef store = StoreRef.of(Platform.SHOPIFY, shopDomain);
        return shopify.auth().authorizationUrl(store, state);
    }

    Mono<StoreToken> callback(String shopDomain, Map<String, String> query,
                              String state) {
        StoreRef store = StoreRef.of(Platform.SHOPIFY, shopDomain);
        return shopify.auth().complete(store, query, state);
    }
}
```

주요 설정 키 (모두 `commerce` 아래):

| 키 | 의미 |
| - | - |
| `commerce.shopify.client-id`, `client-secret` | Shopify 필수. 그 밖에 `scopes`, `redirect-uri`, `client-credentials`, `webhook-secret` |
| `commerce.shopline-global.app-key`, `app-secret` | SHOPLINE global 필수. 그 밖에 `scopes`, `redirect-uri` |
| `commerce.shopline-asia.user-agent` | SHOPLINE Asia 필수. 앱이면 `client-id`, `client-secret`, `application-id` 추가. 그 밖에 `scopes`, `redirect-uri`, `time-zone`, `unsigned-webhook-merchant-id` |
| `commerce.cafe24.client-id`, `client-secret` | Cafe24 필수. 그 밖에 `scopes`, `redirect-uri`, `webhook-key`, `front-api-key`, `orders-since` |
| `commerce.<platform>.enabled` | `false` 면 그 플랫폼을 끕니다. `true` 면 필수 키가 없을 때 기동이 멈춥니다 |
| `commerce.webhook.enabled` | `true` 면 웹훅 엔드포인트를 등록합니다. 기본 `false` |
| `commerce.webhook.max-body-size` | 읽는 웹훅 본문의 최대 크기. 기본 `5MB` |
| `commerce.http.max-response-size` | 플랫폼 응답 본문의 최대 크기. 기본 `64MB` |

필수 키 둘 중 하나만 설정하면 기동 시 빠진 키 이름과 함께 멈춥니다. 전체 키 목록은 저장소의 `spring-boot-starter/README.md` 에 있습니다.

## 6. Spring 없이 시작하기

```java
CommerceRuntime runtime = CommerceRuntime.builder()
        .tokenStore(new InMemoryTokenStore())      // 개발용. 9절 참고
        .build();

Shopify shopify = Shopify.create(ShopifyApp.builder()
        .clientId(System.getenv("SHOPIFY_CLIENT_ID"))
        .clientSecret(System.getenv("SHOPIFY_CLIENT_SECRET"))
        .build(), runtime);
Cafe24 cafe24 = Cafe24.create(Cafe24App.builder()
        .clientId(System.getenv("CAFE24_CLIENT_ID"))
        .clientSecret(System.getenv("CAFE24_CLIENT_SECRET"))
        .build(), runtime);

Commerce commerce = Commerce.of(shopify.adapter(), cafe24.adapter());
CommerceClient client = commerce.client(StoreRef.of(Platform.CAFE24, "acmemall"));
```

`CommerceClient` 로 짠 코드는 플랫폼을 모릅니다.

```java
Flux<Order> ordersSince(CommerceClient client, Instant since) {
    OrderQuery query = OrderQuery.builder().createdAfter(since).pageSize(50).build();
    return client.orders().listAll(query);
}

Mono<Page<Order>> nextPage(CommerceClient client, OrderQuery query,
                           Page<Order> page) {
    return client.orders().list(query.withCursor(page.nextCursor()));
}
```

## 7. 호출 방식 세 가지

### 통합 호출

```java
Mono<Order> order(CommerceClient client, String orderId) {
    return client.orders().get(orderId);          // 없으면 빈 값
}

Mono<Page<Product>> products(CommerceClient client) {
    return client.products().list(ProductQuery.builder().pageSize(50).build());
}
```

### 플랫폼 확장 필드

플랫폼에만 있는 값은 타입이 있는 확장 객체로 넘깁니다.

```java
// Shopify: 상품 유형, SEO 제목
client.products().create(CreateProduct.builder()
        .title("Linen shirt")
        .variant(CreateVariant.builder()
                .sku("LS-01").price(Money.of("39.00", "USD")).build())
        .extension(ShopifyProduct.builder()
                .productType("Shirts").seoTitle("Washed linen shirt").build())
        .build());

// Cafe24: 공급가는 필수. 이 확장이 없으면 요청 전에 실패합니다
client.products().create(CreateProduct.builder()
        .title("Linen shirt")
        .variant(CreateVariant.builder()
                .sku("LS-01").price(Money.of("39000", "KRW")).build())
        .extension(Cafe24Product.builder()
                .supplyPrice(new BigDecimal("21000")).taxType("A").build())
        .scope(new Cafe24Shop(2))            // 선택: 멀티샵 몰의 다른 샵
        .build());

// 응답에서 확장 읽기
String productType = product.extension(ShopifyProduct.class)
        .map(ShopifyProduct::productType).orElse(null);
```

확장 객체는 플랫폼별로 `ShopifyProduct`, `ShoplineGlobalProduct`, `ShoplineAsiaCustomer`, `Cafe24Product`, `Cafe24Fulfillment` 등이 있습니다.

### 네이티브 호출

통합 API 에 없는 기능은 플랫폼의 전체 API 를 생성한 네이티브 클라이언트로 호출합니다.

| 플랫폼 | REST | GraphQL |
| - | - | - |
| Shopify | `shopify.rest(store)` (타입 없는 클라이언트) | `shopify.admin(store)`, `shopify.storefront(store, access)` (2026-10, 생성됨) |
| SHOPLINE global | `shoplineGlobal.admin(store)` (v20260901, 446개 오퍼레이션) | `shoplineGlobal.storefront(store, token)` (생성됨), `shoplineGlobal.adminGraphQl(store)` (원문 쿼리) |
| SHOPLINE Asia | `shoplineAsia.openApi(store)` | 없음 |
| Cafe24 | `cafe24.admin(store)` (2026-09-01, 533개 오퍼레이션) | 없음 |

```java
// Shopify Admin GraphQL: 선택 필드까지 타입이 있습니다
Mono<Shop> shop = shopify.admin(store)
        .execute(AdminQueries.shop().select(s -> s.name().currencyCode()));

// Shopify REST Admin: API 버전 뒤의 경로와 JSON
Mono<JsonNode> order = shopify.rest(store)
        .get("/orders/450789469.json", JsonNode.class);

// SHOPLINE global Admin REST
Mono<GetProductsResponse> products = shoplineGlobal.admin(store).product()
        .getProducts(GetProductsRequest.builder()
                .status("active").limit("50").build());

// SHOPLINE global Admin GraphQL: 스키마가 공개되지 않아 원문 쿼리로 호출
Mono<JsonNode> raw = shoplineGlobal.adminGraphQl(store)
        .raw("query { shop { id name } }", Map.of());

// SHOPLINE Asia Open API
Mono<GetOrdersResponse> asiaOrders = shoplineAsia.openApi(store).orders()
        .getOrders(GetOrdersRequest.builder().perPage(50).build());

// Cafe24 Admin API
Mono<GetOrdersResponse> cafe24Orders = cafe24.admin(store).orderOrders()
        .getOrders(GetOrdersRequest.builder()
                .startDate("2026-12-01").endDate("2026-12-09")
                .embed("items,receivers").limit(100).build());
```

## 8. 플랫폼별 인증

인증이 끝나면 SDK 가 토큰을 토큰 저장소에 저장하고, 만료되는 토큰은 스스로 갱신합니다. `state` 는 머천트의 세션에 보관했다가 콜백에서 그대로 넘깁니다.

### Shopify

```java
Shopify shopify = Shopify.create(ShopifyApp.builder()
        .clientId(System.getenv("SHOPIFY_CLIENT_ID"))
        .clientSecret(System.getenv("SHOPIFY_CLIENT_SECRET"))
        .scopes("read_products", "write_products", "read_orders")
        .redirectUri(URI.create("https://app.example/shopify/callback"))
        .build(), runtime);

// 1단계: 머천트를 이 주소로 보냅니다
URI installUrl = shopify.auth().authorizationUrl(store, state);
// 2단계: 콜백 검증, 코드 교환, 저장
Mono<StoreToken> token = shopify.auth().complete(store, queryParameters, state);

// 커스텀 앱: 관리자 화면에서 만든 토큰을 직접 저장
runtime.tokenStore().save(store, StoreToken.nonExpiring(adminApiAccessToken));
```

임베디드 앱용 토큰 교환(`exchangeSessionToken`)과 client credentials 방식도 `shopify.auth()` 에 있습니다.

### SHOPLINE global

```java
ShoplineGlobal shoplineGlobal = ShoplineGlobal.create(ShoplineGlobalApp.builder()
        .appKey(System.getenv("SHOPLINE_GLOBAL_APP_KEY"))
        .appSecret(System.getenv("SHOPLINE_GLOBAL_APP_SECRET"))
        .scopes("read_products", "write_products", "read_orders")
        .redirectUri("https://app.example/shopline/callback")
        .build(), runtime);

// 1단계: 앱 URL 요청 검증
StoreRef store = shoplineGlobal.auth().verifyInstallRequest(queryParameters);
URI installUrl = shoplineGlobal.auth().authorizationUrl(store, state);
// 2단계
Mono<StoreToken> token =
        shoplineGlobal.auth().complete(store, queryParameters, state);
```

### SHOPLINE Asia

```java
ShoplineAsia shoplineAsia = ShoplineAsia.create(ShoplineAsiaApp
        .builder("my-handle")                // 플랫폼이 요구하는 User-Agent
        .clientId(System.getenv("SHOPLINE_ASIA_CLIENT_ID"))
        .clientSecret(System.getenv("SHOPLINE_ASIA_CLIENT_SECRET"))
        .applicationId(System.getenv("SHOPLINE_ASIA_APPLICATION_ID"))
        .scopes("products", "orders", "customers")
        .redirectUri("https://app.example/shopline-asia/callback")
        .build(), runtime);

// 1단계
URI installUrl = shoplineAsia.auth().authorizationUrl(state);
// 2단계: 응답이 머천트를 알려 줍니다
Mono<StoreRef> installed = shoplineAsia.auth().complete(queryParameters, state);

// 앱 대신: 머천트가 관리자 화면에서 만든 액세스 토큰
StoreRef store = StoreRef.of(Platform.SHOPLINE_ASIA, "5d3594c276e7ec003b7021bf");
runtime.tokenStore().save(store, StoreToken.nonExpiring(accessToken));
```

이 플랫폼만 빌더가 User-Agent 를 인자로 받습니다. 스태프 토큰으로 연동할 때는 앱 값 세 개가 필요 없습니다.

### Cafe24

```java
Cafe24 cafe24 = Cafe24.create(Cafe24App.builder()
        .clientId(System.getenv("CAFE24_CLIENT_ID"))
        .clientSecret(System.getenv("CAFE24_CLIENT_SECRET"))
        // 스코프는 "mall." 접두사 없이 적습니다
        .scopes("read_product", "write_product", "read_order")
        .redirectUri("https://app.example/cafe24/callback")
        // 없으면 모든 웹훅을 거부합니다
        .webhookKey(System.getenv("CAFE24_WEBHOOK_KEY"))
        .build(), runtime);

// 1단계: 몰 관리자에서 앱 실행 요청 검증
StoreRef store = cafe24.auth().verifyAppLaunch(queryParameters);
URI installUrl = cafe24.auth().authorizationUrl(store, state);
// 2단계
Mono<StoreToken> token = cafe24.auth().complete(store, queryParameters, state);
```

Cafe24 액세스 토큰은 2시간 유효하고, 리프레시 토큰은 갱신할 때마다 교체됩니다. 리프레시 토큰은 2주간 쓰지 않으면 죽습니다. 오래 호출이 없는 몰을 유지해야 하면 자체 스케줄러에서 `cafe24.tokens().refreshNow(store)` 를 호출하세요.

## 9. 토큰 저장소

**기본값인 `InMemoryTokenStore` 는 운영용이 아닙니다.** 프로세스가 끝나면 토큰이 모두 사라져 모든 머천트가 다시 인증해야 합니다. 인스턴스가 둘 이상이면 두 인스턴스가 같은 토큰을 갱신하고, 플랫폼이 진 쪽의 토큰을 폐기해 머천트가 다시 인증해야 합니다.

운영에서는 모든 인스턴스가 공유하는 저장소 위에 `TokenStore` 를 구현합니다.

```java
// Spring 없이
CommerceRuntime runtime = CommerceRuntime.builder()
        .tokenStore(sharedStore)
        .build();

// Spring Boot: 빈으로 등록하면 스타터의 인메모리 저장소를 대체합니다
@Bean
TokenStore tokenStore(MyJdbcTokenStore store) {
    return store;
}
```

구현 계약 요약:

- `load`, `save`, `delete` 는 (플랫폼 키, 스토어 ID) 쌍으로 동작합니다. `StoreToken` 의 다섯 필드를 모두 보관하고, 토큰은 암호화해 저장하세요.
- `refreshExclusively(store, seen, refresher)` 가 권한을 지킵니다. 모든 인스턴스가 지키는 락을 잡고, 토큰을 다시 읽고, 호출자가 본 토큰과 같을 때만 `refresher` 를 부르고, 락을 풀기 전에 결과를 영속 저장합니다. 플랫폼이 응답한 뒤에는 옛 리프레시 토큰이 죽으므로, 결과를 잃으면 권한을 잃습니다.
- `deleteIfUnchanged` 와 `updateAtomically` 는 스토어 단위로 원자적이어야 합니다.

전체 계약과 JDBC 구현 스케치는 `TokenStore` 의 Javadoc 과 `spring-boot-starter/README.md` 7절에 있습니다.

## 10. 웹훅

### Spring Boot

`commerce.webhook.enabled=true` 로 켜고, 각 플랫폼에 `https://<host>/webhooks/<플랫폼 키>` 를 등록합니다. 플랫폼 키는 `shopify`, `shopline-global`, `shopline-asia`, `cafe24` 입니다. 엔드포인트가 모든 요청을 검증하고, 실패하면 401 로 답하고, 검증된 것만 `WebhookHandler` 빈에 넘깁니다.

```java
@Bean
WebhookHandler orders(DeliveryQueue queue) {
    return webhook -> {
        if (webhook.unifiedTopic() == WebhookTopic.ORDER_CREATED
                && webhook.assurance() == WebhookAssurance.SIGNED_BODY) {
            queue.add(webhook.store(), webhook.deliveryId(), webhook.body());
        }
    };
}
```

- 핸들러는 요청 스레드에서 실행됩니다. 저장하거나 큐에 넣고 바로 반환하세요. 핸들러가 예외를 던지면 플랫폼이 다시 보냅니다.
- 중복 제거는 `deliveryId()` 로 합니다.

### Spring 없이

```java
int receive(Shopify shopify, byte[] body,
            Map<String, List<String>> headers, Map<String, String> query) {
    VerifiedWebhook webhook;
    try {
        // 받은 바이트 그대로 넘깁니다
        webhook = shopify.webhookVerifier()
                .verify(new WebhookRequest(body, headers, query));
    } catch (WebhookVerificationException e) {
        return 401;
    }
    if (webhook.unifiedTopic() == WebhookTopic.ORDER_CREATED) {
        enqueue(webhook.store(), webhook.deliveryId(), webhook.json());
    }
    return 200;
}
```

본문은 받은 바이트 그대로 넘겨야 합니다. 파싱했다가 다시 직렬화하면 서명이 맞지 않습니다.

### 검증 수준 (`assurance()`)

| 값 | 플랫폼 | 의미 |
| - | - | - |
| `SIGNED_BODY` | Shopify, SHOPLINE global, SHOPLINE Asia | 본문이 서명으로 보호됩니다 |
| `SHARED_KEY` | Cafe24 | 보낸 쪽이 앱의 웹훅 키를 안다는 것만 증명됩니다. 본문은 보호되지 않습니다 |
| `UNSIGNED` | 서명 없는 전달 | 아무것도 증명되지 않습니다 |

플랫폼별 주의:

- **Cafe24**: 본문을 믿지 말고 힌트로만 쓰세요. 처리하기 전에 API 로 해당 리소스를 다시 읽습니다. 웹훅 구독 API 가 없어 이벤트와 주소는 개발자 센터에서 설정합니다.
- **SHOPLINE Asia**: 구독 핸드셰이크가 있습니다. `webhook.replyBody()` 가 있으면 그 바이트를 `text/plain` 으로 답해야 합니다. 스타터의 엔드포인트는 이를 알아서 처리합니다.

## 11. 플랫폼별 지원 범위

통합 API 는 29개 오퍼레이션입니다. `yes` 는 지원, `limited` 는 제약이 있는 지원, `needs …` 는 해당 확장이 있어야 지원, `no` 는 요청 전에 `UnsupportedCapabilityException` 으로 실패합니다.

| 기능 | Shopify | SHOPLINE global | SHOPLINE Asia | Cafe24 |
| - | - | - | - | - |
| `PRODUCT_GET` | limited | yes | yes | yes |
| `PRODUCT_LIST` | limited | yes | yes | yes |
| `PRODUCT_CREATE` | limited | limited | limited | needs `Cafe24Product` |
| `PRODUCT_UPDATE` | yes | yes | yes | yes |
| `PRODUCT_DELETE` | yes | yes | yes | yes |
| `VARIANT_LIST` | yes | limited | limited | yes |
| `VARIANT_GET` | yes | limited | limited | yes |
| `VARIANT_CREATE` | limited | yes | limited | no |
| `VARIANT_UPDATE` | limited | yes | limited | yes |
| `VARIANT_DELETE` | yes | yes | yes | yes |
| `INVENTORY_GET` | limited | yes | limited | limited |
| `INVENTORY_SET` | limited | limited | limited | limited |
| `INVENTORY_ADJUST` | limited | limited | limited | limited |
| `LOCATION_LIST` | yes | yes | yes | no |
| `ORDER_GET` | limited | limited | yes | yes |
| `ORDER_LIST` | limited | limited | yes | limited |
| `ORDER_CANCEL` | limited | limited | limited | limited |
| `FULFILLMENT_LIST` | limited | yes | limited | yes |
| `FULFILLMENT_CREATE` | limited | limited | limited | needs `Cafe24Fulfillment` |
| `FULFILLMENT_UPDATE_TRACKING` | yes | limited | limited | needs `Cafe24Fulfillment` |
| `CUSTOMER_GET` | yes | yes | yes | limited |
| `CUSTOMER_LIST` | limited | yes | yes | limited |
| `CUSTOMER_CREATE` | limited | limited | limited | no |
| `CUSTOMER_UPDATE` | limited | limited | limited | no |
| `CUSTOMER_DELETE` | yes | yes | yes | yes |
| `WEBHOOK_LIST` | yes | yes | limited | no |
| `WEBHOOK_SUBSCRIBE` | yes | yes | limited | no |
| `WEBHOOK_UNSUBSCRIBE` | yes | yes | yes | no |
| `STORE_GET` | yes | yes | limited | yes |

한 코드로 여러 플랫폼을 처리할 때 가장 자주 걸리는 제약:

- **가격은 스토어 통화로만** 씁니다. 다른 통화는 쓰기 전에 거부됩니다.
- **옵션이 여러 개인 상품**: SHOPLINE Asia 와 Cafe24 는 옵션 하나짜리 상품만 생성합니다.
- **재고**: Shopify 와 SHOPLINE global 은 `locationId` 가 필요합니다. SHOPLINE Asia 와 Cafe24 는 옵션당 재고가 하나이고 `locationId` 를 거부합니다.
- **주문 목록**: Shopify 는 `read_all_orders` 스코프가 없으면 최근 60일만 보여 줍니다. Cafe24 는 상태나 수정 시각으로 거를 수 없고 날짜 구간을 나눠 조회합니다. SHOPLINE global 은 종료된 주문을 거를 수 없습니다.
- **배송**: SHOPLINE Asia 는 주문 전체만 출고합니다. Cafe24 는 배송사 코드가 필요합니다.
- 플랫폼이 서버에서 적용할 수 없는 필터는 그 필터 이름과 함께 미지원으로 실패합니다. SDK 는 클라이언트에서 거르지 않고, 필터를 무시하지도 않습니다.

플랫폼으로 분기하지 말고 실행 시점에 물어보세요.

```java
if (client.capabilities().supports(Capability.WEBHOOK_SUBSCRIBE)) {
    URI address = URI.create("https://app.example/webhooks/shopify");
    client.webhooks().subscribe(WebhookTopic.ORDER_CREATED, address).block();
}
CapabilitySupport create =
        client.capabilities().describe(Capability.PRODUCT_CREATE);
create.note();                 // 제약을 설명하는 문장. 제약이 없으면 null
create.requiredExtension();    // Cafe24: Optional[Cafe24Product.class]
```

## 12. 오류와 재시도

호출 실패는 모두 `CommerceException` 입니다. `kind()` 는 모든 플랫폼에서 같고, 플랫폼의 세부 정보는 `httpStatus()`, `platformCode()`, `requestId()`, `fieldErrors()` 로 읽습니다.

| 종류 | 의미 | 할 일 |
| - | - | - |
| `VALIDATION` | 요청이 틀렸거나 플랫폼이 받지 못하는 값입니다. `fieldErrors()` 가 필드를 알려 줍니다 | 요청을 고칩니다 |
| `UNSUPPORTED` | 플랫폼에 기능이 없거나 필터를 적용할 수 없습니다. 아무것도 보내지 않았습니다 | 네이티브 클라이언트나 다른 오퍼레이션을 씁니다 |
| `NOT_FOUND`, `CONFLICT`, `PERMISSION` | 이름 그대로입니다. `PERMISSION` 은 대개 스코프 누락입니다 | |
| `AUTHENTICATION` | 플랫폼이 자격 증명을 거부했거나 콜백·서명 검증이 실패했습니다 | |
| `REAUTHORIZATION_REQUIRED` | 스토어의 권한이 사라졌습니다(폐기, 만료, 갱신 거부) | 머천트가 앱을 다시 인증해야 합니다 |
| `TOKEN_NOT_SAVED` | 플랫폼이 새 토큰을 발급했는데 `TokenStore` 가 저장에 실패했습니다 | 저장소를 고칩니다. 옛 토큰은 죽었을 수 있습니다 |
| `RATE_LIMITED` | 스로틀에 걸렸고 SDK 의 재전송으로도 통과하지 못했습니다 | `retryAfter()` 만큼 기다렸다 다시 시도합니다 |
| `STORE_UNAVAILABLE` | 스토어가 잠겼거나 미납 상태입니다(HTTP 402, 423) | |
| `SERVER` | 플랫폼이 5xx 로 답했습니다 | 쓰기라면 아래 주의 참고 |
| `TRANSPORT` | 응답이 없습니다(연결 실패, 타임아웃, 또는 리다이렉트) | 쓰기라면 아래 주의 참고 |
| `PARTIAL_WRITE` | 플랫폼에서 여러 번의 쓰기로 이뤄지는 작업이 일부만 됐습니다. `resourceId()` 가 쓰인 리소스입니다 | 그 리소스를 읽어 봅니다. 그대로 다시 호출하지 않습니다 |

**재시도는 SDK 가 합니다. 애플리케이션에서 재시도를 한 겹 더 감싸지 마세요.**

- **스로틀**(HTTP 429 또는 플랫폼의 스로틀 코드): 처리되지 않은 요청이므로 읽기와 쓰기 모두 최대 3번 다시 보냅니다. 플랫폼이 알려 준 시간만큼, 없으면 1초·2초·4초를 기다립니다. 플랫폼이 30초 넘게 기다리라고 하면 `RateLimitedException` 으로 실패합니다.
- **HTTP 5xx 나 끊긴 연결**: 결과를 알 수 없습니다. 반복해도 안전한 호출만 다시 보냅니다. 읽기, 그리고 Shopify 에서 멱등 키가 있는 뮤테이션이 해당합니다. 그 밖의 쓰기는 두 번 보내지 않습니다.
- **타임아웃이나 연결 실패**: 다시 보내지 않습니다.
- **HTTP 401**: 토큰을 한 번 갱신하고 한 번 더 보냅니다.

**주의: 쓰기 뒤의 `TRANSPORT` 나 `SERVER` 는 쓰기가 도착하지 않았다는 증거가 아닙니다.** 플랫폼이 요청을 처리한 뒤에 연결이 끊길 수 있습니다. 다시 보내기 전에 ID 나 자체 참조값(핸들, 주문 이름)으로 리소스를 조회하고, 없을 때만 다시 보내세요.

```java
Order cancel(CommerceClient client, String orderId) {
    try {
        CancelOrder request = CancelOrder.builder().reason("customer").build();
        return client.orders().cancel(orderId, request).block();
    } catch (ValidationException e) {
        throw new IllegalArgumentException("Rejected: " + e.fieldErrors(), e);
    } catch (RateLimitedException e) {
        Duration wait = e.retryAfter();
        throw new IllegalStateException("Try again in " + wait, e);
    } catch (CommerceException e) {
        if (e.kind() == ErrorKind.TRANSPORT || e.kind() == ErrorKind.SERVER) {
            // 결과를 모릅니다. 취소가 도착했을 수 있습니다.
            // 다시 보내기 전에 주문을 읽습니다
            return client.orders().get(orderId).block();
        }
        throw e;
    }
}
```

지표와 로그는 `CommerceListener` 로 받습니다. 모든 호출, 재시도, 토큰 갱신, 무시된 확장이 여기로 옵니다. 스타터에서는 빈으로 등록하고, Spring 없이는 `CommerceRuntime.builder().listener(..)` 로 넣습니다.

## 13. 이 버전에 없는 것

- SHOPLINE Asia 의 창고별 재고 (통합 API)
- 스트리밍이나 multipart 요청 본문. 파일을 업로드하는 오퍼레이션은 생성되지 않았습니다.

## 14. 더 볼 곳

- 저장소: https://github.com/astroryan/shopify-sdk-java
- `README.md`: 이 가이드의 원문(영문)
- `spring-boot-starter/README.md`: 전체 설정 키, 빈, 웹훅 엔드포인트의 응답, 공유 `TokenStore` 계약
- `MIGRATION.md`: 1.x(`shopify-spring-sdk`)에서 넘어오는 방법
- `CHANGELOG.md`: 변경 내역
