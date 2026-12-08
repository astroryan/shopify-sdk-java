package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Checkout branding merchandise thumbnail settings.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingMerchandiseThumbnail {

    @JsonProperty("border")
    private String border;

    @JsonProperty("cornerRadius")
    private String cornerRadius;
}
