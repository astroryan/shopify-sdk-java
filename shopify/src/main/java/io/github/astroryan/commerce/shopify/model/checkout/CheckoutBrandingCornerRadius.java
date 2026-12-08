package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Checkout branding corner radius settings.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingCornerRadius {

    @JsonProperty("base")
    private Integer base;

    @JsonProperty("small")
    private Integer small;

    @JsonProperty("large")
    private Integer large;
}
