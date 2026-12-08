package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for checkout branding order summary.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingOrderSummaryInput {

    @JsonProperty("backgroundImage")
    private CheckoutBrandingImageInput backgroundImage;

    @JsonProperty("colorScheme")
    private String colorScheme;
}
