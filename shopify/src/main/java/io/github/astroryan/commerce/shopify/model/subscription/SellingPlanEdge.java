package io.github.astroryan.commerce.shopify.model.subscription;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.Edge;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * An edge in a selling plan connection.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class SellingPlanEdge extends Edge<SellingPlan> {

    @JsonProperty("node")
    private SellingPlan node;

    @JsonProperty("cursor")
    private String cursor;
}
