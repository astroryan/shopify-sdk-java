package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Checkout branding control settings.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingControl {

    @JsonProperty("border")
    private String border;

    @JsonProperty("color")
    private String color;

    @JsonProperty("cornerRadius")
    private String cornerRadius;

    @JsonProperty("labelPosition")
    private String labelPosition;
}
