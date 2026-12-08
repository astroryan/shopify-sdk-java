package io.github.astroryan.commerce.shopify.model.pricelist;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Input for catalog context rule.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CatalogContextRuleInput {

    @JsonProperty("companyLocationIds")
    private List<String> companyLocationIds;

    @JsonProperty("countries")
    private List<String> countries;

    @JsonProperty("marketIds")
    private List<String> marketIds;
}
