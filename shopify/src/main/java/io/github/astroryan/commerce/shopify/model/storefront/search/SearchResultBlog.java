package io.github.astroryan.commerce.shopify.model.storefront.search;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Blog reference in search result article.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SearchResultBlog {

    @JsonProperty("id")
    private String id;

    @JsonProperty("title")
    private String title;

    @JsonProperty("handle")
    private String handle;
}
