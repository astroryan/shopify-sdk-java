package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Checkout branding image details.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingImageDetails {

    @JsonProperty("id")
    private String id;

    @JsonProperty("url")
    private String url;

    @JsonProperty("altText")
    private String altText;
}
