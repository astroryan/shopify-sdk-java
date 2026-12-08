package io.github.astroryan.commerce.shopify.model.market;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a market region.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MarketRegion {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("name")
    private String name;

    @JsonProperty("code")
    private String code;
}
