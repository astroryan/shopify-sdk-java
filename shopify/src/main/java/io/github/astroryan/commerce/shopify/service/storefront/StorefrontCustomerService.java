package io.github.astroryan.commerce.shopify.service.storefront;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.StorefrontGraphQLClient;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.storefront.common.MailingAddress;
import io.github.astroryan.commerce.shopify.model.storefront.common.MailingAddressInput;
import io.github.astroryan.commerce.shopify.model.storefront.customer.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

/**
 * Service for customer operations via Storefront API.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StorefrontCustomerService {

    private final StorefrontGraphQLClient storefrontClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    public Mono<CustomerAccessToken> createAccessToken(String shop, String storefrontAccessToken, String email, String password) {
        String mutation = """
            mutation customerAccessTokenCreate($input: CustomerAccessTokenCreateInput!) {
                customerAccessTokenCreate(input: $input) {
                    customerAccessToken {
                        accessToken
                        expiresAt
                    }
                    customerUserErrors { field message code }
                }
            }
            """;

        Map<String, Object> input = new HashMap<>();
        input.put("email", email);
        input.put("password", password);

        Map<String, Object> variables = new HashMap<>();
        variables.put("input", input);

        return storefrontClient.mutate(shop, storefrontAccessToken, mutation, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("customerAccessTokenCreate")) {
                            JsonNode result = data.get("customerAccessTokenCreate");
                            if (result.has("customerAccessToken") && !result.get("customerAccessToken").isNull()) {
                                return objectMapper.treeToValue(result.get("customerAccessToken"), CustomerAccessToken.class);
                            }
                        }
                        return null;
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse customer access token create response", e);
                    }
                });
    }

    public Mono<CustomerAccessToken> renewAccessToken(String shop, String storefrontAccessToken, String customerAccessToken) {
        String mutation = """
            mutation customerAccessTokenRenew($customerAccessToken: String!) {
                customerAccessTokenRenew(customerAccessToken: $customerAccessToken) {
                    customerAccessToken {
                        accessToken
                        expiresAt
                    }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("customerAccessToken", customerAccessToken);

        return storefrontClient.mutate(shop, storefrontAccessToken, mutation, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("customerAccessTokenRenew")) {
                            JsonNode result = data.get("customerAccessTokenRenew");
                            if (result.has("customerAccessToken") && !result.get("customerAccessToken").isNull()) {
                                return objectMapper.treeToValue(result.get("customerAccessToken"), CustomerAccessToken.class);
                            }
                        }
                        return null;
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse customer access token renew response", e);
                    }
                });
    }

    public Mono<Boolean> deleteAccessToken(String shop, String storefrontAccessToken, String customerAccessToken) {
        String mutation = """
            mutation customerAccessTokenDelete($customerAccessToken: String!) {
                customerAccessTokenDelete(customerAccessToken: $customerAccessToken) {
                    deletedAccessToken
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("customerAccessToken", customerAccessToken);

        return storefrontClient.mutate(shop, storefrontAccessToken, mutation, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    return data != null && data.has("customerAccessTokenDelete") &&
                           data.get("customerAccessTokenDelete").has("deletedAccessToken");
                });
    }

    public Mono<StorefrontCustomer> getCustomer(String shop, String storefrontAccessToken, String customerAccessToken) {
        String query = """
            query getCustomer($customerAccessToken: String!) {
                customer(customerAccessToken: $customerAccessToken) {
                    id
                    email
                    firstName
                    lastName
                    displayName
                    phone
                    acceptsMarketing
                    createdAt
                    updatedAt
                    numberOfOrders
                    tags
                    defaultAddress {
                        id address1 address2 city company country countryCodeV2
                        firstName lastName name phone province provinceCode zip
                    }
                    addresses(first: 10) {
                        edges {
                            node {
                                id address1 address2 city company country countryCodeV2
                                firstName lastName name phone province provinceCode zip
                            }
                        }
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("customerAccessToken", customerAccessToken);

        return storefrontClient.query(shop, storefrontAccessToken, query, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("customer") && !data.get("customer").isNull()) {
                            return objectMapper.treeToValue(data.get("customer"), StorefrontCustomer.class);
                        }
                        return null;
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse customer response", e);
                    }
                });
    }

    public Mono<StorefrontCustomer> createCustomer(String shop, String storefrontAccessToken,
            String email, String password, String firstName, String lastName, String phone, Boolean acceptsMarketing) {
        String mutation = """
            mutation customerCreate($input: CustomerCreateInput!) {
                customerCreate(input: $input) {
                    customer {
                        id email firstName lastName displayName phone acceptsMarketing createdAt
                    }
                    customerUserErrors { field message code }
                }
            }
            """;

        Map<String, Object> input = new HashMap<>();
        input.put("email", email);
        input.put("password", password);
        if (firstName != null) input.put("firstName", firstName);
        if (lastName != null) input.put("lastName", lastName);
        if (phone != null) input.put("phone", phone);
        if (acceptsMarketing != null) input.put("acceptsMarketing", acceptsMarketing);

        Map<String, Object> variables = new HashMap<>();
        variables.put("input", input);

        return storefrontClient.mutate(shop, storefrontAccessToken, mutation, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("customerCreate")) {
                            JsonNode result = data.get("customerCreate");
                            if (result.has("customer") && !result.get("customer").isNull()) {
                                return objectMapper.treeToValue(result.get("customer"), StorefrontCustomer.class);
                            }
                        }
                        return null;
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse customer create response", e);
                    }
                });
    }

    public Mono<StorefrontCustomer> updateCustomer(String shop, String storefrontAccessToken,
            String customerAccessToken, String email, String firstName, String lastName, String phone, Boolean acceptsMarketing) {
        String mutation = """
            mutation customerUpdate($customerAccessToken: String!, $customer: CustomerUpdateInput!) {
                customerUpdate(customerAccessToken: $customerAccessToken, customer: $customer) {
                    customer {
                        id email firstName lastName displayName phone acceptsMarketing updatedAt
                    }
                    customerUserErrors { field message code }
                }
            }
            """;

        Map<String, Object> customer = new HashMap<>();
        if (email != null) customer.put("email", email);
        if (firstName != null) customer.put("firstName", firstName);
        if (lastName != null) customer.put("lastName", lastName);
        if (phone != null) customer.put("phone", phone);
        if (acceptsMarketing != null) customer.put("acceptsMarketing", acceptsMarketing);

        Map<String, Object> variables = new HashMap<>();
        variables.put("customerAccessToken", customerAccessToken);
        variables.put("customer", customer);

        return storefrontClient.mutate(shop, storefrontAccessToken, mutation, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("customerUpdate")) {
                            JsonNode result = data.get("customerUpdate");
                            if (result.has("customer") && !result.get("customer").isNull()) {
                                return objectMapper.treeToValue(result.get("customer"), StorefrontCustomer.class);
                            }
                        }
                        return null;
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse customer update response", e);
                    }
                });
    }

    public Mono<Boolean> recoverPassword(String shop, String storefrontAccessToken, String email) {
        String mutation = """
            mutation customerRecover($email: String!) {
                customerRecover(email: $email) {
                    customerUserErrors { field message code }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("email", email);

        return storefrontClient.mutate(shop, storefrontAccessToken, mutation, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    if (data != null && data.has("customerRecover")) {
                        JsonNode errors = data.get("customerRecover").get("customerUserErrors");
                        return !errors.elements().hasNext();
                    }
                    return false;
                });
    }

    public Mono<MailingAddress> createAddress(String shop, String storefrontAccessToken,
            String customerAccessToken, MailingAddressInput address) {
        String mutation = """
            mutation customerAddressCreate($customerAccessToken: String!, $address: MailingAddressInput!) {
                customerAddressCreate(customerAccessToken: $customerAccessToken, address: $address) {
                    customerAddress {
                        id address1 address2 city company country countryCodeV2
                        firstName lastName name phone province provinceCode zip
                    }
                    customerUserErrors { field message code }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("customerAccessToken", customerAccessToken);
        variables.put("address", objectMapper.convertValue(address, Map.class));

        return storefrontClient.mutate(shop, storefrontAccessToken, mutation, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("customerAddressCreate")) {
                            JsonNode result = data.get("customerAddressCreate");
                            if (result.has("customerAddress") && !result.get("customerAddress").isNull()) {
                                return objectMapper.treeToValue(result.get("customerAddress"), MailingAddress.class);
                            }
                        }
                        return null;
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse customer address create response", e);
                    }
                });
    }

    public Mono<Boolean> deleteAddress(String shop, String storefrontAccessToken,
            String customerAccessToken, String addressId) {
        String mutation = """
            mutation customerAddressDelete($customerAccessToken: String!, $id: ID!) {
                customerAddressDelete(customerAccessToken: $customerAccessToken, id: $id) {
                    deletedCustomerAddressId
                    customerUserErrors { field message code }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("customerAccessToken", customerAccessToken);
        variables.put("id", addressId);

        return storefrontClient.mutate(shop, storefrontAccessToken, mutation, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    return data != null && data.has("customerAddressDelete") &&
                           data.get("customerAddressDelete").has("deletedCustomerAddressId");
                });
    }
}
