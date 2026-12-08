package com.shopify.sdk.model.storefront.metaobject;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.PageInfo;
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
