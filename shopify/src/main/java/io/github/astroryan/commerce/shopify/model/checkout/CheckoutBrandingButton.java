package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Checkout branding button settings.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingButton {

    @JsonProperty("background")
    private String background;

    @JsonProperty("blockPadding")
    private String blockPadding;

    @JsonProperty("border")
    private String border;

    @JsonProperty("cornerRadius")
    private String cornerRadius;

    @JsonProperty("inlinePadding")
    private String inlinePadding;

    @JsonProperty("typography")
    private CheckoutBrandingTypographyStyle typography;
}
