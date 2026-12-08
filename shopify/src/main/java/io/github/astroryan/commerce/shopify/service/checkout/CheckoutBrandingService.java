package io.github.astroryan.commerce.shopify.service.checkout;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.checkout.CheckoutBranding;
import io.github.astroryan.commerce.shopify.model.checkout.CheckoutBrandingInput;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

/**
 * Service for Shopify Checkout Branding API operations.
 * Manages checkout page customization and branding.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CheckoutBrandingService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    private static final String CHECKOUT_BRANDING_FIELDS = """
            customizations {
                checkbox {
                    cornerRadius
                }
                control {
                    border
                    color
                    cornerRadius
                    labelPosition
                }
                favicon {
                    image {
                        url
                        altText
                    }
                }
                footer {
                    content {
                        visibility
                    }
                    position
                }
                header {
                    alignment
                    banner {
                        image {
                            url
                            altText
                        }
                    }
                    logo {
                        image {
                            url
                            altText
                        }
                        maxWidth
                        visibility
                    }
                    position
                }
                headingLevel1 {
                    typography {
                        font
                        kerning
                        letterCase
                        size
                        weight
                    }
                }
                headingLevel2 {
                    typography {
                        font
                        kerning
                        letterCase
                        size
                        weight
                    }
                }
                headingLevel3 {
                    typography {
                        font
                        kerning
                        letterCase
                        size
                        weight
                    }
                }
                main {
                    backgroundImage {
                        image {
                            url
                            altText
                        }
                    }
                    colorScheme
                }
                merchandiseThumbnail {
                    border
                    cornerRadius
                }
                orderSummary {
                    backgroundImage {
                        image {
                            url
                            altText
                        }
                    }
                    colorScheme
                }
                primaryButton {
                    background
                    blockPadding
                    border
                    cornerRadius
                    inlinePadding
                    typography {
                        font
                        kerning
                        letterCase
                        size
                        weight
                    }
                }
                secondaryButton {
                    background
                    blockPadding
                    border
                    cornerRadius
                    inlinePadding
                    typography {
                        font
                        kerning
                        letterCase
                        size
                        weight
                    }
                }
                select {
                    border
                    typography {
                        font
                        kerning
                        letterCase
                        size
                        weight
                    }
                }
                textField {
                    border
                    typography {
                        font
                        kerning
                        letterCase
                        size
                        weight
                    }
                }
            }
            designSystem {
                cornerRadius {
                    base
                    small
                    large
                }
                typography {
                    primary {
                        base {
                            sources
                            weight
                        }
                        bold {
                            sources
                            weight
                        }
                        loadingStrategy
                        name
                    }
                    secondary {
                        base {
                            sources
                            weight
                        }
                        bold {
                            sources
                            weight
                        }
                        loadingStrategy
                        name
                    }
                    size {
                        base
                        ratio
                    }
                }
            }
            """;

    /**
     * Get checkout branding for a checkout profile.
     *
     * @param shop Shop domain
     * @param accessToken Access token
     * @param checkoutProfileId Checkout profile ID
     * @return Checkout branding
     */
    public Mono<CheckoutBranding> getCheckoutBranding(String shop, String accessToken, String checkoutProfileId) {
        String query = """
            query getCheckoutBranding($checkoutProfileId: ID!) {
                checkoutBranding(checkoutProfileId: $checkoutProfileId) {
                    %s
                }
            }
            """.formatted(CHECKOUT_BRANDING_FIELDS);

        Map<String, Object> variables = new HashMap<>();
        variables.put("checkoutProfileId", checkoutProfileId);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    if (data != null && data.has("checkoutBranding") && !data.get("checkoutBranding").isNull()) {
                        try {
                            return objectMapper.treeToValue(data.get("checkoutBranding"), CheckoutBranding.class);
                        } catch (Exception e) {
                            throw new ShopifyApiException("Failed to parse checkoutBranding response", e);
                        }
                    }
                    return null;
                });
    }

    /**
     * Upsert checkout branding.
     *
     * @param shop Shop domain
     * @param accessToken Access token
     * @param checkoutProfileId Checkout profile ID
     * @param input Checkout branding input
     * @return Updated checkout branding
     */
    public Mono<CheckoutBranding> upsertCheckoutBranding(String shop, String accessToken,
                                                          String checkoutProfileId,
                                                          CheckoutBrandingInput input) {
        String mutation = """
            mutation checkoutBrandingUpsert($checkoutProfileId: ID!, $checkoutBrandingInput: CheckoutBrandingInput!) {
                checkoutBrandingUpsert(checkoutProfileId: $checkoutProfileId, checkoutBrandingInput: $checkoutBrandingInput) {
                    checkoutBranding {
                        %s
                    }
                    userErrors {
                        field
                        message
                    }
                }
            }
            """.formatted(CHECKOUT_BRANDING_FIELDS);

        Map<String, Object> variables = new HashMap<>();
        variables.put("checkoutProfileId", checkoutProfileId);
        variables.put("checkoutBrandingInput", objectMapper.convertValue(input, Map.class));

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    if (data != null && data.has("checkoutBrandingUpsert")) {
                        JsonNode result = data.get("checkoutBrandingUpsert");
                        JsonNode userErrors = result.path("userErrors");
                        if (userErrors.isArray() && userErrors.size() > 0) {
                            throw new ShopifyApiException("Checkout branding mutation failed: " + userErrors);
                        }
                        if (result.has("checkoutBranding") && !result.get("checkoutBranding").isNull()) {
                            try {
                                return objectMapper.treeToValue(result.get("checkoutBranding"), CheckoutBranding.class);
                            } catch (Exception e) {
                                throw new ShopifyApiException("Failed to parse checkoutBranding response", e);
                            }
                        }
                    }
                    return null;
                });
    }
}
