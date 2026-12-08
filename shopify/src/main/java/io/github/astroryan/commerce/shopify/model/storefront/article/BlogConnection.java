package io.github.astroryan.commerce.shopify.model.storefront.article;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Paginated list of blogs.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class BlogConnection {

    @JsonProperty("edges")
    private List<BlogEdge> edges;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;
}
