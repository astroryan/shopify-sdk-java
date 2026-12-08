package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for checkout branding color group.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingColorGroupInput {

    @JsonProperty("background")
    private String background;

    @JsonProperty("foreground")
    private String foreground;

    @JsonProperty("accent")
    private String accent;
}
