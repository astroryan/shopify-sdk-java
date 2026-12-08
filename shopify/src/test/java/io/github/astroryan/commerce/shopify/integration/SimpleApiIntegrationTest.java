package com.shopify.sdk.integration;

import com.shopify.sdk.ShopifyApi;
import com.shopify.sdk.client.rest.RestClient;
import com.shopify.sdk.client.rest.RestClientImpl;
import com.shopify.sdk.model.common.ApiVersion;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import reactor.test.StepVerifier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Simple integration test to verify Spring context loads correctly
 * and basic API mocking works with MockWebServer.
 */
@DisplayName("Simple API Integration Tests")
public class SimpleApiIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private ApplicationContext context;

    @Test
    @DisplayName("Should load Spring context successfully")
    void contextLoads() {
        assertThat(context.getBean(ShopifyApi.class)).isSameAs(shopifyApi);
        // The integration tests must exercise the SDK's own REST client, not a test replacement
        assertThat(context.getBean(RestClient.class)).isExactlyInstanceOf(RestClientImpl.class);
        assertThat(shopifyApi.getConfig().getApiVersion()).isEqualTo(ApiVersion.OCTOBER_26);
        assertThat(ApiVersion.LATEST.getVersion()).isEqualTo(API_VERSION);
    }

    @Test
    @DisplayName("Should connect to MockWebServer")
    void testMockServerConnection() throws Exception {
        // Given
        enqueueJson("{\"data\":{\"shop\":{\"name\":\"Snowdevil\"}}}");

        // When
        StepVerifier.create(shopifyApi.getGraphQLClient().query(shop, ACCESS_TOKEN, "{ shop { name } }"))
            .assertNext(response -> assertThat(response.getData().path("shop").path("name").asText()).isEqualTo("Snowdevil"))
            .expectComplete()
            .verify(TIMEOUT);

        // Then
        assertThat(mockWebServer.getRequestCount()).isEqualTo(1);
        assertThat(takeAdminGraphQLRequest().path("query").asText()).isEqualTo("{ shop { name } }");
    }
}
