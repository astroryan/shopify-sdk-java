package io.github.astroryan.commerce.shopify.integration;

import com.fasterxml.jackson.databind.JsonNode;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Storefront API requests through {@code ShopifyApi} against the mock server:
 * the URL of the configured API version, the token header, and one mapped response.
 */
@DisplayName("Storefront Integration Tests")
public class StorefrontIntegrationTest extends BaseIntegrationTest {

    private static final String STOREFRONT_TOKEN = "test-storefront-token";
    private static final String STOREFRONT_GRAPHQL_PATH = "/api/" + API_VERSION + "/graphql.json";

    private JsonNode takeStorefrontRequest() throws Exception {
        RecordedRequest request = takeRequest();
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getPath()).isEqualTo(STOREFRONT_GRAPHQL_PATH);
        assertThat(request.getHeader("Shopify-Storefront-Private-Token")).isEqualTo(STOREFRONT_TOKEN);
        // The Admin token header does not belong on a Storefront request
        assertThat(request.getHeader("X-Shopify-Access-Token")).isNull();
        assertThat(request.getHeader("Content-Type")).startsWith("application/json");
        return json(request);
    }

    @Test
    @DisplayName("Should send storefrontQuery of the Admin client to the Storefront endpoint of the configured version")
    void testStorefrontQueryOfGraphQLClient() throws Exception {
        enqueueJson("{\"data\":{\"shop\":{\"name\":\"Snowdevil\"}}}");

        StepVerifier.create(shopifyApi.getGraphQLClient().storefrontQuery(shop, STOREFRONT_TOKEN, "{ shop { name } }"))
            .assertNext(response -> assertThat(response.getData().path("shop").path("name").asText()).isEqualTo("Snowdevil"))
            .expectComplete()
            .verify(TIMEOUT);

        assertThat(takeStorefrontRequest().path("query").asText()).isEqualTo("{ shop { name } }");
    }

    @Test
    @DisplayName("Should send requests of the Storefront client to the Storefront endpoint of the configured version")
    void testStorefrontGraphQLClient() throws Exception {
        enqueueJson("{\"data\":{\"shop\":{\"name\":\"Snowdevil\"}}}");

        StepVerifier.create(shopifyApi.getStorefrontGraphQLClient()
                .query(shop, STOREFRONT_TOKEN, "query($first: Int!) { products(first: $first) { nodes { id } } }",
                    java.util.Map.of("first", 5)))
            .expectNextCount(1)
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeStorefrontRequest();
        assertThat(body.path("variables").path("first").asInt()).isEqualTo(5);
    }

    @Test
    @DisplayName("Should map a Storefront shop, with brand images read from MediaImage.image")
    void testStorefrontShop() throws Exception {
        enqueueFixture("storefront/shop.json");

        StepVerifier.create(shopifyApi.getStorefrontShop().getShop(shop, STOREFRONT_TOKEN))
            .assertNext(storefrontShop -> {
                assertThat(storefrontShop.getName()).isEqualTo("Snowdevil");
                assertThat(storefrontShop.getPrimaryDomain().getSslEnabled()).isTrue();
                assertThat(storefrontShop.getShipsToCountries()).containsExactly("CA", "US");
                // Brand.logo is a MediaImage in the response; the DTO holds its image
                assertThat(storefrontShop.getBrand().getLogo().getUrl()).isEqualTo("https://cdn.shopify.com/s/files/1/0001/logo.png");
                assertThat(storefrontShop.getBrand().getLogo().getAltText()).isEqualTo("Snowdevil logo");
                assertThat(storefrontShop.getBrand().getSquareLogo()).isNull();
                assertThat(storefrontShop.getBrand().getCoverImage().getUrl()).endsWith("cover.jpg");
                assertThat(storefrontShop.getBrand().getColors().getPrimary().get(0).getBackground()).isEqualTo("#0A0A0A");
                assertThat(storefrontShop.getPaymentSettings().getCurrencyCode()).isEqualTo("CAD");
                assertThat(storefrontShop.getPrivacyPolicy().getHandle()).isEqualTo("privacy-policy");
                assertThat(storefrontShop.getRefundPolicy()).isNull();
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeStorefrontRequest();
        assertThat(query(body)).contains("logo { image { url altText } }", "coverImage { image { url altText } }");
    }
}
