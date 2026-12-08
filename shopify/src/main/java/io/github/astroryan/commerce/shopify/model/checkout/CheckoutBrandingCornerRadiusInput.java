package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for checkout branding corner radius.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingCornerRadiusInput {

    @JsonProperty("base")
    private Integer base;

    @JsonProperty("small")
    private Integer small;

    @JsonProperty("large")
    private Integer large;
}
