package io.github.astroryan.commerce.shopify.model.storefront.search;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.storefront.common.StorefrontImage;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Article result from predictive search.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SearchResultArticle {

    @JsonProperty("id")
    private String id;

    @JsonProperty("title")
    private String title;

    @JsonProperty("handle")
    private String handle;

    @JsonProperty("excerpt")
    private String excerpt;

    @JsonProperty("excerptHtml")
    private String excerptHtml;

    @JsonProperty("publishedAt")
    private String publishedAt;

    @JsonProperty("image")
    private StorefrontImage image;

    @JsonProperty("blog")
    private SearchResultBlog blog;

    @JsonProperty("url")
    private String url;

    @JsonProperty("trackingParameters")
    private String trackingParameters;
}
