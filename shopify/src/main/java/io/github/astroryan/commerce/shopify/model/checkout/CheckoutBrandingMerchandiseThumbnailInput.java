package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for checkout branding merchandise thumbnail.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingMerchandiseThumbnailInput {

    @JsonProperty("border")
    private String border;

    @JsonProperty("cornerRadius")
    private String cornerRadius;
}
