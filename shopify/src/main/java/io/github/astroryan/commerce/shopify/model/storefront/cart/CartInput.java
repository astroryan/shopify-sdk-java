package io.github.astroryan.commerce.shopify.model.storefront.cart;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Input for creating a cart.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CartInput {

    @JsonProperty("lines")
    private List<CartLineInput> lines;

    @JsonProperty("attributes")
    private List<CartAttribute> attributes;

    @JsonProperty("note")
    private String note;

    @JsonProperty("buyerIdentity")
    private CartBuyerIdentityInput buyerIdentity;

    @JsonProperty("discountCodes")
    private List<String> discountCodes;
}
