package io.github.astroryan.commerce.shopify.model.pricelist;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for creating or updating a price list.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PriceListInput {

    @JsonProperty("name")
    private String name;

    @JsonProperty("currency")
    private String currency;

    @JsonProperty("parent")
    private PriceListParentInput parent;

    @JsonProperty("catalogContextRule")
    private CatalogContextRuleInput catalogContextRule;
}
