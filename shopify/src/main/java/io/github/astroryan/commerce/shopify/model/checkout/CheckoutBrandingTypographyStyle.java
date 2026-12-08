package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Checkout branding typography style.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingTypographyStyle {

    @JsonProperty("font")
    private String font;

    @JsonProperty("kerning")
    private String kerning;

    @JsonProperty("letterCase")
    private String letterCase;

    @JsonProperty("size")
    private String size;

    @JsonProperty("weight")
    private String weight;
}
