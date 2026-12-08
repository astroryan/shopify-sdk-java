package io.github.astroryan.commerce.shopify.model.pricelist;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Catalog context rule for price list application.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CatalogContextRule {

    @JsonProperty("companyLocationIds")
    private List<ID> companyLocationIds;

    @JsonProperty("countries")
    private List<String> countries;

    @JsonProperty("marketIds")
    private List<ID> marketIds;
}
