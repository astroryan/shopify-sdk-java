package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Checkout branding design system.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingDesignSystem {

    @Deprecated // Not a field of CheckoutBrandingDesignSystem in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("colorPalette")
    private CheckoutBrandingColorPalette colorPalette;

    @JsonProperty("cornerRadius")
    private CheckoutBrandingCornerRadius cornerRadius;

    @JsonProperty("typography")
    private CheckoutBrandingTypography typography;
}
