package io.github.astroryan.commerce.shopify.model.discount;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for what the customer gets from the discount.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DiscountCustomerGetsInput {

    @JsonProperty("value")
    private DiscountValueInput value;

    @JsonProperty("appliesOnOneTimePurchase")
    private Boolean appliesOnOneTimePurchase;

    @JsonProperty("appliesOnSubscription")
    private Boolean appliesOnSubscription;
}
