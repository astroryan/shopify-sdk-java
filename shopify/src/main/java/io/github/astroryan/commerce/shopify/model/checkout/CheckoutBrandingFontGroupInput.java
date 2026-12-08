package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for checkout branding font group.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingFontGroupInput {

    @Deprecated // Not a field of CheckoutBrandingFontGroupInput in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonProperty("base")
    private CheckoutBrandingFontInput base;

    @Deprecated // Not a field of CheckoutBrandingFontGroupInput in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonProperty("bold")
    private CheckoutBrandingFontInput bold;

    @Deprecated // Not a field of CheckoutBrandingFontGroupInput in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonProperty("loadingStrategy")
    private String loadingStrategy;

    @Deprecated // Not a field of CheckoutBrandingFontGroupInput in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonProperty("name")
    private String name;
}
