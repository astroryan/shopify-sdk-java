package io.github.astroryan.commerce.shopify.model.storefront.product;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Connection for paginated storefront products.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StorefrontProductConnection {

    @JsonProperty("edges")
    private List<StorefrontProductEdge> edges;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @JsonProperty("nodes")
    private List<StorefrontProduct> nodes;

    @JsonProperty("filters")
    private List<ProductFilter> filters;
}
