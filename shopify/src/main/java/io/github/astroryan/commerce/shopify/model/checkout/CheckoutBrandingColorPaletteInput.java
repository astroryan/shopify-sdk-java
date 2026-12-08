package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for checkout branding color palette.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingColorPaletteInput {

    @JsonProperty("canvas")
    private CheckoutBrandingColorGroupInput canvas;

    @JsonProperty("color1")
    private CheckoutBrandingColorGroupInput color1;

    @JsonProperty("color2")
    private CheckoutBrandingColorGroupInput color2;

    @JsonProperty("critical")
    private CheckoutBrandingColorGroupInput critical;

    @JsonProperty("interactive")
    private CheckoutBrandingColorGroupInput interactive;

    @JsonProperty("primary")
    private CheckoutBrandingColorGroupInput primary;

    @JsonProperty("secondary")
    private CheckoutBrandingColorGroupInput secondary;
}
