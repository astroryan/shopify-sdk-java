package io.github.astroryan.commerce.shopify.service.b2b;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.b2b.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

/**
 * Service for managing Shopify B2B companies.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CompanyService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    /**
     * Retrieves a single company by ID.
     */
    public Mono<Company> getCompany(String shop, String accessToken, String companyId) {
        String query = """
            query getCompany($id: ID!) {
                company(id: $id) {
                    id
                    name
                    externalId
                    note
                    contactsCount { count precision }
                    locationsCount { count precision }
                    ordersCount { count precision }
                    createdAt
                    updatedAt
                    mainContact {
                        id
                        customer { id email }
                        isMainContact
                        title
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", companyId);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(this::extractCompanyFromResponse);
    }

    /**
     * Retrieves a list of companies with pagination.
     */
    public Mono<CompanyConnection> getCompanies(String shop, String accessToken, Integer first, String after, String query) {
        String graphQLQuery = """
            query getCompanies($first: Int!, $after: String, $query: String) {
                companies(first: $first, after: $after, query: $query) {
                    edges {
                        node {
                            id
                            name
                            externalId
                            note
                            contactsCount { count precision }
                            locationsCount { count precision }
                            createdAt
                            updatedAt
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
        if (after != null) variables.put("after", after);
        if (query != null) variables.put("query", query);

        return graphQLClient.query(shop, accessToken, graphQLQuery, variables)
                .map(this::extractCompanyConnectionFromResponse);
    }

    /**
     * Creates a new company.
     */
    public Mono<Company> createCompany(String shop, String accessToken, CompanyInput input) {
        String mutation = """
            mutation companyCreate($input: CompanyCreateInput!) {
                companyCreate(input: $input) {
                    company {
                        id
                        name
                        externalId
                        note
                        createdAt
                        updatedAt
                    }
                    userErrors {
                        field
                        message
                    }
                }
            }
            """;

        Map<String, Object> companyInput = new HashMap<>();
        companyInput.put("company", objectMapper.convertValue(input, Map.class));

        Map<String, Object> variables = new HashMap<>();
        variables.put("input", companyInput);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractCompanyFromMutationResponse(response, "companyCreate"));
    }

    /**
     * Updates an existing company.
     */
    public Mono<Company> updateCompany(String shop, String accessToken, String companyId, CompanyInput input) {
        String mutation = """
            mutation companyUpdate($companyId: ID!, $input: CompanyInput!) {
                companyUpdate(companyId: $companyId, input: $input) {
                    company {
                        id
                        name
                        externalId
                        note
                        createdAt
                        updatedAt
                    }
                    userErrors {
                        field
                        message
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("companyId", companyId);
        variables.put("input", objectMapper.convertValue(input, Map.class));

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractCompanyFromMutationResponse(response, "companyUpdate"));
    }

    /**
     * Deletes a company.
     */
    public Mono<String> deleteCompany(String shop, String accessToken, String companyId) {
        String mutation = """
            mutation companyDelete($id: ID!) {
                companyDelete(id: $id) {
                    deletedCompanyId
                    userErrors {
                        field
                        message
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", companyId);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(this::extractDeletedCompanyIdFromResponse);
    }

    /**
     * Retrieves company locations.
     */
    public Mono<CompanyLocationConnection> getCompanyLocations(String shop, String accessToken, String companyId, Integer first, String after) {
        String query = """
            query getCompanyLocations($companyId: ID!, $first: Int!, $after: String) {
                company(id: $companyId) {
                    locations(first: $first, after: $after) {
                        edges {
                            node {
                                id
                                name
                                externalId
                                locale
                                phone
                                note
                                ordersCount { count precision }
                                createdAt
                                updatedAt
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
        variables.put("companyId", companyId);
        variables.put("first", first != null ? first : 10);
        if (after != null) variables.put("after", after);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(this::extractCompanyLocationConnectionFromResponse);
    }

    /**
     * Retrieves company contacts.
     */
    public Mono<CompanyContactConnection> getCompanyContacts(String shop, String accessToken, String companyId, Integer first, String after) {
        String query = """
            query getCompanyContacts($companyId: ID!, $first: Int!, $after: String) {
                company(id: $companyId) {
                    contacts(first: $first, after: $after) {
                        edges {
                            node {
                                id
                                customer { id email firstName lastName }
                                isMainContact
                                title
                                locale
                                createdAt
                                updatedAt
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
        variables.put("companyId", companyId);
        variables.put("first", first != null ? first : 10);
        if (after != null) variables.put("after", after);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(this::extractCompanyContactConnectionFromResponse);
    }

    private Company extractCompanyFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("company")) {
                JsonNode companyNode = data.get("company");
                if (!companyNode.isNull()) {
                    return objectMapper.treeToValue(companyNode, Company.class);
                }
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting company from response", e);
            throw new ShopifyApiException("Failed to parse company response", e);
        }
    }

    private CompanyConnection extractCompanyConnectionFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("companies")) {
                return objectMapper.treeToValue(data.get("companies"), CompanyConnection.class);
            }
            return new CompanyConnection();
        } catch (Exception e) {
            log.error("Error extracting companies from response", e);
            throw new ShopifyApiException("Failed to parse companies response", e);
        }
    }

    private Company extractCompanyFromMutationResponse(GraphQLResponse response, String mutationName) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(mutationName)) {
                JsonNode mutationNode = data.get(mutationName);
                checkUserErrors(mutationNode, "Company mutation failed");
                if (mutationNode.has("company")) {
                    JsonNode companyNode = mutationNode.get("company");
                    if (!companyNode.isNull()) {
                        return objectMapper.treeToValue(companyNode, Company.class);
                    }
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error extracting company from mutation response", e);
            throw new ShopifyApiException("Failed to parse company mutation response", e);
        }
    }

    private String extractDeletedCompanyIdFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("companyDelete")) {
                JsonNode mutationNode = data.get("companyDelete");
                checkUserErrors(mutationNode, "Company deletion failed");
                if (mutationNode.has("deletedCompanyId")) {
                    return mutationNode.get("deletedCompanyId").asText();
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ShopifyApiException("Failed to parse company delete response", e);
        }
    }

    private CompanyLocationConnection extractCompanyLocationConnectionFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("company")) {
                JsonNode companyNode = data.get("company");
                if (!companyNode.isNull() && companyNode.has("locations")) {
                    return objectMapper.treeToValue(companyNode.get("locations"), CompanyLocationConnection.class);
                }
            }
            return new CompanyLocationConnection();
        } catch (Exception e) {
            log.error("Error extracting company locations from response", e);
            throw new ShopifyApiException("Failed to parse company locations response", e);
        }
    }

    private CompanyContactConnection extractCompanyContactConnectionFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("company")) {
                JsonNode companyNode = data.get("company");
                if (!companyNode.isNull() && companyNode.has("contacts")) {
                    return objectMapper.treeToValue(companyNode.get("contacts"), CompanyContactConnection.class);
                }
            }
            return new CompanyContactConnection();
        } catch (Exception e) {
            log.error("Error extracting company contacts from response", e);
            throw new ShopifyApiException("Failed to parse company contacts response", e);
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
