package com.shopify.sdk.model.storefront.metaobject;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.PageInfo;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Paginated list of metaobjects.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MetaobjectConnection {

    @JsonProperty("edges")
    private List<MetaobjectEdge> edges;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;
}
