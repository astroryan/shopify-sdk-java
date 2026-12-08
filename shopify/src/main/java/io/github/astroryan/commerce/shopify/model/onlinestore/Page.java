package io.github.astroryan.commerce.shopify.model.onlinestore;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.DateTime;
import io.github.astroryan.commerce.shopify.model.common.HTML;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a page in Shopify's online store.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Page {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The title of the page.
     */
    @JsonProperty("title")
    private String title;

    /**
     * The page content as HTML.
     */
    @JsonProperty("body")
    private String body;

    /**
     * The page content as HTML.
     */
    @Deprecated // Not a field of Page in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("bodyHtml")
    private String bodyHtml;

    /**
     * A human-friendly unique string for the page automatically generated from its title.
     */
    @JsonProperty("handle")
    private String handle;

    /**
     * Whether the page is published.
     */
    @JsonProperty("isPublished")
    private Boolean isPublished;

    /**
     * The date and time when the page was published.
     */
    @JsonProperty("publishedAt")
    private DateTime publishedAt;

    /**
     * The template suffix for the page.
     */
    @JsonProperty("templateSuffix")
    private String templateSuffix;

    /**
     * The date and time when the page was created.
     */
    @JsonProperty("createdAt")
    private DateTime createdAt;

    /**
     * The date and time when the page was last updated.
     */
    @JsonProperty("updatedAt")
    private DateTime updatedAt;

    /**
     * SEO meta title.
     */
    @Deprecated // Not a field of Page in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("seo")
    private PageSeo seo;
}
