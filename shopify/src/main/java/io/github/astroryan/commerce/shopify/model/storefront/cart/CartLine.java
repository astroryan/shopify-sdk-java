package io.github.astroryan.commerce.shopify.model.storefront.cart;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.storefront.product.ProductVariant;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a line item in a cart.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CartLine {

    @JsonProperty("id")
    private String id;

    @JsonProperty("quantity")
    private Integer quantity;

    @JsonProperty("merchandise")
    private ProductVariant merchandise;

    @JsonProperty("attributes")
    private List<CartAttribute> attributes;

    @JsonProperty("cost")
    private CartLineCost cost;

    @JsonProperty("discountAllocations")
    private List<CartDiscountAllocation> discountAllocations;

    @JsonProperty("sellingPlanAllocation")
    private SellingPlanAllocation sellingPlanAllocation;
}
