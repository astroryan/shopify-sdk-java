package io.github.astroryan.commerce.shopify.model.collection;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents an image for a collection.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CollectionImage {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("url")
    private String url;

    @JsonProperty("altText")
    private String altText;

    @JsonProperty("width")
    private Integer width;

    @JsonProperty("height")
    private Integer height;
}
