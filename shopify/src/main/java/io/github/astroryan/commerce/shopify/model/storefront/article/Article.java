package io.github.astroryan.commerce.shopify.model.storefront.article;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.storefront.common.StorefrontImage;
import io.github.astroryan.commerce.shopify.model.storefront.common.StorefrontSeo;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Storefront article (blog post).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Article {

    @JsonProperty("id")
    private String id;

    @JsonProperty("title")
    private String title;

    @JsonProperty("handle")
    private String handle;

    @JsonProperty("content")
    private String content;

    @JsonProperty("contentHtml")
    private String contentHtml;

    @JsonProperty("excerpt")
    private String excerpt;

    @JsonProperty("excerptHtml")
    private String excerptHtml;

    @JsonProperty("publishedAt")
    private String publishedAt;

    @Deprecated // Deprecated by Shopify: Use `authorV2` instead.
    @JsonProperty("author")
    private ArticleAuthor author;

    /**
     * The author of the article. Replaces {@code author}.
     */
    @JsonProperty("authorV2")
    private ArticleAuthor authorV2;

    @JsonProperty("blog")
    private Blog blog;

    @JsonProperty("image")
    private StorefrontImage image;

    @JsonProperty("seo")
    private StorefrontSeo seo;

    @JsonProperty("tags")
    private List<String> tags;

    @Deprecated // Not a field of Article in the Storefront API (2026-01 to 2026-10).
    @JsonProperty("url")
    private String url;

    @JsonProperty("onlineStoreUrl")
    private String onlineStoreUrl;

    @JsonProperty("trackingParameters")
    private String trackingParameters;
}
