package io.github.astroryan.commerce.shopify.model.storefront.cart;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.MoneyV2;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Represents a shopping cart in the Storefront API.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Cart {

    @JsonProperty("id")
    private String id;

    @JsonProperty("checkoutUrl")
    private String checkoutUrl;

    @JsonProperty("createdAt")
    private OffsetDateTime createdAt;

    @JsonProperty("updatedAt")
    private OffsetDateTime updatedAt;

    @JsonProperty("lines")
    private CartLineConnection lines;

    @JsonProperty("attributes")
    private List<CartAttribute> attributes;

    @JsonProperty("cost")
    private CartCost cost;

    @JsonProperty("buyerIdentity")
    private CartBuyerIdentity buyerIdentity;

    @JsonProperty("discountCodes")
    private List<CartDiscountCode> discountCodes;

    @Deprecated // Deprecated by Shopify: Use the `discountAllocations` of the cart lines and delivery groups instead.
    @JsonProperty("discountAllocations")
    private List<CartDiscountAllocation> discountAllocations;

    @JsonProperty("note")
    private String note;

    @JsonProperty("totalQuantity")
    private Integer totalQuantity;
}
