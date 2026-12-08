package io.github.astroryan.commerce.shopify.integration;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.shopify.model.giftcard.GiftCard;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * GraphQL services whose DTOs have the shape of the REST resource: the service reshapes the
 * 2026-10 GraphQL response before mapping it. Each test feeds a response in the GraphQL shape
 * through the real client and checks the DTO.
 */
@DisplayName("Response Mapping Integration Tests")
public class ResponseMappingIntegrationTest extends BaseIntegrationTest {

    @Test
    @DisplayName("Should map a GraphQL gift card to the REST-shaped GiftCard")
    void testGiftCard() throws Exception {
        enqueueFixture("admin-graphql/mapping/gift-card.json");

        StepVerifier.create(shopifyApi.getGiftCardsGraphQL().getGiftCard(shop, ACCESS_TOKEN, "gid://shopify/GiftCard/411106674"))
            .assertNext(giftCard -> {
                assertThat(giftCard.getId()).isEqualTo("gid://shopify/GiftCard/411106674");
                // MoneyV2 objects become an amount and one currency
                assertThat(giftCard.getBalance()).isEqualByComparingTo("25.00");
                assertThat(giftCard.getInitialValue()).isEqualByComparingTo("50.00");
                assertThat(giftCard.getCurrency()).isEqualTo("USD");
                assertThat(giftCard.getLastCharacters()).isEqualTo("d7a2");
                assertThat(giftCard.getNote()).isEqualTo("Birthday gift");
                // expiresOn is a date in GraphQL and an instant in the DTO
                assertThat(giftCard.getExpiresOn()).hasToString("2027-06-30T00:00:00Z");
                assertThat(giftCard.getCreatedAt()).hasToString("2026-06-30T10:00:00Z");
                assertThat(giftCard.getDisabledAt()).isNull();
                assertThat(giftCard.getCustomerId()).isEqualTo("gid://shopify/Customer/544365967");
                assertThat(giftCard.hasBalance()).isTrue();
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains("giftCard(id: $id)", "balance { amount currencyCode }",
            "initialValue { amount currencyCode }", "deactivatedAt", "customer { id }");
    }

    @Test
    @DisplayName("Should map a GraphQL gift card connection, with a deactivated card")
    void testGiftCards() throws Exception {
        enqueueFixture("admin-graphql/mapping/gift-cards.json");

        StepVerifier.create(shopifyApi.getGiftCardsGraphQL().getGiftCards(shop, ACCESS_TOKEN, 2, null, "status:enabled"))
            .assertNext(connection -> {
                assertThat(connection.getEdges()).hasSize(2);
                GiftCard used = connection.getEdges().get(1).getNode();
                assertThat(used.getBalance()).isEqualByComparingTo("0.00");
                assertThat(used.getDisabledAt()).hasToString("2026-03-01T10:00:00Z");
                assertThat(used.getExpiresOn()).isNull();
                assertThat(connection.getEdges().get(1).getCursor()).isEqualTo("eyJsYXN0X2lkIjo3NjYxMTg5MjV9");
                assertThat(connection.getPageInfo().getHasNextPage()).isFalse();
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(body.path("variables").path("query").asText()).isEqualTo("status:enabled");
        assertThat(body.path("variables").path("first").asInt()).isEqualTo(2);
    }

    @Test
    @DisplayName("Should map a GraphQL location to the flat, REST-shaped Location")
    void testLocation() throws Exception {
        enqueueFixture("admin-graphql/mapping/location.json");

        StepVerifier.create(shopifyApi.getLocationsGraphQL().getLocation(shop, ACCESS_TOKEN, "gid://shopify/Location/124656943"))
            .assertNext(location -> {
                assertThat(location.getId()).isEqualTo("gid://shopify/Location/124656943");
                assertThat(location.getName()).isEqualTo("Ottawa warehouse");
                assertThat(location.isActive()).isTrue();
                // The address object is flattened
                assertThat(location.getAddress1()).isEqualTo("150 Elgin St");
                assertThat(location.getAddress2()).isEqualTo("8th floor");
                assertThat(location.getCity()).isEqualTo("Ottawa");
                assertThat(location.getZip()).isEqualTo("K2P 1L4");
                assertThat(location.getProvince()).isEqualTo("Ontario");
                assertThat(location.getProvinceCode()).isEqualTo("ON");
                assertThat(location.getCountry()).isEqualTo("Canada");
                assertThat(location.getCountryCode()).isEqualTo("CA");
                assertThat(location.getPhone()).isEqualTo("+16135550100");
                assertThat(location.getCreatedAt()).hasToString("2025-01-10T09:00:00Z");
                assertThat(location.getUpdatedAt()).hasToString("2026-10-10T09:00:00Z");
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains("location(id: $id)", "isActive",
            "address { address1 address2 city zip province provinceCode country countryCode phone }");
    }

    @Test
    @DisplayName("Should map shopifyFunction of a validation to functionId and appName")
    void testValidation() throws Exception {
        enqueueFixture("admin-graphql/mapping/validation.json");

        StepVerifier.create(shopifyApi.getValidations().getValidation(shop, ACCESS_TOKEN, "gid://shopify/Validation/1019371680"))
            .assertNext(validation -> {
                assertThat(validation.getId()).isEqualTo("gid://shopify/Validation/1019371680");
                assertThat(validation.getTitle()).isEqualTo("Maximum order quantity");
                assertThat(validation.isBlockOnFailure()).isTrue();
                assertThat(validation.getFunctionId()).isEqualTo("01928374-aaaa-7bbb-8ccc-1234567890ab");
                assertThat(validation.getAppName()).isEqualTo("Checkout Guard");
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains("validation(id: $id) { id title blockOnFailure shopifyFunction { id app { title } } }");
        // Not fields of Validation in 2026-10
        assertThat(query(body)).doesNotContain("merchantCode", "status");
    }
}
