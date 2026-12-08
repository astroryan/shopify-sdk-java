package io.github.astroryan.commerce.shopify.model.discount;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for discount combination settings.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DiscountCombinesWithInput {

    @JsonProperty("orderDiscounts")
    private Boolean orderDiscounts;

    @JsonProperty("productDiscounts")
    private Boolean productDiscounts;

    @JsonProperty("shippingDiscounts")
    private Boolean shippingDiscounts;
}
