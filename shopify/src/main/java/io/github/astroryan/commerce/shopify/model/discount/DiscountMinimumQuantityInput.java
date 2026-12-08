package io.github.astroryan.commerce.shopify.model.discount;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for minimum quantity requirement.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DiscountMinimumQuantityInput {

    @JsonProperty("greaterThanOrEqualToQuantity")
    private Integer greaterThanOrEqualToQuantity;
}
