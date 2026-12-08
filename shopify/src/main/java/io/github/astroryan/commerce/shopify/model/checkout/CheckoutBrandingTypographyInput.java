package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for checkout branding typography.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingTypographyInput {

    @JsonProperty("primary")
    private CheckoutBrandingFontGroupInput primary;

    @JsonProperty("secondary")
    private CheckoutBrandingFontGroupInput secondary;

    @JsonProperty("size")
    private CheckoutBrandingFontSizeInput size;
}
