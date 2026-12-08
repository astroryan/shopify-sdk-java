package io.github.astroryan.commerce.shopify.model.storefront.product;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import io.github.astroryan.commerce.shopify.model.storefront.cart.SellingPlanAllocation;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Connection for selling plan allocations.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SellingPlanAllocationConnection {

    @JsonProperty("edges")
    private List<SellingPlanAllocationEdge> edges;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @JsonProperty("nodes")
    private List<SellingPlanAllocation> nodes;
}
