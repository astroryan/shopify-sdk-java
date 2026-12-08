package io.github.astroryan.commerce.shopify.model.discount;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Settings for combining discounts.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DiscountCombinesWith {

    @JsonProperty("orderDiscounts")
    private Boolean orderDiscounts;

    @JsonProperty("productDiscounts")
    private Boolean productDiscounts;

    @JsonProperty("shippingDiscounts")
    private Boolean shippingDiscounts;
}
