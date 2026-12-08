package io.github.astroryan.commerce.shopify.model.pricelist;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Represents a price list for B2B pricing.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PriceList {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("name")
    private String name;

    @JsonProperty("currency")
    private String currency;

    @JsonProperty("fixedPricesCount")
    private Integer fixedPricesCount;

    @JsonProperty("parent")
    private PriceListParent parent;

    @Deprecated // Not a field of PriceList in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("catalogContextRule")
    private CatalogContextRule catalogContextRule;

    @JsonProperty("prices")
    private PriceListPriceConnection prices;

    @JsonProperty("createdAt")
    private OffsetDateTime createdAt;

    @Deprecated // Not a field of PriceList in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("updatedAt")
    private OffsetDateTime updatedAt;
}
