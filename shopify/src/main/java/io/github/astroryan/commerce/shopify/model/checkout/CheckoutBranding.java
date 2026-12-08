package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents checkout branding settings.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBranding {

    @JsonProperty("customizations")
    private CheckoutBrandingCustomizations customizations;

    @JsonProperty("designSystem")
    private CheckoutBrandingDesignSystem designSystem;
}
