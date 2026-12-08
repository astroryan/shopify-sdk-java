package com.shopify.sdk.model.storefront.article;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.PageInfo;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Paginated list of articles.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ArticleConnection {

    @JsonProperty("edges")
    private List<ArticleEdge> edges;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;
}
