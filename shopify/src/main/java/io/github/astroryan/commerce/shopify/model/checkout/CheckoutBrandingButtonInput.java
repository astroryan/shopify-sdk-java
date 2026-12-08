package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for checkout branding button.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingButtonInput {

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
    private CheckoutBrandingTypographyStyleInput typography;
}
