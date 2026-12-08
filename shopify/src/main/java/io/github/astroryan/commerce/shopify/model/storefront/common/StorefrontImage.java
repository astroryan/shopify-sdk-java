package io.github.astroryan.commerce.shopify.model.storefront.common;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents an image in the Storefront API.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StorefrontImage {

    @JsonProperty("id")
    private String id;

    @JsonProperty("url")
    private String url;

    @JsonProperty("altText")
    private String altText;

    @JsonProperty("width")
    private Integer width;

    @JsonProperty("height")
    private Integer height;
}
