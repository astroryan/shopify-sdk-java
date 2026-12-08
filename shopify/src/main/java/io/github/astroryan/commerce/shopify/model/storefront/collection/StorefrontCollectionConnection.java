package io.github.astroryan.commerce.shopify.model.storefront.collection;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Connection for paginated storefront collections.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StorefrontCollectionConnection {

    @JsonProperty("edges")
    private List<StorefrontCollectionEdge> edges;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @JsonProperty("nodes")
    private List<StorefrontCollection> nodes;
}
