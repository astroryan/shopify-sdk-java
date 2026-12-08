package io.github.astroryan.commerce.shopify.model.shipping;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.Count;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a delivery profile in Shopify.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DeliveryProfile {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The name of the delivery profile.
     */
    @JsonProperty("name")
    private String name;

    /**
     * Whether this is the default profile.
     */
    @JsonProperty("default")
    private Boolean isDefault;

    /**
     * Whether the profile is active.
     */
    @Deprecated // Not a field of DeliveryProfile in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("active")
    private Boolean active;

    /**
     * The zones associated with this profile.
     */
    @JsonProperty("profileLocationGroups")
    private List<DeliveryProfileLocationGroup> profileLocationGroups;

    /**
     * The number of products in this profile.
     */
    @JsonProperty("productVariantsCount")
    private Count productVariantsCount;

    /**
     * Whether the profile has zones without rates.
     */
    @Deprecated // Not a field of DeliveryProfile in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("hasUnparsedRates")
    private Boolean hasUnparsedRates;
}
