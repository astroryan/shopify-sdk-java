package io.github.astroryan.commerce.shopify.integration;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.discount.DiscountCodeBasicInput;
import io.github.astroryan.commerce.shopify.model.discount.DiscountContextInput;
import io.github.astroryan.commerce.shopify.model.discount.DiscountStatus;
import io.github.astroryan.commerce.shopify.model.discount.PriceRule;
import io.github.astroryan.commerce.shopify.service.discount.DiscountService;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Discounts through {@code ShopifyApi.getDiscountsGraphQL()} and the REST
 * {@code ShopifyApi.getDiscounts()} against the mock server.
 */
@DisplayName("Discount Integration Tests")
public class DiscountIntegrationTest extends BaseIntegrationTest {

    private DiscountCodeBasicInput winterDiscount() {
        DiscountContextInput context = new DiscountContextInput();
        context.setAll("ALL");

        DiscountCodeBasicInput input = new DiscountCodeBasicInput();
        input.setTitle("20% off winter gear");
        input.setCode("WINTER20");
        input.setUsageLimit(100);
        input.setStartsAt(OffsetDateTime.parse("2026-12-15T00:00:00Z"));
        input.setContext(context);
        return input;
    }

    @Test
    @DisplayName("Should create a basic code discount with context and without customerSelection")
    void testCreateDiscountCodeBasic() throws Exception {
        enqueueFixture("admin-graphql/discounts/discount-code-basic-create.json");

        StepVerifier.create(shopifyApi.getDiscountsGraphQL().createDiscountCodeBasic(shop, ACCESS_TOKEN, winterDiscount()))
            .assertNext(discount -> {
                assertThat(discount.getTitle()).isEqualTo("20% off winter gear");
                assertThat(discount.getSummary()).isEqualTo("20% off entire order");
                assertThat(discount.getStatus()).isEqualTo(DiscountStatus.SCHEDULED);
                assertThat(discount.getUsageLimit()).isEqualTo(100);
                assertThat(discount.getAsyncUsageCount()).isZero();
                assertThat(discount.getStartsAt()).isEqualTo(OffsetDateTime.parse("2026-12-15T00:00:00Z"));
                assertThat(discount.getEndsAt()).isNull();
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains(
            "mutation discountCodeBasicCreate($basicCodeDiscount: DiscountCodeBasicInput!)",
            "codeDiscountNode { id codeDiscount { ... on DiscountCodeBasic {",
            "userErrors { field message code }");

        JsonNode discount = body.path("variables").path("basicCodeDiscount");
        assertThat(discount.path("title").asText()).isEqualTo("20% off winter gear");
        assertThat(discount.path("code").asText()).isEqualTo("WINTER20");
        assertThat(discount.path("usageLimit").asInt()).isEqualTo(100);
        assertThat(OffsetDateTime.parse(discount.path("startsAt").asText())).isEqualTo(OffsetDateTime.parse("2026-12-15T00:00:00Z"));
        // context replaces customerSelection, which is not an input field in any supported version
        assertThat(discount.path("context").path("all").asText()).isEqualTo("ALL");
        assertThat(discount.path("context").has("customers")).isFalse();
        assertThat(discount.has("customerSelection")).isFalse();
    }

    @Test
    @DisplayName("Should report userErrors of discountCodeBasicCreate as ShopifyApiException")
    void testCreateDiscountCodeBasicUserErrors() {
        enqueueFixture("admin-graphql/discounts/discount-code-basic-create-user-errors.json");

        StepVerifier.create(shopifyApi.getDiscountsGraphQL().createDiscountCodeBasic(shop, ACCESS_TOKEN, winterDiscount()))
            .expectErrorSatisfies(error -> assertThat(error)
                .isInstanceOf(ShopifyApiException.class)
                .hasMessageContaining("Code must be unique"))
            .verify(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Should delete a code discount")
    void testDeleteDiscount() throws Exception {
        enqueueJson("{\"data\":{\"discountCodeDelete\":{\"deletedCodeDiscountId\":\"gid://shopify/DiscountCodeNode/1057856664\",\"userErrors\":[]}}}");

        StepVerifier.create(shopifyApi.getDiscountsGraphQL().deleteDiscount(shop, ACCESS_TOKEN, "gid://shopify/DiscountCodeNode/1057856664"))
            .expectNext("gid://shopify/DiscountCodeNode/1057856664")
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains("discountCodeDelete(id: $id) { deletedCodeDiscountId");
        assertThat(body.path("variables").path("id").asText()).isEqualTo("gid://shopify/DiscountCodeNode/1057856664");
    }

    @Test
    @DisplayName("Should update a REST price rule with PUT at the configured version")
    void testRestUpdatePriceRule() throws Exception {
        enqueueFixture("rest/price-rule.json");

        DiscountService.PriceRuleUpdateRequest update = new DiscountService.PriceRuleUpdateRequest();
        update.setTitle("WINTER SALE");
        update.setValueType("fixed_amount");
        update.setValue(new BigDecimal("-10.0"));
        update.setOncePerCustomer(false);

        StepVerifier.create(shopifyApi.getDiscounts().updatePriceRule(shop, ACCESS_TOKEN, "507328175", update))
            .assertNext(priceRule -> {
                assertThat(priceRule.getId()).isEqualTo("507328175");
                assertThat(priceRule.getTitle()).isEqualTo("WINTER SALE");
                assertThat(priceRule.getTargetType()).isEqualTo(PriceRule.TargetType.LINE_ITEM);
                assertThat(priceRule.getValueType()).isEqualTo(PriceRule.ValueType.FIXED_AMOUNT);
                assertThat(priceRule.getAllocationMethod()).isEqualTo(PriceRule.AllocationMethod.ACROSS);
                assertThat(priceRule.getValue()).isEqualByComparingTo("-10.0");
                assertThat(priceRule.getOncePerCustomer()).isFalse();
                assertThat(priceRule.getStartsAt()).hasToString("2026-12-01T17:00:00Z");
            })
            .expectComplete()
            .verify(TIMEOUT);

        RecordedRequest request = takeRequest();
        assertThat(request.getMethod()).isEqualTo("PUT");
        // One version prefix; the service used to send /admin/api/{version}/admin/api/2023-10/...
        assertThat(request.getPath()).isEqualTo("/admin/api/2026-10/price_rules/507328175.json");
        assertThat(request.getHeader("X-Shopify-Access-Token")).isEqualTo(ACCESS_TOKEN);
        JsonNode priceRule = json(request).path("price_rule");
        assertThat(priceRule.path("title").asText()).isEqualTo("WINTER SALE");
        assertThat(priceRule.path("value_type").asText()).isEqualTo("fixed_amount");
        assertThat(priceRule.path("once_per_customer").asBoolean(true)).isFalse();
        assertThat(priceRule.has("valueType")).isFalse();
    }
}
