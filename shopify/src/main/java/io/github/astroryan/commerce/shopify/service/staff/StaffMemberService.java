package io.github.astroryan.commerce.shopify.service.staff;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.staff.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class StaffMemberService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    private static final String STAFF_FIELDS = "id email firstName lastName active isShopOwner locale avatar { url altText }";

    public Mono<StaffMember> getStaffMember(String shop, String accessToken, String id) {
        String query = "query getStaffMember($id: ID!) { staffMember(id: $id) { " + STAFF_FIELDS + " } }";
        return graphQLClient.query(shop, accessToken, query, Map.of("id", id))
                .map(r -> extractFromResponse(r, "staffMember", StaffMember.class));
    }

    public Mono<StaffMemberConnection> getStaffMembers(String shop, String accessToken, int first, String after) {
        String query = """
            query getStaffMembers($first: Int!, $after: String) {
                staffMembers(first: $first, after: $after) {
                    edges { node { id email firstName lastName active isShopOwner locale } cursor }
                    pageInfo { hasNextPage hasPreviousPage startCursor endCursor }
                }
            }
            """;
        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first);
        if (after != null) variables.put("after", after);
        return graphQLClient.query(shop, accessToken, query, variables)
                .map(r -> extractFromResponse(r, "staffMembers", StaffMemberConnection.class));
    }

    public Mono<StaffMember> getCurrentStaffMember(String shop, String accessToken) {
        String query = "query { currentStaffMember { " + STAFF_FIELDS + " } }";
        return graphQLClient.query(shop, accessToken, query, Map.of())
                .map(r -> extractFromResponse(r, "currentStaffMember", StaffMember.class));
    }

    private <T> T extractFromResponse(GraphQLResponse response, String field, Class<T> clazz) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(field) && !data.get(field).isNull()) return objectMapper.treeToValue(data.get(field), clazz);
            return null;
        } catch (Exception e) { throw new ShopifyApiException("Failed to parse " + field + " response", e); }
    }
}
