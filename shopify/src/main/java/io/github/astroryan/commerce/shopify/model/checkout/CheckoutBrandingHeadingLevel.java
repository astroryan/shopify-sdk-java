package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Checkout branding heading level settings.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingHeadingLevel {

    @JsonProperty("typography")
    private CheckoutBrandingTypographyStyle typography;
}
