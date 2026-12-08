package com.shopify.sdk.model.shipping;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.PageInfo;
import com.shopify.sdk.model.location.Location;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * A connection for locations in a delivery group.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DeliveryLocationConnection {

    /**
     * The nodes.
     */
    @JsonProperty("nodes")
    private List<Location> nodes;

    /**
     * Information to aid in pagination.
     */
    @JsonProperty("pageInfo")
    private PageInfo pageInfo;
}
