package io.github.astroryan.commerce.shopify.model.onlinestore;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for creating or updating a page.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PageInput {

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
     * A human-friendly unique string for the page.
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
    private String publishedAt;

    /**
     * The template suffix for the page.
     */
    @JsonProperty("templateSuffix")
    private String templateSuffix;

    /**
     * SEO meta information.
     */
    @JsonProperty("seo")
    private PageSeoInput seo;
}
