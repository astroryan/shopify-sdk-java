package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Checkout branding color scheme.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingColorScheme {

    @Deprecated // Not a field of CheckoutBrandingColorScheme in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("background")
    private String background;

    @Deprecated // Not a field of CheckoutBrandingColorScheme in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("foreground")
    private String foreground;

    @Deprecated // Not a field of CheckoutBrandingColorScheme in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("accent")
    private String accent;
}
