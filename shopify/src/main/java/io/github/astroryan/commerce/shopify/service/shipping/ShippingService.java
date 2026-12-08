package io.github.astroryan.commerce.shopify.service.shipping;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.shipping.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

/**
 * Service for managing Shopify shipping and delivery operations.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ShippingService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    /**
     * Retrieves all carrier services.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param first       the number of carrier services to retrieve
     * @param after       the cursor for pagination
     * @return Mono of CarrierServiceConnection
     */
    public Mono<CarrierServiceConnection> getCarrierServices(String shop, String accessToken, Integer first, String after) {
        String query = """
            query getCarrierServices($first: Int!, $after: String) {
                carrierServices(first: $first, after: $after) {
                    edges {
                        node {
                            id
                            name
                            active
                            callbackUrl
                            supportsServiceDiscovery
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
                .map(this::extractCarrierServiceConnectionFromResponse);
    }

    /**
     * Retrieves a single delivery profile by ID.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param profileId   the profile ID
     * @return Mono of DeliveryProfile
     */
    public Mono<DeliveryProfile> getDeliveryProfile(String shop, String accessToken, String profileId) {
        String query = """
            query getDeliveryProfile($id: ID!) {
                deliveryProfile(id: $id) {
                    id
                    name
                    default
                    productVariantsCount { count precision }
                    profileLocationGroups {
                        locationGroup {
                            id
                            locations(first: 10) {
                                nodes {
                                    id
                                    name
                                    address {
                                        address1
                                        city
                                        country
                                    }
                                }
                            }
                        }
                        locationGroupZones(first: 20) {
                            edges {
                                node {
                                    zone {
                                        id
                                        name
                                        countries {
                                            id
                                            name
                                            code {
                                                countryCode
                                                restOfWorld
                                            }
                                        }
                                    }
                                    methodDefinitions(first: 20) {
                                        edges {
                                            node {
                                                id
                                                name
                                                active
                                                description
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", profileId);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(this::extractDeliveryProfileFromResponse);
    }

    /**
     * Retrieves all delivery profiles.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param first       the number of profiles to retrieve
     * @param after       the cursor for pagination
     * @return Mono of DeliveryProfileConnection
     */
    public Mono<DeliveryProfileConnection> getDeliveryProfiles(String shop, String accessToken, Integer first, String after) {
        String query = """
            query getDeliveryProfiles($first: Int!, $after: String) {
                deliveryProfiles(first: $first, after: $after) {
                    edges {
                        node {
                            id
                            name
                            default
                            productVariantsCount { count precision }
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
                .map(this::extractDeliveryProfileConnectionFromResponse);
    }

    /**
     * Creates a carrier service.
     *
     * @param shop           the shop domain
     * @param accessToken    the access token
     * @param name           the name of the carrier service
     * @param callbackUrl    the callback URL
     * @param active         whether the service is active
     * @return Mono of CarrierService
     */
    public Mono<CarrierService> createCarrierService(String shop, String accessToken, String name, String callbackUrl, Boolean active) {
        String mutation = """
            mutation carrierServiceCreate($input: DeliveryCarrierServiceCreateInput!) {
                carrierServiceCreate(input: $input) {
                    carrierService {
                        id
                        name
                        active
                        callbackUrl
                        supportsServiceDiscovery
                    }
                    userErrors {
                        field
                        message
                    }
                }
            }
            """;

        // active and supportsServiceDiscovery are required by DeliveryCarrierServiceCreateInput
        Map<String, Object> input = new HashMap<>();
        input.put("name", name);
        input.put("callbackUrl", callbackUrl);
        input.put("active", active != null ? active : true);
        input.put("supportsServiceDiscovery", true);

        Map<String, Object> variables = new HashMap<>();
        variables.put("input", input);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractCarrierServiceFromMutationResponse(response, "carrierServiceCreate"));
    }

    /**
     * Updates a carrier service.
     *
     * @param shop           the shop domain
     * @param accessToken    the access token
     * @param carrierId      the carrier service ID
     * @param name           the new name (optional)
     * @param callbackUrl    the new callback URL (optional)
     * @param active         whether the service is active (optional)
     * @return Mono of CarrierService
     */
    public Mono<CarrierService> updateCarrierService(String shop, String accessToken, String carrierId, String name, String callbackUrl, Boolean active) {
        String mutation = """
            mutation carrierServiceUpdate($input: DeliveryCarrierServiceUpdateInput!) {
                carrierServiceUpdate(input: $input) {
                    carrierService {
                        id
                        name
                        active
                        callbackUrl
                        supportsServiceDiscovery
                    }
                    userErrors {
                        field
                        message
                    }
                }
            }
            """;

        Map<String, Object> input = new HashMap<>();
        input.put("id", carrierId);
        if (name != null) {
            input.put("name", name);
        }
        if (callbackUrl != null) {
            input.put("callbackUrl", callbackUrl);
        }
        if (active != null) {
            input.put("active", active);
        }

        Map<String, Object> variables = new HashMap<>();
        variables.put("input", input);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractCarrierServiceFromMutationResponse(response, "carrierServiceUpdate"));
    }

    /**
     * Deletes a carrier service.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param carrierId   the carrier service ID
     * @return Mono of String (deleted carrier service ID)
     */
    public Mono<String> deleteCarrierService(String shop, String accessToken, String carrierId) {
        String mutation = """
            mutation carrierServiceDelete($id: ID!) {
                carrierServiceDelete(id: $id) {
                    deletedId
                    userErrors {
                        field
                        message
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", carrierId);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(this::extractDeletedCarrierServiceIdFromResponse);
    }

    private CarrierServiceConnection extractCarrierServiceConnectionFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("carrierServices")) {
                JsonNode carriersNode = data.get("carrierServices");
                return objectMapper.treeToValue(carriersNode, CarrierServiceConnection.class);
            }
            return new CarrierServiceConnection();
        } catch (Exception e) {
            log.error("Error extracting carrier services from response", e);
            throw new ShopifyApiException("Failed to parse carrier services response", e);
        }
    }

    private DeliveryProfile extractDeliveryProfileFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("deliveryProfile")) {
                JsonNode profileNode = data.get("deliveryProfile");
                if (!profileNode.isNull()) {
                    return objectMapper.treeToValue(profileNode, DeliveryProfile.class);
                }
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting delivery profile from response", e);
            throw new ShopifyApiException("Failed to parse delivery profile response", e);
        }
    }

    private DeliveryProfileConnection extractDeliveryProfileConnectionFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("deliveryProfiles")) {
                JsonNode profilesNode = data.get("deliveryProfiles");
                return objectMapper.treeToValue(profilesNode, DeliveryProfileConnection.class);
            }
            return new DeliveryProfileConnection();
        } catch (Exception e) {
            log.error("Error extracting delivery profiles from response", e);
            throw new ShopifyApiException("Failed to parse delivery profiles response", e);
        }
    }

    private CarrierService extractCarrierServiceFromMutationResponse(GraphQLResponse response, String mutationName) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(mutationName)) {
                JsonNode mutationNode = data.get(mutationName);
                checkUserErrors(mutationNode, "Carrier service mutation failed");
                if (mutationNode.has("carrierService")) {
                    JsonNode carrierNode = mutationNode.get("carrierService");
                    if (!carrierNode.isNull()) {
                        return objectMapper.treeToValue(carrierNode, CarrierService.class);
                    }
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error extracting carrier service from mutation response", e);
            throw new ShopifyApiException("Failed to parse carrier service mutation response", e);
        }
    }

    private String extractDeletedCarrierServiceIdFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("carrierServiceDelete")) {
                JsonNode mutationNode = data.get("carrierServiceDelete");
                checkUserErrors(mutationNode, "Carrier service deletion failed");
                if (mutationNode.has("deletedId")) {
                    return mutationNode.get("deletedId").asText();
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error extracting deleted carrier service ID from response", e);
            throw new ShopifyApiException("Failed to parse carrier service delete response", e);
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
