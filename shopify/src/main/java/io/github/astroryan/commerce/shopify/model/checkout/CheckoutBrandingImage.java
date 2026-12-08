package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Checkout branding image settings.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingImage {

    @JsonProperty("image")
    private CheckoutBrandingImageDetails image;
}
