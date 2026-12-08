# Shopify SDK Test Environment Setup Guide

This guide explains how to set up your test environment for the Shopify Spring SDK.

## Table of Contents
1. [Unit Testing](#unit-testing)
2. [Integration Testing](#integration-testing)
3. [Testing with Real Shopify API](#testing-with-real-shopify-api)
4. [Running Tests](#running-tests)

## Unit Testing

Unit tests use Mockito to mock external dependencies and test individual components in isolation.

### Prerequisites
- Java 17 or higher
- Gradle 7.x or higher

### Running Unit Tests
```bash
./gradlew test
```

This runs all unit tests excluding integration tests (the JUnit tags `integration` and
`integration-disabled` are excluded).

## Integration Testing

Integration tests use OkHttp MockWebServer to simulate Shopify API responses. They need no network,
no credentials and no Shopify store, and **they do not show that a real store accepts the requests**.

### Running Integration Tests
```bash
./gradlew integrationTest

# One class
./gradlew integrationTest --tests "*OrderIntegrationTest"
```

Integration tests are tagged with `@Tag("integration")` and run separately from unit tests.

### How they are built

- `BaseIntegrationTest` starts the SDK the way a consumer does: Spring Boot auto-configuration,
  no component scanning of `io.github.astroryan.commerce.shopify`, and the SDK's real HTTP clients. It starts a
  MockWebServer for each test and passes its address (`127.0.0.1:<port>`) as the `shop` argument.
- The SDK builds `http://` URLs when one of the system properties `test.mode`,
  `shopify.use-ssl=false` or `spring.profiles.active=test` is set. The `integrationTest` task sets
  all three, and `BaseIntegrationTest` sets `test.mode`, so the tests also run from an IDE.
- The configured API version is `2026-10` (`shopify.api-version` in `BaseIntegrationTest`).
  A subclass can override it with `@TestPropertySource`, as `CollectionLegacyVersionIntegrationTest` does.
- Tests call the SDK through `ShopifyApi`, then assert the recorded request (path with the API
  version, headers, GraphQL document, variables) and the returned DTO.
- Retry delays are asserted in virtual time (`StepVerifier.withVirtualTime`) by the unit tests
  `GraphQLRetryPolicyTest`, `RestClientRetryPolicyTest` and `RetryServiceTest`. The tests that go
  over HTTP assert how often and what is sent; where they look at the clock it is a lower bound
  only. Do not add an upper bound on elapsed wall-clock time: a slow machine fails it.

### Response fixtures

Fixtures are in `src/test/resources/fixtures`:

| Directory | Content |
| - | - |
| `admin-graphql/<domain>/` | Admin GraphQL responses in the shape of API version 2026-10 |
| `admin-graphql/errors/` | Top-level `errors` responses (`THROTTLED`, `MAX_COST_EXCEEDED`, a validation error) |
| `storefront/` | Storefront API responses |
| `rest/` | REST Admin API resources |

They are written by hand from the schema and reference pages on shopify.dev; they are not recorded
responses. A fixture holds exactly the fields that the SDK's query selects. Load one with
`enqueueFixture("admin-graphql/orders/order.json")`.

### Known limitation that a test documents

No test fails on purpose. One test asserts a known limitation instead of the wished behaviour:
`ShopifyApiMockIntegrationTest` "Should successfully fetch orders via REST API" asserts that
`RestOrderService` leaves order number, total price and financial status `null`, because the
service (now deprecated) maps REST JSON to the GraphQL-shaped `Order`. If the service is ever
changed to map REST orders completely, change those assertions; do not delete them.

### The SDK's ObjectMapper in tests

The SDK's services read with the bean `shopifyObjectMapper` (qualifier `@ShopifyObjectMapper`).
An `@Autowired ObjectMapper` in a test is the application's mapper, which is Spring Boot's. To
build a service by hand with the SDK's settings, use `new JacksonConfiguration().objectMapper()`.

### Webhook deliveries in tests

Every delivery is verified. A test must sign the raw body: Base64 of the HMAC-SHA256 with
`shopify.api-secret-key` (or `shopify.webhook-secret` when the test sets it), in the header
`X-Shopify-Hmac-SHA256`. `WebhookProcessorTest` and `WebhookIntegrationTest` have a `sign`/`hmac`
helper.

## Testing with Real Shopify API

To test against the real Shopify API, you need access to a Shopify store. Here are three methods:

### Method 1: Shopify Partner Account (Recommended)

1. **Create a Shopify Partner Account**
   - Go to https://partners.shopify.com
   - Sign up for a free partner account
   - Create a development store

2. **Create a Custom App**
   - In your development store admin, go to Settings > Apps and sales channels
   - Click "Develop apps"
   - Create a new app
   - Configure API scopes as needed

3. **Get API Credentials**
   - In your app settings, get the API key and secret
   - Generate an access token for your store

### Method 2: Shopify 14-Day Trial

1. **Start a Trial**
   - Go to https://www.shopify.com
   - Start a 14-day free trial
   - Follow the same steps as Method 1 to create a custom app

### Method 3: Mock Server (Development Only)

Use the included MockWebServer integration tests to simulate Shopify API responses.

## Environment Variables for Tests Against a Real Store

No test in this repository reads these variables or calls a real store. They are the suggested
names for tests you write yourself against a development store; keep such tests out of the
`integration` tag, and never commit the values:

```bash
export SHOPIFY_TEST_STORE_DOMAIN="your-store.myshopify.com"
export SHOPIFY_TEST_ACCESS_TOKEN="your-access-token"
export SHOPIFY_TEST_API_KEY="your-api-key"
export SHOPIFY_TEST_API_SECRET="your-api-secret"
```

## Test Configuration

### application-test.properties

`src/test/resources/application-test.properties` is loaded with the `test` profile. The SDK binds
these properties (prefix `shopify`); `api-key`, `api-secret-key` and `host-name` are required:

```properties
shopify.api-key=test-api-key
shopify.api-secret-key=test-api-secret
shopify.scopes=read_products,write_products,read_orders,write_orders
shopify.host-name=localhost:8080
shopify.api-version=2026-10
shopify.admin-api-access-token=test-access-token
```

### Test Data Setup

For integration tests with real Shopify stores, you may want to:

1. **Create Test Products**
```java
@Test
void setupTestProducts() {
    ProductService.ProductCreateInput product = ProductService.ProductCreateInput.builder()
        .title("Test Product " + System.currentTimeMillis())
        .productType("Test")
        .vendor("Test Vendor")
        .build();
    
    Mono<Product> result = productService.createProduct(shop, accessToken, product);
    // ... assertions
}
```

2. **Clean Up Test Data**
```java
@AfterEach
void cleanup() {
    // Delete test products created during tests
    // Delete test orders if possible
    // Remove test webhooks
}
```

## Test Categories

### 1. Authentication Tests
- OAuth flow validation
- JWT token validation
- Session management

### 2. API Client Tests
- GraphQL client operations
- REST client operations
- Rate limiting behavior

### 3. Service Layer Tests
- Product operations
- Order operations
- Customer operations
- Billing operations

### 4. Webhook Tests
- HMAC validation
- Event processing
- Handler registration

## Running Specific Test Categories

```bash
# Run only authentication tests
./gradlew test --tests "*auth*"

# Run only service tests
./gradlew test --tests "*service*"

# Run a specific test class
./gradlew test --tests "ProductServiceTest"

# Run the integration tests of one domain
./gradlew integrationTest --tests "*ProductIntegrationTest"

# Run tests with coverage report
./gradlew test jacocoTestReport
```

## Test Coverage

View test coverage reports after running tests:
- HTML Report: `build/reports/jacoco/test/html/index.html`
- XML Report: `build/reports/jacoco/test/jacocoTestReport.xml`

## Debugging Tests

### Enable Debug Logging

Add to `src/test/resources/logback-test.xml`:

```xml
<configuration>
    <appender name="STDOUT" class="ch.qos.logback.core.ConsoleAppender">
        <encoder>
            <pattern>%d{HH:mm:ss.SSS} [%thread] %-5level %logger{36} - %msg%n</pattern>
        </encoder>
    </appender>

    <logger name="io.github.astroryan.commerce.shopify" level="DEBUG"/>
    <logger name="org.springframework.web.reactive" level="DEBUG"/>
    
    <root level="INFO">
        <appender-ref ref="STDOUT"/>
    </root>
</configuration>
```

### Running Tests in IDE

Most IDEs support running tests directly:
- IntelliJ IDEA: Right-click on test class/method and select "Run"
- Eclipse: Right-click on test class/method and select "Run As > JUnit Test"
- VS Code: Use the Test Explorer extension

## Best Practices

1. **Isolate Tests**: Each test should be independent and not rely on the state from other tests
2. **Use Test Fixtures**: Create reusable test data using the TestUtils class
3. **Mock External Dependencies**: Use Mockito for unit tests to avoid external API calls
4. **Clean Up Resources**: Always clean up test data in integration tests
5. **Descriptive Names**: Use @DisplayName to provide clear test descriptions
6. **Arrange-Act-Assert**: Follow the AAA pattern in test methods

## Troubleshooting

### Common Issues

1. **Rate Limiting**: If testing against real API, implement delays between tests
2. **Authentication Failures**: Ensure your access token has the required scopes
3. **Webhook Validation**: Check that your API secret matches between app and tests
4. **Timeout Issues**: Increase timeout values for integration tests

### Getting Help

- Check the [Shopify API documentation](https://shopify.dev/api)
- Review the [GraphQL Admin API reference](https://shopify.dev/api/admin-graphql)
- Submit issues to the project repository

## Example Test Suite

Here's a complete example of testing a feature end-to-end:

```java
@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ShopifyFeatureIntegrationTest {
    
    @Autowired
    private ShopifyApi shopifyApi;
    
    private static String createdProductId;
    
    @Test
    @Order(1)
    void createProduct() {
        // Create a product
    }
    
    @Test
    @Order(2)
    void updateProduct() {
        // Update the created product
    }
    
    @Test
    @Order(3)
    void queryProduct() {
        // Query the product
    }
    
    @Test
    @Order(4)
    void deleteProduct() {
        // Clean up by deleting the product
    }
}
```