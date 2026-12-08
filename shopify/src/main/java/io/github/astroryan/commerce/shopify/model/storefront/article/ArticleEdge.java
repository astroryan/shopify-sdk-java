package io.github.astroryan.commerce.shopify.model.storefront.article;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Article edge for pagination.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ArticleEdge {

    @JsonProperty("cursor")
    private String cursor;

    @JsonProperty("node")
    private Article node;
}
