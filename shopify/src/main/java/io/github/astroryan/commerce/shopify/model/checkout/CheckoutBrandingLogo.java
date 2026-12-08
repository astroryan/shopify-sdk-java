package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Checkout branding logo settings.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingLogo {

    @JsonProperty("image")
    private CheckoutBrandingImageDetails image;

    @JsonProperty("maxWidth")
    private Integer maxWidth;

    @JsonProperty("visibility")
    private String visibility;
}
