package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Checkout branding font.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingFont {

    @JsonProperty("sources")
    private String sources;

    @JsonProperty("weight")
    private Integer weight;
}
