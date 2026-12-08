package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Checkout branding footer content settings.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingFooterContent {

    @JsonProperty("visibility")
    private String visibility;
}
