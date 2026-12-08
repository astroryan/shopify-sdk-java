package io.github.astroryan.commerce.shopify.service.orderedit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.orderedit.CalculatedOrder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderEditService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    private static final String ADDED_LINE_ITEMS = "addedLineItems(first: 50) { edges { node { id title quantity sku variantTitle } } }";
    private static final String SUBTOTAL_PRICE_SET = "subtotalPriceSet { shopMoney { amount currencyCode } presentmentMoney { amount currencyCode } }";

    public Mono<CalculatedOrder> beginEdit(String shop, String accessToken, String orderId) {
        String mutation = "mutation orderEditBegin($id: ID!) { orderEditBegin(id: $id) { "
                + "calculatedOrder { id originalOrder { id name } " + ADDED_LINE_ITEMS + " " + SUBTOTAL_PRICE_SET + " } "
                + "userErrors { field message } } }";
        return graphQLClient.query(shop, accessToken, mutation, Map.of("id", orderId))
                .map(r -> extractFromMutationResponse(r, "orderEditBegin", "calculatedOrder", CalculatedOrder.class));
    }

    public Mono<JsonNode> addVariant(String shop, String accessToken, String calculatedOrderId, String variantId, int quantity) {
        String mutation = "mutation orderEditAddVariant($id: ID!, $variantId: ID!, $quantity: Int!) { "
                + "orderEditAddVariant(id: $id, variantId: $variantId, quantity: $quantity) { "
                + "calculatedOrder { id " + ADDED_LINE_ITEMS + " " + SUBTOTAL_PRICE_SET + " } "
                + "calculatedLineItem { id } userErrors { field message } } }";
        return graphQLClient.query(shop, accessToken, mutation, Map.of("id", calculatedOrderId, "variantId", variantId, "quantity", quantity))
                .map(r -> extractMutationResult(r, "orderEditAddVariant"));
    }

    public Mono<JsonNode> addCustomLineItem(String shop, String accessToken, String calculatedOrderId, String title, Map<String, String> price, int quantity) {
        String mutation = "mutation orderEditAddCustomItem($id: ID!, $title: String!, $price: MoneyInput!, $quantity: Int!) { "
                + "orderEditAddCustomItem(id: $id, title: $title, price: $price, quantity: $quantity) { "
                + "calculatedOrder { id " + ADDED_LINE_ITEMS + " " + SUBTOTAL_PRICE_SET + " } "
                + "calculatedLineItem { id } userErrors { field message } } }";
        Map<String, Object> variables = new HashMap<>();
        variables.put("id", calculatedOrderId);
        variables.put("title", title);
        variables.put("price", price);
        variables.put("quantity", quantity);
        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(r -> extractMutationResult(r, "orderEditAddCustomItem"));
    }

    public Mono<JsonNode> addLineItemDiscount(String shop, String accessToken, String calculatedOrderId, String lineItemId, Map<String, Object> discount) {
        String mutation = "mutation orderEditAddLineItemDiscount($id: ID!, $lineItemId: ID!, $discount: OrderEditAppliedDiscountInput!) { "
                + "orderEditAddLineItemDiscount(id: $id, lineItemId: $lineItemId, discount: $discount) { "
                + "calculatedOrder { id " + SUBTOTAL_PRICE_SET + " } "
                + "calculatedLineItem { id } userErrors { field message } } }";
        return graphQLClient.query(shop, accessToken, mutation, Map.of("id", calculatedOrderId, "lineItemId", lineItemId, "discount", discount))
                .map(r -> extractMutationResult(r, "orderEditAddLineItemDiscount"));
    }

    public Mono<JsonNode> commitEdit(String shop, String accessToken, String calculatedOrderId, boolean notifyCustomer, String staffNote) {
        String mutation = """
            mutation orderEditCommit($id: ID!, $notifyCustomer: Boolean, $staffNote: String) {
                orderEditCommit(id: $id, notifyCustomer: $notifyCustomer, staffNote: $staffNote) {
                    order { id }
                    userErrors { field message }
                }
            }
            """;
        Map<String, Object> variables = new HashMap<>();
        variables.put("id", calculatedOrderId);
        variables.put("notifyCustomer", notifyCustomer);
        if (staffNote != null) variables.put("staffNote", staffNote);
        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(r -> extractMutationResult(r, "orderEditCommit"));
    }

    private <T> T extractFromMutationResponse(GraphQLResponse response, String mutation, String field, Class<T> clazz) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(mutation)) {
                JsonNode node = data.get(mutation);
                if (node.has("userErrors") && node.get("userErrors").isArray() && node.get("userErrors").size() > 0)
                    throw new ShopifyApiException("Mutation failed: " + node.get("userErrors").toString());
                if (node.has(field) && !node.get(field).isNull()) return objectMapper.treeToValue(node.get(field), clazz);
            }
            return null;
        } catch (ShopifyApiException e) { throw e; }
        catch (Exception e) { throw new ShopifyApiException("Failed to parse " + mutation + " response", e); }
    }

    private JsonNode extractMutationResult(GraphQLResponse response, String mutationName) {
        JsonNode data = response.getData();
        if (data != null && data.has(mutationName)) {
            JsonNode result = data.get(mutationName);
            if (result.has("userErrors") && result.get("userErrors").isArray() && result.get("userErrors").size() > 0)
                throw new ShopifyApiException("Mutation failed: " + result.get("userErrors").toString());
            return result;
        }
        return null;
    }
}
