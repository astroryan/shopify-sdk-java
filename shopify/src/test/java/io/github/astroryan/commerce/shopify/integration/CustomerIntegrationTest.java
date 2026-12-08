package io.github.astroryan.commerce.shopify.integration;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.customer.Customer;
import io.github.astroryan.commerce.shopify.model.customer.CustomerInput;
import io.github.astroryan.commerce.shopify.model.customer.CustomerMarketingOptInLevel;
import io.github.astroryan.commerce.shopify.model.customer.CustomerMarketingState;
import io.github.astroryan.commerce.shopify.model.customer.CustomerSmsMarketingState;
import io.github.astroryan.commerce.shopify.model.customer.CustomerState;
import io.github.astroryan.commerce.shopify.model.customer.MailingAddressInput;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Customers through {@code ShopifyApi.getCustomers()} against the mock server:
 * the 2026-10 selections and arguments, and the response DTOs.
 */
@DisplayName("Customer Integration Tests")
public class CustomerIntegrationTest extends BaseIntegrationTest {

    private static final String CUSTOMER_ID = "gid://shopify/Customer/544365967";
    private static final String ADDRESS_ID = "gid://shopify/MailingAddress/544365967?model_name=CustomerAddress";

    @Test
    @DisplayName("Should read a customer in the 2026-10 shape, with new and deprecated fields")
    @SuppressWarnings("deprecation")
    void testGetCustomer() throws Exception {
        enqueueFixture("admin-graphql/customers/customer.json");

        StepVerifier.create(shopifyApi.getCustomers().getCustomer(shop, ACCESS_TOKEN, CUSTOMER_ID))
            .assertNext(customer -> {
                assertThat(customer.getId().getValue()).isEqualTo(CUSTOMER_ID);
                assertThat(customer.getState()).isEqualTo(CustomerState.ENABLED);
                // numberOfOrders is an UnsignedInt64, which Shopify sends as a string; it replaces ordersCount
                assertThat(customer.getNumberOfOrders()).isEqualTo(25L);
                assertThat(customer.getOrdersCount()).isNull();
                // amountSpent is a MoneyV2 object
                assertThat(customer.getAmountSpent().getAmount()).isEqualTo("8305.60");
                assertThat(customer.getAmountSpent().getCurrencyCode()).isEqualTo("USD");

                // The new contact objects
                assertThat(customer.getDefaultEmailAddress().getEmailAddress()).isEqualTo("bob@example.com");
                assertThat(customer.getDefaultEmailAddress().getMarketingState()).isEqualTo(CustomerMarketingState.SUBSCRIBED);
                assertThat(customer.getDefaultEmailAddress().getMarketingOptInLevel()).isEqualTo(CustomerMarketingOptInLevel.CONFIRMED_OPT_IN);
                assertThat(customer.getDefaultEmailAddress().getValidFormat()).isTrue();
                assertThat(customer.getDefaultEmailAddress().getMarketingUnsubscribeUrl()).contains("/account/unsubscribe");
                assertThat(customer.getDefaultPhoneNumber().getPhoneNumber()).isEqualTo("+13125551212");
                assertThat(customer.getDefaultPhoneNumber().getMarketingState()).isEqualTo(CustomerSmsMarketingState.NOT_SUBSCRIBED);

                // The deprecated fields are still selected and filled
                assertThat(customer.getEmail()).isEqualTo("bob@example.com");
                assertThat(customer.getPhone()).isEqualTo("+13125551212");
                assertThat(customer.getEmailMarketingConsent().getMarketingState()).isEqualTo(CustomerMarketingState.SUBSCRIBED);
                assertThat(customer.getSmsMarketingConsent().getMarketingState()).isEqualTo(CustomerSmsMarketingState.NOT_SUBSCRIBED);
                assertThat(customer.getAddresses()).hasSize(1);

                assertThat(customer.getDefaultAddress().getId().getValue()).isEqualTo(ADDRESS_ID);
                assertThat(customer.getDefaultAddress().getProvinceCode()).isEqualTo("ON");
                assertThat(customer.getTags()).containsExactly("vip", "wholesale");
                assertThat(customer.getLastOrder()).isNotNull();
                assertThat(customer.getImage()).isNotNull();
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains("numberOfOrders", "amountSpent { amount currencyCode }",
            "defaultEmailAddress { emailAddress marketingState marketingOptInLevel marketingUpdatedAt marketingUnsubscribeUrl validFormat }",
            "defaultPhoneNumber { phoneNumber marketingState marketingOptInLevel marketingCollectedFrom marketingUpdatedAt }");
        // Customer.ordersCount does not exist in 2026-10
        assertThat(query(body)).doesNotContain("ordersCount");
        assertThat(body.path("variables").path("id").asText()).isEqualTo(CUSTOMER_ID);
    }

    @Test
    @DisplayName("Should list customers with a cursor")
    void testGetCustomers() throws Exception {
        enqueueFixture("admin-graphql/customers/customers.json");

        StepVerifier.create(shopifyApi.getCustomers().getCustomers(shop, ACCESS_TOKEN, 2, "eyJsYXN0X2lkIjo1NDQzNjU5NjZ9", "country:CA"))
            .assertNext(customers -> {
                assertThat(customers.getEdges()).hasSize(2);
                Customer first = customers.getEdges().get(0).getNode();
                assertThat(first.getNumberOfOrders()).isEqualTo(25L);
                assertThat(first.getDisplayName()).isEqualTo("Bob Bobsen");
                Customer second = customers.getEdges().get(1).getNode();
                assertThat(second.getState()).isEqualTo(CustomerState.DISABLED);
                assertThat(second.getNumberOfOrders()).isZero();
                assertThat(customers.getPageInfo().getHasNextPage()).isTrue();
                assertThat(customers.getPageInfo().getEndCursor()).isEqualTo("eyJsYXN0X2lkIjo1NjczNzUzMTh9");
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains("customers(first: $first, after: $after, query: $query)", "numberOfOrders");
        assertThat(query(body)).doesNotContain("ordersCount");
        assertThat(body.path("variables").path("after").asText()).isEqualTo("eyJsYXN0X2lkIjo1NDQzNjU5NjZ9");
        assertThat(body.path("variables").path("query").asText()).isEqualTo("country:CA");
    }

    @Test
    @DisplayName("Should create a customer without the input fields that CustomerInput no longer has")
    void testCreateCustomer() throws Exception {
        enqueueFixture("admin-graphql/customers/customer-create.json");

        CustomerInput input = new CustomerInput();
        input.setFirstName("Steve");
        input.setLastName("Lastname");
        input.setEmail("steve.lastname@example.com");
        input.setPhone("+16465555555");
        input.setTags(List.of("newsletter"));

        StepVerifier.create(shopifyApi.getCustomers().createCustomer(shop, ACCESS_TOKEN, input))
            .assertNext(customer -> {
                assertThat(customer.getId().getValue()).isEqualTo("gid://shopify/Customer/1073340122");
                assertThat(customer.getDefaultEmailAddress().getEmailAddress()).isEqualTo("steve.lastname@example.com");
                assertThat(customer.getDefaultPhoneNumber().getPhoneNumber()).isEqualTo("+16465555555");
                assertThat(customer.getState()).isEqualTo(CustomerState.DISABLED);
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains("mutation customerCreate($input: CustomerInput!)",
            "defaultEmailAddress { emailAddress }", "defaultPhoneNumber { phoneNumber }");
        JsonNode sent = body.path("variables").path("input");
        assertThat(sent.path("firstName").asText()).isEqualTo("Steve");
        assertThat(sent.path("email").asText()).isEqualTo("steve.lastname@example.com");
        assertThat(sent.path("tags").get(0).asText()).isEqualTo("newsletter");
        // CustomerInput.addresses is not an input field in any supported version: it is only sent when set
        assertThat(sent.has("addresses")).isFalse();
    }

    @Test
    @DisplayName("Should report userErrors of customerCreate as ShopifyApiException")
    void testCreateCustomerUserErrors() {
        enqueueFixture("admin-graphql/customers/customer-create-user-errors.json");

        StepVerifier.create(shopifyApi.getCustomers().createCustomer(shop, ACCESS_TOKEN, new CustomerInput()))
            .expectErrorSatisfies(error -> assertThat(error)
                .isInstanceOf(ShopifyApiException.class)
                .hasMessageContaining("Email has already been taken"))
            .verify(TIMEOUT);
    }

    @Test
    @DisplayName("Should merge customers and read resultingCustomerId and the job")
    void testMergeCustomers() throws Exception {
        enqueueFixture("admin-graphql/customers/customer-merge.json");

        StepVerifier.create(shopifyApi.getCustomers().mergeCustomers(shop, ACCESS_TOKEN, CUSTOMER_ID, "gid://shopify/Customer/567375318"))
            .assertNext(result -> {
                assertThat(result.getResultingCustomer().getId().getValue()).isEqualTo("gid://shopify/Customer/567375318");
                assertThat(result.getJob().getId().getValue()).startsWith("gid://shopify/Job/");
                assertThat(result.getJob().getDone()).isFalse();
                assertThat(result.getUserErrors()).isEmpty();
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains("customerMerge(customerOneId: $customerOneId, customerTwoId: $customerTwoId)",
            "resultingCustomerId", "job { id done }");
        // The payload has no resultingCustomer object
        assertThat(query(body)).doesNotContain("resultingCustomer {");
        assertThat(body.path("variables").path("customerOneId").asText()).isEqualTo(CUSTOMER_ID);
        assertThat(body.path("variables").path("customerTwoId").asText()).isEqualTo("gid://shopify/Customer/567375318");
    }

    @Test
    @DisplayName("Should update a customer address with the customer ID and read the address")
    void testUpdateCustomerAddress() throws Exception {
        enqueueFixture("admin-graphql/customers/customer-address-update.json");

        MailingAddressInput address = new MailingAddressInput();
        address.setAddress1("1 Rideau St");
        address.setAddress2("Suite 200");
        address.setCity("Ottawa");
        address.setCountryCode("CA");
        address.setProvinceCode("ON");
        address.setZip("K1N 8S7");

        StepVerifier.create(shopifyApi.getCustomers().updateCustomerAddress(shop, ACCESS_TOKEN, CUSTOMER_ID, ADDRESS_ID, address))
            .assertNext(updated -> {
                assertThat(updated.getId().getValue()).isEqualTo(ADDRESS_ID);
                assertThat(updated.getAddress1()).isEqualTo("1 Rideau St");
                assertThat(updated.getAddress2()).isEqualTo("Suite 200");
                assertThat(updated.getZip()).isEqualTo("K1N 8S7");
                assertThat(updated.getCountryCode()).isEqualTo("CA");
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains(
            "mutation customerAddressUpdate($customerId: ID!, $addressId: ID!, $address: MailingAddressInput!)",
            "customerAddressUpdate(customerId: $customerId, addressId: $addressId, address: $address) { address {");
        assertThat(query(body)).doesNotContain("customerAddress {");
        JsonNode variables = body.path("variables");
        assertThat(variables.path("customerId").asText()).isEqualTo(CUSTOMER_ID);
        assertThat(variables.path("addressId").asText()).isEqualTo(ADDRESS_ID);
        assertThat(variables.path("address").path("address1").asText()).isEqualTo("1 Rideau St");
        assertThat(variables.path("address").path("countryCode").asText()).isEqualTo("CA");
    }

    @Test
    @DisplayName("Should delete a customer address with the customer ID")
    void testDeleteCustomerAddress() throws Exception {
        enqueueJson("{\"data\":{\"customerAddressDelete\":{\"deletedAddressId\":\"" + ADDRESS_ID + "\",\"userErrors\":[]}}}");

        StepVerifier.create(shopifyApi.getCustomers().deleteCustomerAddress(shop, ACCESS_TOKEN, CUSTOMER_ID, ADDRESS_ID))
            .expectNext(ADDRESS_ID)
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains("customerAddressDelete(customerId: $customerId, addressId: $addressId)", "deletedAddressId");
        assertThat(body.path("variables").path("customerId").asText()).isEqualTo(CUSTOMER_ID);
        assertThat(body.path("variables").path("addressId").asText()).isEqualTo(ADDRESS_ID);
    }
}
