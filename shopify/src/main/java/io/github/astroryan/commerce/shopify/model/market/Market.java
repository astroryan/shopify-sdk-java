package io.github.astroryan.commerce.shopify.model.market;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.Connection;
import io.github.astroryan.commerce.shopify.model.common.DateTime;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a market in Shopify.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Market {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("name")
    private String name;

    @JsonProperty("handle")
    private String handle;

    @Deprecated // Deprecated by Shopify: Use `status` instead.
    @JsonProperty("enabled")
    private Boolean enabled;

    @Deprecated // Deprecated by Shopify: This field is deprecated and will be removed in the future.
    @JsonProperty("primary")
    private Boolean primary;

    @Deprecated // Deprecated by Shopify: This field is deprecated and will be removed in the future.
    @JsonProperty("regions")
    private MarketRegionConnection regions;

    @JsonProperty("currencySettings")
    private MarketCurrencySettings currencySettings;

    @Deprecated // Deprecated by Shopify: Use `webPresences` instead.
    @JsonProperty("webPresence")
    private MarketWebPresence webPresence;

    @JsonProperty("createdAt")
    private DateTime createdAt;

    @Deprecated // Not a field of Market in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("updatedAt")
    private DateTime updatedAt;

    /**
     * The status of the market (ACTIVE or DRAFT). Replaces {@code enabled}.
     */
    @JsonProperty("status")
    private String status;

    /**
     * The web presences of the market. Replaces {@code webPresence}.
     */
    @JsonProperty("webPresences")
    private Connection<MarketWebPresence> webPresences;
}
