package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Checkout branding checkbox settings.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingCheckbox {

    @JsonProperty("cornerRadius")
    private String cornerRadius;
}
