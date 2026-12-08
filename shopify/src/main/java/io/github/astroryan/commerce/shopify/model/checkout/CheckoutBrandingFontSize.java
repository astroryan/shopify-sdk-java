package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Checkout branding font size settings.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingFontSize {

    @JsonProperty("base")
    private Double base;

    @JsonProperty("ratio")
    private Double ratio;
}
