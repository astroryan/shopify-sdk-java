package io.github.astroryan.commerce.shopify.client;

import io.github.astroryan.commerce.shopify.client.graphql.GraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.config.ShopifyAuthContext;
import io.github.astroryan.commerce.shopify.model.common.ApiVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StorefrontGraphQLClientTest {

    @Mock
    private GraphQLClient graphQLClient;

    @Mock
    private GraphQLResponse response;

    @Test
    void shouldUseConfiguredApiVersionInStorefrontUrl() {
        // Given
        ShopifyAuthContext context = ShopifyAuthContext.builder()
            .apiKey("key")
            .apiSecretKey("secret")
            .scopes(List.of("unauthenticated_read_product_listings"))
            .hostName("app.example.com")
            .apiVersion(ApiVersion.APRIL_26)
            .build();
        StorefrontGraphQLClient client = new StorefrontGraphQLClient(graphQLClient, context);
        String query = "{ shop { name } }";

        when(graphQLClient.execute(eq("https://test-shop.myshopify.com/api/2026-04/graphql.json"),
                eq("storefront-token"), eq(query), eq(Map.of()), eq(true)))
            .thenReturn(Mono.just(response));

        // When
        Mono<GraphQLResponse> result = client.query("test-shop.myshopify.com", "storefront-token", query, Map.of());

        // Then
        StepVerifier.create(result)
            .expectNext(response)
            .verifyComplete();
    }
}
