package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Checkout branding color group.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingColorGroup {

    @JsonProperty("background")
    private String background;

    @JsonProperty("foreground")
    private String foreground;

    @JsonProperty("accent")
    private String accent;

    @JsonProperty("decorative")
    private String decorative;
}
