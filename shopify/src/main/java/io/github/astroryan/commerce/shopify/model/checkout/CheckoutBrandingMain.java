package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Checkout branding main settings.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingMain {

    @JsonProperty("backgroundImage")
    private CheckoutBrandingImage backgroundImage;

    @JsonProperty("colorScheme")
    private String colorScheme;
}
