package io.github.astroryan.commerce.shopify.service.storefront;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.StorefrontGraphQLClient;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.storefront.cart.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Service for managing shopping carts via Storefront API.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StorefrontCartService {

    private final StorefrontGraphQLClient storefrontClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    private static final String CART_FRAGMENT = """
            fragment CartFields on Cart {
                id
                checkoutUrl
                createdAt
                updatedAt
                totalQuantity
                note
                cost {
                    totalAmount { amount currencyCode }
                    subtotalAmount { amount currencyCode }
                    totalTaxAmount { amount currencyCode }
                }
                buyerIdentity {
                    email
                    phone
                    countryCode
                }
                discountCodes { code applicable }
                lines(first: 100) {
                    edges {
                        node {
                            id
                            quantity
                            merchandise {
                                ... on ProductVariant {
                                    id
                                    title
                                    sku
                                    price { amount currencyCode }
                                    compareAtPrice { amount currencyCode }
                                    image { url altText }
                                    product { id title handle }
                                }
                            }
                            cost {
                                totalAmount { amount currencyCode }
                                subtotalAmount { amount currencyCode }
                                amountPerQuantity { amount currencyCode }
                            }
                        }
                        cursor
                    }
                    pageInfo { hasNextPage hasPreviousPage }
                }
            }
            """;

    public Mono<Cart> createCart(String shop, String storefrontAccessToken, CartInput input) {
        String mutation = CART_FRAGMENT + """
            mutation cartCreate($input: CartInput!) {
                cartCreate(input: $input) {
                    cart { ...CartFields }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("input", objectMapper.convertValue(input, Map.class));

        return storefrontClient.mutate(shop, storefrontAccessToken, mutation, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("cartCreate")) {
                            JsonNode result = data.get("cartCreate");
                            checkUserErrors(result);
                            if (result.has("cart") && !result.get("cart").isNull()) {
                                return objectMapper.treeToValue(result.get("cart"), Cart.class);
                            }
                        }
                        return null;
                    } catch (ShopifyApiException e) {
                        throw e;
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse cartcreate response", e);
                    }
                });
    }

    private void checkUserErrors(JsonNode result) {
        JsonNode userErrors = result.path("userErrors");
        if (userErrors.isArray() && userErrors.size() > 0) {
            throw new ShopifyApiException("Cart mutation failed: " + userErrors);
        }
    }

    public Mono<Cart> getCart(String shop, String storefrontAccessToken, String cartId) {
        String query = CART_FRAGMENT + """
            query getCart($id: ID!) {
                cart(id: $id) { ...CartFields }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", cartId);

        return storefrontClient.query(shop, storefrontAccessToken, query, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("cart") && !data.get("cart").isNull()) {
                            return objectMapper.treeToValue(data.get("cart"), Cart.class);
                        }
                        return null;
                    } catch (ShopifyApiException e) {
                        throw e;
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse cartresponse", e);
                    }
                });
    }

    public Mono<Cart> addLines(String shop, String storefrontAccessToken, String cartId, List<CartLineInput> lines) {
        String mutation = CART_FRAGMENT + """
            mutation cartLinesAdd($cartId: ID!, $lines: [CartLineInput!]!) {
                cartLinesAdd(cartId: $cartId, lines: $lines) {
                    cart { ...CartFields }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("cartId", cartId);
        variables.put("lines", objectMapper.convertValue(lines,
                objectMapper.getTypeFactory().constructCollectionType(List.class, Map.class)));

        return storefrontClient.mutate(shop, storefrontAccessToken, mutation, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("cartLinesAdd")) {
                            JsonNode result = data.get("cartLinesAdd");
                            checkUserErrors(result);
                            if (result.has("cart") && !result.get("cart").isNull()) {
                                return objectMapper.treeToValue(result.get("cart"), Cart.class);
                            }
                        }
                        return null;
                    } catch (ShopifyApiException e) {
                        throw e;
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse cartlines add response", e);
                    }
                });
    }

    public Mono<Cart> updateLines(String shop, String storefrontAccessToken, String cartId, List<CartLineUpdateInput> lines) {
        String mutation = CART_FRAGMENT + """
            mutation cartLinesUpdate($cartId: ID!, $lines: [CartLineUpdateInput!]!) {
                cartLinesUpdate(cartId: $cartId, lines: $lines) {
                    cart { ...CartFields }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("cartId", cartId);
        variables.put("lines", objectMapper.convertValue(lines,
                objectMapper.getTypeFactory().constructCollectionType(List.class, Map.class)));

        return storefrontClient.mutate(shop, storefrontAccessToken, mutation, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("cartLinesUpdate")) {
                            JsonNode result = data.get("cartLinesUpdate");
                            checkUserErrors(result);
                            if (result.has("cart") && !result.get("cart").isNull()) {
                                return objectMapper.treeToValue(result.get("cart"), Cart.class);
                            }
                        }
                        return null;
                    } catch (ShopifyApiException e) {
                        throw e;
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse cartlines update response", e);
                    }
                });
    }

    public Mono<Cart> removeLines(String shop, String storefrontAccessToken, String cartId, List<String> lineIds) {
        String mutation = CART_FRAGMENT + """
            mutation cartLinesRemove($cartId: ID!, $lineIds: [ID!]!) {
                cartLinesRemove(cartId: $cartId, lineIds: $lineIds) {
                    cart { ...CartFields }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("cartId", cartId);
        variables.put("lineIds", lineIds);

        return storefrontClient.mutate(shop, storefrontAccessToken, mutation, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("cartLinesRemove")) {
                            JsonNode result = data.get("cartLinesRemove");
                            checkUserErrors(result);
                            if (result.has("cart") && !result.get("cart").isNull()) {
                                return objectMapper.treeToValue(result.get("cart"), Cart.class);
                            }
                        }
                        return null;
                    } catch (ShopifyApiException e) {
                        throw e;
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse cartlines remove response", e);
                    }
                });
    }

    public Mono<Cart> updateDiscountCodes(String shop, String storefrontAccessToken, String cartId, List<String> discountCodes) {
        String mutation = CART_FRAGMENT + """
            mutation cartDiscountCodesUpdate($cartId: ID!, $discountCodes: [String!]!) {
                cartDiscountCodesUpdate(cartId: $cartId, discountCodes: $discountCodes) {
                    cart { ...CartFields }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("cartId", cartId);
        // discountCodes is required; an empty list removes all codes
        variables.put("discountCodes", discountCodes != null ? discountCodes : List.of());

        return storefrontClient.mutate(shop, storefrontAccessToken, mutation, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("cartDiscountCodesUpdate")) {
                            JsonNode result = data.get("cartDiscountCodesUpdate");
                            checkUserErrors(result);
                            if (result.has("cart") && !result.get("cart").isNull()) {
                                return objectMapper.treeToValue(result.get("cart"), Cart.class);
                            }
                        }
                        return null;
                    } catch (ShopifyApiException e) {
                        throw e;
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse cartdiscount codes update response", e);
                    }
                });
    }

    public Mono<Cart> updateBuyerIdentity(String shop, String storefrontAccessToken, String cartId, CartBuyerIdentityInput buyerIdentity) {
        String mutation = CART_FRAGMENT + """
            mutation cartBuyerIdentityUpdate($cartId: ID!, $buyerIdentity: CartBuyerIdentityInput!) {
                cartBuyerIdentityUpdate(cartId: $cartId, buyerIdentity: $buyerIdentity) {
                    cart { ...CartFields }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("cartId", cartId);
        variables.put("buyerIdentity", objectMapper.convertValue(buyerIdentity, Map.class));

        return storefrontClient.mutate(shop, storefrontAccessToken, mutation, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("cartBuyerIdentityUpdate")) {
                            JsonNode result = data.get("cartBuyerIdentityUpdate");
                            checkUserErrors(result);
                            if (result.has("cart") && !result.get("cart").isNull()) {
                                return objectMapper.treeToValue(result.get("cart"), Cart.class);
                            }
                        }
                        return null;
                    } catch (ShopifyApiException e) {
                        throw e;
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse cartbuyer identity update response", e);
                    }
                });
    }

    public Mono<Cart> updateNote(String shop, String storefrontAccessToken, String cartId, String note) {
        String mutation = CART_FRAGMENT + """
            mutation cartNoteUpdate($cartId: ID!, $note: String!) {
                cartNoteUpdate(cartId: $cartId, note: $note) {
                    cart { ...CartFields }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("cartId", cartId);
        // note is required; an empty note clears it
        variables.put("note", note != null ? note : "");

        return storefrontClient.mutate(shop, storefrontAccessToken, mutation, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("cartNoteUpdate")) {
                            JsonNode result = data.get("cartNoteUpdate");
                            checkUserErrors(result);
                            if (result.has("cart") && !result.get("cart").isNull()) {
                                return objectMapper.treeToValue(result.get("cart"), Cart.class);
                            }
                        }
                        return null;
                    } catch (ShopifyApiException e) {
                        throw e;
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse cartnote update response", e);
                    }
                });
    }
}
