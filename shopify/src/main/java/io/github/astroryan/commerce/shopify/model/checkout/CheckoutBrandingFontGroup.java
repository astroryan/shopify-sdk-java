package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Checkout branding font group.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingFontGroup {

    @JsonProperty("base")
    private CheckoutBrandingFont base;

    @JsonProperty("bold")
    private CheckoutBrandingFont bold;

    @JsonProperty("name")
    private String name;

    @JsonProperty("loadingStrategy")
    private String loadingStrategy;
}
