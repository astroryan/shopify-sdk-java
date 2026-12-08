package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for checkout branding header.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingHeaderInput {

    @JsonProperty("alignment")
    private String alignment;

    @JsonProperty("banner")
    private CheckoutBrandingImageInput banner;

    @JsonProperty("logo")
    private CheckoutBrandingLogoInput logo;

    @JsonProperty("position")
    private String position;
}
