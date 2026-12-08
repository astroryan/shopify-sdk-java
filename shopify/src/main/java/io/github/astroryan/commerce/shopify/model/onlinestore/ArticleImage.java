package io.github.astroryan.commerce.shopify.model.onlinestore;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * An image for an article.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ArticleImage {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The URL of the image.
     */
    @JsonProperty("url")
    private String url;

    /**
     * Alternative text for the image.
     */
    @JsonProperty("altText")
    private String altText;

    /**
     * The width of the image.
     */
    @JsonProperty("width")
    private Integer width;

    /**
     * The height of the image.
     */
    @JsonProperty("height")
    private Integer height;
}
