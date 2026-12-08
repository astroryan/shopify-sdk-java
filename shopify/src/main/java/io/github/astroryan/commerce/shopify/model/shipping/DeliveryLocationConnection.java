package io.github.astroryan.commerce.shopify.model.shipping;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import io.github.astroryan.commerce.shopify.model.location.Location;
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
