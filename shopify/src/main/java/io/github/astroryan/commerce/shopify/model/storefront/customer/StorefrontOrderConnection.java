package io.github.astroryan.commerce.shopify.model.storefront.customer;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import io.github.astroryan.commerce.shopify.model.storefront.order.StorefrontOrder;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Connection for paginated storefront orders.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StorefrontOrderConnection {

    @JsonProperty("edges")
    private List<StorefrontOrderEdge> edges;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @JsonProperty("nodes")
    private List<StorefrontOrder> nodes;

    @JsonProperty("totalCount")
    private Integer totalCount;
}
