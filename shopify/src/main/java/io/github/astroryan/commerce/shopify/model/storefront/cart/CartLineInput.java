package io.github.astroryan.commerce.shopify.model.storefront.cart;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Input for adding a line to a cart.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CartLineInput {

    @JsonProperty("merchandiseId")
    private String merchandiseId;

    @JsonProperty("quantity")
    private Integer quantity;

    @JsonProperty("attributes")
    private List<CartAttribute> attributes;

    @JsonProperty("sellingPlanId")
    private String sellingPlanId;
}
