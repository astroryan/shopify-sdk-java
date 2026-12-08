package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for checkout branding logo.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingLogoInput {

    @JsonProperty("image")
    private CheckoutBrandingImageInput image;

    @JsonProperty("maxWidth")
    private Integer maxWidth;

    @JsonProperty("visibility")
    private String visibility;
}
