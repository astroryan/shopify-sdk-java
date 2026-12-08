package io.github.astroryan.commerce.shopify.model.onlinestore;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.DateTime;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a blog in Shopify's online store.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Blog {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The title of the blog.
     */
    @JsonProperty("title")
    private String title;

    /**
     * A human-friendly unique string for the blog.
     */
    @JsonProperty("handle")
    private String handle;

    /**
     * The commentable setting of the blog.
     */
    @Deprecated // Not a field of Blog in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("commentable")
    private BlogCommentable commentable;

    /**
     * The feedburner URL of the blog.
     */
    @Deprecated // Not a field of Blog in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("feedburnerUrl")
    private String feedburnerUrl;

    /**
     * The template suffix for the blog.
     */
    @JsonProperty("templateSuffix")
    private String templateSuffix;

    /**
     * The date and time when the blog was created.
     */
    @JsonProperty("createdAt")
    private DateTime createdAt;

    /**
     * The date and time when the blog was last updated.
     */
    @JsonProperty("updatedAt")
    private DateTime updatedAt;

    /**
     * SEO information.
     */
    @Deprecated // Not a field of Blog in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("seo")
    private PageSeo seo;

    /**
     * Articles associated with the blog.
     */
    @JsonProperty("articles")
    private ArticleConnection articles;
}
