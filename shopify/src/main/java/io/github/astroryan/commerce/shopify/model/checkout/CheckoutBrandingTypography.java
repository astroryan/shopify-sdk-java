package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Checkout branding typography settings.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingTypography {

    @JsonProperty("primary")
    private CheckoutBrandingFontGroup primary;

    @JsonProperty("secondary")
    private CheckoutBrandingFontGroup secondary;

    @JsonProperty("size")
    private CheckoutBrandingFontSize size;
}
