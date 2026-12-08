package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for checkout branding control.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingControlInput {

    @JsonProperty("border")
    private String border;

    @JsonProperty("color")
    private String color;

    @JsonProperty("cornerRadius")
    private String cornerRadius;

    @JsonProperty("labelPosition")
    private String labelPosition;
}
