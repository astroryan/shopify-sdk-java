package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Checkout branding order summary settings.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingOrderSummary {

    @JsonProperty("backgroundImage")
    private CheckoutBrandingImage backgroundImage;

    @JsonProperty("colorScheme")
    private String colorScheme;
}
