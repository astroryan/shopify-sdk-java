package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Checkout branding color palette.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingColorPalette {

    @JsonProperty("canvas")
    private CheckoutBrandingColorScheme canvas;

    @JsonProperty("color1")
    private CheckoutBrandingColorGroup color1;

    @JsonProperty("color2")
    private CheckoutBrandingColorGroup color2;

    @JsonProperty("critical")
    private CheckoutBrandingColorGroup critical;

    @JsonProperty("interactive")
    private CheckoutBrandingColorGroup interactive;

    @JsonProperty("primary")
    private CheckoutBrandingColorGroup primary;

    @JsonProperty("secondary")
    private CheckoutBrandingColorGroup secondary;
}
