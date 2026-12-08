package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for checkout branding typography style.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingTypographyStyleInput {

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
