package com.shopify.sdk.model.onlinestore;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.Edge;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * An edge in a theme connection.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class ThemeEdge extends Edge<Theme> {

    /**
     * The item at the end of the edge.
     */
    @JsonProperty("node")
    private Theme node;

    /**
     * A cursor for use in pagination.
     */
    @JsonProperty("cursor")
    private String cursor;
}
