package io.github.astroryan.commerce.shopify.model.shipping;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * A connection for zones in a delivery location group.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DeliveryLocationGroupZoneConnection {

    /**
     * The edges.
     */
    @JsonProperty("edges")
    private List<DeliveryLocationGroupZoneEdge> edges;

    /**
     * Information to aid in pagination.
     */
    @JsonProperty("pageInfo")
    private PageInfo pageInfo;
}
