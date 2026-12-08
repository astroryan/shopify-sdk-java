package io.github.astroryan.commerce.shopify.model.onlinestore;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Input for creating or updating an article.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ArticleInput {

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
     * A human-friendly unique string for the article.
     */
    @JsonProperty("handle")
    private String handle;

    /**
     * The author of the article.
     */
    @JsonProperty("author")
    private ArticleAuthorInput author;

    /**
     * Whether the article is published.
     */
    @JsonProperty("isPublished")
    private Boolean isPublished;

    /**
     * The date and time when the article was published.
     */
    @JsonProperty("publishedAt")
    private String publishedAt;

    /**
     * A summary of the article.
     */
    @JsonProperty("summary")
    private String summary;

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
     * SEO meta information.
     */
    @JsonProperty("seo")
    private PageSeoInput seo;

    /**
     * The image for the article.
     */
    @JsonProperty("image")
    private ArticleImageInput image;
}
