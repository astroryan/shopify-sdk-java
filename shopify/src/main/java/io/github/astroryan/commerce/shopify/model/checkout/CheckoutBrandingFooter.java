package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Checkout branding footer settings.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingFooter {

    @JsonProperty("content")
    private CheckoutBrandingFooterContent content;

    @JsonProperty("position")
    private String position;
}
