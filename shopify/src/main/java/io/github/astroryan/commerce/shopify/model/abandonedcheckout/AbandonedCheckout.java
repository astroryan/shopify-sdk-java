package io.github.astroryan.commerce.shopify.model.abandonedcheckout;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AbandonedCheckout {
    private String id;
    private String abandonedCheckoutUrl;
    private String createdAt;
    private String updatedAt;
    private String completedAt;
    @Deprecated // Not a field of AbandonedCheckout in the Admin GraphQL API (2026-01 to 2026-10): use `totalPriceSet`.
    private String totalPrice;
    @Deprecated // Not a field of AbandonedCheckout in the Admin GraphQL API (2026-01 to 2026-10): the currency is in `totalPriceSet`.
    private String currencyCode;
    private JsonNode totalPriceSet;
    private JsonNode customer;
    private JsonNode lineItems;
}
