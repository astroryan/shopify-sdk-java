package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Checkout branding header settings.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingHeader {

    @JsonProperty("alignment")
    private String alignment;

    @JsonProperty("banner")
    private CheckoutBrandingImage banner;

    @JsonProperty("logo")
    private CheckoutBrandingLogo logo;

    @JsonProperty("position")
    private String position;
}
