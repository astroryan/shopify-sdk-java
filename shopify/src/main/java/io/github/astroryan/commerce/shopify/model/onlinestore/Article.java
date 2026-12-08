package io.github.astroryan.commerce.shopify.model.onlinestore;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.DateTime;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a blog article in Shopify's online store.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Article {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The title of the article.
     */
    @JsonProperty("title")
    private String title;

    /**
     * The article content as HTML.
     */
    @JsonProperty("body")
    private String body;

    /**
     * The article content as HTML.
     */
    @Deprecated // Not a field of Article in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("contentHtml")
    private String contentHtml;

    /**
     * A human-friendly unique string for the article.
     */
    @JsonProperty("handle")
    private String handle;

    /**
     * The author of the article.
     */
    @JsonProperty("author")
    private ArticleAuthor author;

    /**
     * Whether the article is published.
     */
    @JsonProperty("isPublished")
    private Boolean isPublished;

    /**
     * The date and time when the article was published.
     */
    @JsonProperty("publishedAt")
    private DateTime publishedAt;

    /**
     * A summary of the article.
     */
    @JsonProperty("summary")
    private String summary;

    /**
     * The article image.
     */
    @JsonProperty("image")
    private ArticleImage image;

    /**
     * Tags associated with the article.
     */
    @JsonProperty("tags")
    private List<String> tags;

    /**
     * The template suffix for the article.
     */
    @JsonProperty("templateSuffix")
    private String templateSuffix;

    /**
     * The blog to which the article belongs.
     */
    @JsonProperty("blog")
    private Blog blog;

    /**
     * The date and time when the article was created.
     */
    @JsonProperty("createdAt")
    private DateTime createdAt;

    /**
     * The date and time when the article was last updated.
     */
    @JsonProperty("updatedAt")
    private DateTime updatedAt;

    /**
     * SEO information.
     */
    @Deprecated // Not a field of Article in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("seo")
    private PageSeo seo;
}
