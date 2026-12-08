package io.github.astroryan.commerce.shopify.model.storefront.metaobject;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Paginated list of metaobject references.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MetaobjectReferenceConnection {

    @JsonProperty("edges")
    private List<MetaobjectReferenceEdge> edges;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;
}
