package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for checkout branding design system.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingDesignSystemInput {

    @Deprecated // Not a field of CheckoutBrandingDesignSystemInput in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonProperty("colorPalette")
    private CheckoutBrandingColorPaletteInput colorPalette;

    @JsonProperty("cornerRadius")
    private CheckoutBrandingCornerRadiusInput cornerRadius;

    @JsonProperty("typography")
    private CheckoutBrandingTypographyInput typography;
}
