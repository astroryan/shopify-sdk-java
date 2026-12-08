package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for checkout branding mutations.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingInput {

    @JsonProperty("customizations")
    private CheckoutBrandingCustomizationsInput customizations;

    @JsonProperty("designSystem")
    private CheckoutBrandingDesignSystemInput designSystem;
}
