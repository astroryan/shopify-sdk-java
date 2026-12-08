package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Checkout branding text field settings.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingTextField {

    @JsonProperty("border")
    private String border;

    @JsonProperty("typography")
    private CheckoutBrandingTypographyStyle typography;
}
