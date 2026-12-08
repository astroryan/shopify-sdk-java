package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for checkout branding main.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingMainInput {

    @JsonProperty("backgroundImage")
    private CheckoutBrandingImageInput backgroundImage;

    @JsonProperty("colorScheme")
    private String colorScheme;
}
