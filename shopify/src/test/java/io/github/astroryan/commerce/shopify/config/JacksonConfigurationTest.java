package io.github.astroryan.commerce.shopify.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.model.abandonedcheckout.AbandonedCheckout;
import io.github.astroryan.commerce.shopify.model.product.Product;
import io.github.astroryan.commerce.shopify.service.discount.DiscountService;
import io.github.astroryan.commerce.starter.shopify.ShopifyAutoConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class JacksonConfigurationTest {

    private final ObjectMapper objectMapper = new JacksonConfiguration().objectMapper();

    @Test
    @DisplayName("Should read camelCase GraphQL fields that have no @JsonProperty")
    void testReadsGraphQLFieldNames() throws Exception {
        AbandonedCheckout checkout = objectMapper.readValue(
            "{\"id\":\"gid://shopify/AbandonedCheckout/1\",\"abandonedCheckoutUrl\":\"https://shop.example/recover\"}",
            AbandonedCheckout.class);

        assertThat(checkout.getAbandonedCheckoutUrl()).isEqualTo("https://shop.example/recover");
    }

    @Test
    @DisplayName("Should read an enum value and a field that the SDK does not know as null and nothing")
    void testToleratesNewEnumValuesAndFields() throws Exception {
        Product product = objectMapper.readValue(
            "{\"id\":\"gid://shopify/Product/1\",\"status\":\"A_STATUS_FROM_A_LATER_VERSION\",\"aFieldFromALaterVersion\":1}",
            Product.class);

        assertThat(product.getId().getValue()).isEqualTo("gid://shopify/Product/1");
        assertThat(product.getStatus()).isNull();
    }

    @Test
    @DisplayName("Should write REST request classes with snake_case names")
    void testWritesRestRequestsInSnakeCase() {
        JsonNode json = objectMapper.valueToTree(DiscountService.PriceRuleCreateRequest.builder()
            .title("Summer")
            .targetType("line_item")
            .oncePerCustomer(true)
            .build());

        assertThat(json.path("target_type").asText()).isEqualTo("line_item");
        assertThat(json.path("once_per_customer").asBoolean()).isTrue();
        assertThat(json.has("targetType")).isFalse();
    }

    @Test
    @DisplayName("Should configure both ObjectMapper beans alike")
    void testAutoConfigurationMapperIsTheSame() throws Exception {
        ObjectMapper autoConfigured = new ShopifyAutoConfiguration().shopifyObjectMapper();

        AbandonedCheckout checkout = autoConfigured.readValue(
            "{\"abandonedCheckoutUrl\":\"https://shop.example/recover\",\"aFieldFromALaterVersion\":1}",
            AbandonedCheckout.class);

        assertThat(checkout.getAbandonedCheckoutUrl()).isEqualTo("https://shop.example/recover");
    }
}
