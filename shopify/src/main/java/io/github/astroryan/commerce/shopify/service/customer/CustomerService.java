package io.github.astroryan.commerce.shopify.service.customer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.common.ID;
import io.github.astroryan.commerce.shopify.model.customer.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

/**
 * Service for managing Shopify customers.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CustomerService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    /**
     * Retrieves a single customer by ID.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param customerId  the customer ID
     * @return Mono of Customer
     */
    public Mono<Customer> getCustomer(String shop, String accessToken, String customerId) {
        String query = """
            query getCustomer($id: ID!) {
                customer(id: $id) {
                    id
                    firstName
                    lastName
                    email
                    phone
                    note
                    state
                    emailMarketingConsent {
                        marketingState
                        marketingOptInLevel
                        consentUpdatedAt
                    }
                    smsMarketingConsent {
                        marketingState
                        marketingOptInLevel
                        consentUpdatedAt
                        consentCollectedFrom
                    }
                    taxExempt
                    taxExemptions
                    tags
                    amountSpent {
                        amount
                        currencyCode
                    }
                    numberOfOrders
                    defaultEmailAddress {
                        emailAddress
                        marketingState
                        marketingOptInLevel
                        marketingUpdatedAt
                        marketingUnsubscribeUrl
                        validFormat
                    }
                    defaultPhoneNumber {
                        phoneNumber
                        marketingState
                        marketingOptInLevel
                        marketingCollectedFrom
                        marketingUpdatedAt
                    }
                    defaultAddress {
                        id
                        address1
                        address2
                        city
                        company
                        country
                        countryCode
                        firstName
                        lastName
                        phone
                        province
                        provinceCode
                        zip
                    }
                    addresses {
                        id
                        address1
                        address2
                        city
                        company
                        country
                        countryCode
                        firstName
                        lastName
                        phone
                        province
                        provinceCode
                        zip
                    }
                    canDelete
                    createdAt
                    updatedAt
                    verifiedEmail
                    locale
                    displayName
                    image {
                        url
                        altText
                    }
                    lastOrder {
                        id
                        name
                        createdAt
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", customerId);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(this::extractCustomerFromResponse);
    }

    /**
     * Retrieves a list of customers with pagination.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param first       the number of customers to retrieve
     * @param after       the cursor for pagination
     * @param query       the search query (optional)
     * @return Mono of CustomerConnection
     */
    public Mono<CustomerConnection> getCustomers(String shop, String accessToken, Integer first, String after, String query) {
        String graphQLQuery = """
            query getCustomers($first: Int!, $after: String, $query: String) {
                customers(first: $first, after: $after, query: $query) {
                    edges {
                        node {
                            id
                            firstName
                            lastName
                            email
                            phone
                            note
                            state
                            taxExempt
                            tags
                            numberOfOrders
                            canDelete
                            createdAt
                            updatedAt
                            verifiedEmail
                            locale
                            displayName
                        }
                        cursor
                    }
                    pageInfo {
                        hasNextPage
                        hasPreviousPage
                        startCursor
                        endCursor
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first != null ? first : 10);
        if (after != null) {
            variables.put("after", after);
        }
        if (query != null) {
            variables.put("query", query);
        }

        return graphQLClient.query(shop, accessToken, graphQLQuery, variables)
                .map(this::extractCustomerConnectionFromResponse);
    }

    /**
     * Creates a new customer.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param input       the customer input
     * @return Mono of Customer
     */
    public Mono<Customer> createCustomer(String shop, String accessToken, CustomerInput input) {
        String mutation = """
            mutation customerCreate($input: CustomerInput!) {
                customerCreate(input: $input) {
                    customer {
                        id
                        firstName
                        lastName
                        email
                        phone
                        defaultEmailAddress { emailAddress }
                        defaultPhoneNumber { phoneNumber }
                        note
                        state
                        taxExempt
                        tags
                        createdAt
                        updatedAt
                        verifiedEmail
                        locale
                        displayName
                    }
                    userErrors {
                        field
                        message
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("input", objectMapper.convertValue(input, Map.class));

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractCustomerFromMutationResponse(response, "customerCreate"));
    }

    /**
     * Updates an existing customer.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param customerId  the customer ID
     * @param input       the customer input
     * @return Mono of Customer
     */
    public Mono<Customer> updateCustomer(String shop, String accessToken, String customerId, CustomerInput input) {
        String mutation = """
            mutation customerUpdate($input: CustomerInput!) {
                customerUpdate(input: $input) {
                    customer {
                        id
                        firstName
                        lastName
                        email
                        phone
                        defaultEmailAddress { emailAddress }
                        defaultPhoneNumber { phoneNumber }
                        note
                        state
                        taxExempt
                        tags
                        createdAt
                        updatedAt
                        verifiedEmail
                        locale
                        displayName
                    }
                    userErrors {
                        field
                        message
                    }
                }
            }
            """;

        Map<String, Object> inputMap = objectMapper.convertValue(input, Map.class);
        inputMap.put("id", customerId);

        Map<String, Object> variables = new HashMap<>();
        variables.put("input", inputMap);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractCustomerFromMutationResponse(response, "customerUpdate"));
    }

    /**
     * Deletes a customer.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param customerId  the customer ID
     * @return Mono of String (deleted customer ID)
     */
    public Mono<String> deleteCustomer(String shop, String accessToken, String customerId) {
        String mutation = """
            mutation customerDelete($input: CustomerDeleteInput!) {
                customerDelete(input: $input) {
                    deletedCustomerId
                    userErrors {
                        field
                        message
                    }
                }
            }
            """;

        Map<String, Object> input = new HashMap<>();
        input.put("id", customerId);

        Map<String, Object> variables = new HashMap<>();
        variables.put("input", input);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(this::extractDeletedCustomerIdFromResponse);
    }

    /**
     * Merges two customers into one.
     *
     * @param shop             the shop domain
     * @param accessToken      the access token
     * @param customerOneId    the first customer ID (will be merged into customerTwo)
     * @param customerTwoId    the second customer ID (the resulting customer)
     * @return Mono of CustomerMergeResult; the merge runs as a job, so the resulting customer holds its ID only
     */
    public Mono<CustomerMergeResult> mergeCustomers(String shop, String accessToken, String customerOneId, String customerTwoId) {
        String mutation = """
            mutation customerMerge($customerOneId: ID!, $customerTwoId: ID!) {
                customerMerge(customerOneId: $customerOneId, customerTwoId: $customerTwoId) {
                    resultingCustomerId
                    job {
                        id
                        done
                    }
                    userErrors {
                        code
                        field
                        message
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("customerOneId", customerOneId);
        variables.put("customerTwoId", customerTwoId);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(this::extractCustomerMergeResultFromResponse);
    }

    /**
     * Retrieves customer segments.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param first       the number of segments to retrieve
     * @param after       the cursor for pagination
     * @return Mono of CustomerSegmentConnection
     */
    public Mono<CustomerSegmentConnection> getCustomerSegments(String shop, String accessToken, Integer first, String after) {
        String query = """
            query getCustomerSegments($first: Int!, $after: String) {
                segments(first: $first, after: $after) {
                    edges {
                        node {
                            id
                            name
                            query
                            createdAt
                            lastEditDate
                        }
                        cursor
                    }
                    pageInfo {
                        hasNextPage
                        hasPreviousPage
                        startCursor
                        endCursor
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first != null ? first : 10);
        if (after != null) {
            variables.put("after", after);
        }

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(this::extractCustomerSegmentConnectionFromResponse);
    }

    /**
     * Creates an address for a customer.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param customerId  the customer ID
     * @param address     the address input
     * @return Mono of CustomerAddress
     */
    public Mono<CustomerAddress> createCustomerAddress(String shop, String accessToken, String customerId, MailingAddressInput address) {
        String mutation = """
            mutation customerAddressCreate($customerId: ID!, $address: MailingAddressInput!) {
                customerAddressCreate(customerId: $customerId, address: $address) {
                    address {
                        id
                        address1
                        address2
                        city
                        company
                        country
                        countryCode
                        firstName
                        lastName
                        phone
                        province
                        provinceCode
                        zip
                    }
                    userErrors {
                        field
                        message
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("customerId", customerId);
        variables.put("address", objectMapper.convertValue(address, Map.class));

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(this::extractCustomerAddressFromResponse);
    }

    /**
     * Updates a customer address.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param addressId   the address ID
     * @param address     the address input
     * @return Mono of CustomerAddress
     * @deprecated customerAddressUpdate requires the customer ID, which cannot be derived from the address ID.
     *             Use {@link #updateCustomerAddress(String, String, String, String, MailingAddressInput)}.
     *             This method fails without calling Shopify.
     */
    @Deprecated
    public Mono<CustomerAddress> updateCustomerAddress(String shop, String accessToken, String addressId, MailingAddressInput address) {
        return Mono.error(new UnsupportedOperationException(
                "customerAddressUpdate requires the customer ID; use updateCustomerAddress(shop, accessToken, customerId, addressId, address)"));
    }

    /**
     * Updates a customer address.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param customerId  the customer ID
     * @param addressId   the address ID
     * @param address     the address input
     * @return Mono of CustomerAddress
     */
    public Mono<CustomerAddress> updateCustomerAddress(String shop, String accessToken, String customerId, String addressId, MailingAddressInput address) {
        String mutation = """
            mutation customerAddressUpdate($customerId: ID!, $addressId: ID!, $address: MailingAddressInput!) {
                customerAddressUpdate(customerId: $customerId, addressId: $addressId, address: $address) {
                    address {
                        id
                        address1
                        address2
                        city
                        company
                        country
                        countryCode
                        firstName
                        lastName
                        phone
                        province
                        provinceCode
                        zip
                    }
                    userErrors {
                        field
                        message
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("customerId", customerId);
        variables.put("addressId", addressId);
        variables.put("address", objectMapper.convertValue(address, Map.class));

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(this::extractCustomerAddressFromUpdateResponse);
    }

    /**
     * Deletes a customer address.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param addressId   the address ID
     * @return Mono of String (deleted address ID)
     * @deprecated customerAddressDelete requires the customer ID, which cannot be derived from the address ID.
     *             Use {@link #deleteCustomerAddress(String, String, String, String)}.
     *             This method fails without calling Shopify.
     */
    @Deprecated
    public Mono<String> deleteCustomerAddress(String shop, String accessToken, String addressId) {
        return Mono.error(new UnsupportedOperationException(
                "customerAddressDelete requires the customer ID; use deleteCustomerAddress(shop, accessToken, customerId, addressId)"));
    }

    /**
     * Deletes a customer address.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param customerId  the customer ID
     * @param addressId   the address ID
     * @return Mono of String (deleted address ID)
     */
    public Mono<String> deleteCustomerAddress(String shop, String accessToken, String customerId, String addressId) {
        String mutation = """
            mutation customerAddressDelete($customerId: ID!, $addressId: ID!) {
                customerAddressDelete(customerId: $customerId, addressId: $addressId) {
                    deletedAddressId
                    userErrors {
                        field
                        message
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("customerId", customerId);
        variables.put("addressId", addressId);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(this::extractDeletedAddressIdFromResponse);
    }

    /**
     * Gets customer payment methods.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param customerId  the customer ID
     * @param first       the number of payment methods to retrieve
     * @return Mono of CustomerPaymentMethodConnection
     */
    public Mono<CustomerPaymentMethodConnection> getCustomerPaymentMethods(String shop, String accessToken, String customerId, Integer first) {
        String query = """
            query getCustomerPaymentMethods($customerId: ID!, $first: Int!) {
                customer(id: $customerId) {
                    paymentMethods(first: $first) {
                        edges {
                            node {
                                id
                                instrument {
                                    __typename
                                    ... on CustomerCreditCard {
                                        brand
                                        lastDigits
                                        expiryMonth
                                        expiryYear
                                        name
                                    }
                                    ... on CustomerPaypalBillingAgreement {
                                        paypalAccountEmail
                                    }
                                }
                            }
                            cursor
                        }
                        pageInfo {
                            hasNextPage
                            hasPreviousPage
                            startCursor
                            endCursor
                        }
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("customerId", customerId);
        variables.put("first", first != null ? first : 10);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(this::extractPaymentMethodsFromResponse);
    }

    /**
     * Revokes a customer payment method.
     *
     * @param shop            the shop domain
     * @param accessToken     the access token
     * @param paymentMethodId the payment method ID
     * @return Mono of String (revoked payment method ID)
     */
    public Mono<String> revokeCustomerPaymentMethod(String shop, String accessToken, String paymentMethodId) {
        String mutation = """
            mutation customerPaymentMethodRevoke($customerPaymentMethodId: ID!) {
                customerPaymentMethodRevoke(customerPaymentMethodId: $customerPaymentMethodId) {
                    revokedCustomerPaymentMethodId
                    userErrors {
                        field
                        message
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("customerPaymentMethodId", paymentMethodId);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(this::extractRevokedPaymentMethodIdFromResponse);
    }

    // Private extraction methods

    private Customer extractCustomerFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("customer")) {
                JsonNode customerNode = data.get("customer");
                if (!customerNode.isNull()) {
                    return objectMapper.treeToValue(customerNode, Customer.class);
                }
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting customer from response", e);
            throw new ShopifyApiException("Failed to parse customer response", e);
        }
    }

    private CustomerConnection extractCustomerConnectionFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("customers")) {
                JsonNode customersNode = data.get("customers");
                return objectMapper.treeToValue(customersNode, CustomerConnection.class);
            }
            return new CustomerConnection();
        } catch (Exception e) {
            log.error("Error extracting customer connection from response", e);
            throw new ShopifyApiException("Failed to parse customers response", e);
        }
    }

    private Customer extractCustomerFromMutationResponse(GraphQLResponse response, String mutationName) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(mutationName)) {
                JsonNode mutationNode = data.get(mutationName);
                checkUserErrors(mutationNode, "Customer mutation failed");
                if (mutationNode.has("customer")) {
                    JsonNode customerNode = mutationNode.get("customer");
                    if (!customerNode.isNull()) {
                        return objectMapper.treeToValue(customerNode, Customer.class);
                    }
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error extracting customer from mutation response", e);
            throw new ShopifyApiException("Failed to parse customer mutation response", e);
        }
    }

    private String extractDeletedCustomerIdFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("customerDelete")) {
                JsonNode mutationNode = data.get("customerDelete");
                checkUserErrors(mutationNode, "Customer deletion failed");
                if (mutationNode.has("deletedCustomerId")) {
                    return mutationNode.get("deletedCustomerId").asText();
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error extracting deleted customer ID from response", e);
            throw new ShopifyApiException("Failed to parse customer delete response", e);
        }
    }

    private CustomerMergeResult extractCustomerMergeResultFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("customerMerge")) {
                ObjectNode mergeNode = data.get("customerMerge").deepCopy();
                JsonNode resultingCustomerId = mergeNode.remove("resultingCustomerId");
                CustomerMergeResult result = objectMapper.treeToValue(mergeNode, CustomerMergeResult.class);
                if (resultingCustomerId != null && !resultingCustomerId.isNull()) {
                    Customer resultingCustomer = new Customer();
                    resultingCustomer.setId(ID.of(resultingCustomerId.asText()));
                    result.setResultingCustomer(resultingCustomer);
                }
                return result;
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting customer merge result from response", e);
            throw new ShopifyApiException("Failed to parse customer merge response", e);
        }
    }

    private CustomerSegmentConnection extractCustomerSegmentConnectionFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("segments")) {
                JsonNode segmentsNode = data.get("segments");
                return objectMapper.treeToValue(segmentsNode, CustomerSegmentConnection.class);
            }
            return new CustomerSegmentConnection();
        } catch (Exception e) {
            log.error("Error extracting customer segments from response", e);
            throw new ShopifyApiException("Failed to parse customer segments response", e);
        }
    }

    private CustomerAddress extractCustomerAddressFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("customerAddressCreate")) {
                JsonNode mutationNode = data.get("customerAddressCreate");
                checkUserErrors(mutationNode, "Customer address creation failed");
                if (mutationNode.has("address")) {
                    JsonNode addressNode = mutationNode.get("address");
                    if (!addressNode.isNull()) {
                        return objectMapper.treeToValue(addressNode, CustomerAddress.class);
                    }
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error extracting customer address from response", e);
            throw new ShopifyApiException("Failed to parse customer address response", e);
        }
    }

    private CustomerAddress extractCustomerAddressFromUpdateResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("customerAddressUpdate")) {
                JsonNode mutationNode = data.get("customerAddressUpdate");
                checkUserErrors(mutationNode, "Customer address update failed");
                if (mutationNode.has("address")) {
                    JsonNode addressNode = mutationNode.get("address");
                    if (!addressNode.isNull()) {
                        return objectMapper.treeToValue(addressNode, CustomerAddress.class);
                    }
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error extracting customer address from update response", e);
            throw new ShopifyApiException("Failed to parse customer address update response", e);
        }
    }

    private String extractDeletedAddressIdFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("customerAddressDelete")) {
                JsonNode mutationNode = data.get("customerAddressDelete");
                checkUserErrors(mutationNode, "Customer address deletion failed");
                if (mutationNode.has("deletedAddressId")) {
                    return mutationNode.get("deletedAddressId").asText();
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error extracting deleted address ID from response", e);
            throw new ShopifyApiException("Failed to parse customer address delete response", e);
        }
    }

    private CustomerPaymentMethodConnection extractPaymentMethodsFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("customer")) {
                JsonNode customerNode = data.get("customer");
                if (!customerNode.isNull() && customerNode.has("paymentMethods")) {
                    JsonNode paymentMethodsNode = customerNode.get("paymentMethods");
                    return objectMapper.treeToValue(paymentMethodsNode, CustomerPaymentMethodConnection.class);
                }
            }
            return new CustomerPaymentMethodConnection();
        } catch (Exception e) {
            log.error("Error extracting payment methods from response", e);
            throw new ShopifyApiException("Failed to parse payment methods response", e);
        }
    }

    private String extractRevokedPaymentMethodIdFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("customerPaymentMethodRevoke")) {
                JsonNode mutationNode = data.get("customerPaymentMethodRevoke");
                checkUserErrors(mutationNode, "Payment method revocation failed");
                if (mutationNode.has("revokedCustomerPaymentMethodId")) {
                    return mutationNode.get("revokedCustomerPaymentMethodId").asText();
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error extracting revoked payment method ID from response", e);
            throw new ShopifyApiException("Failed to parse payment method revoke response", e);
        }
    }

    private void checkUserErrors(JsonNode mutationNode, String errorPrefix) {
        if (mutationNode.has("userErrors")) {
            JsonNode userErrors = mutationNode.get("userErrors");
            if (userErrors.isArray() && userErrors.size() > 0) {
                StringBuilder errorMessage = new StringBuilder(errorPrefix + ": ");
                for (JsonNode error : userErrors) {
                    String field = error.has("field") ? error.get("field").asText() : "unknown";
                    String message = error.has("message") ? error.get("message").asText() : "unknown error";
                    errorMessage.append(String.format("[%s: %s] ", field, message));
                }
                throw new ShopifyApiException(errorMessage.toString());
            }
        }
    }
}
