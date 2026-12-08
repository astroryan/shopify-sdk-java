package io.github.astroryan.commerce.shopify.model.app;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents an app image.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AppImage {

    @JsonProperty("altText")
    private String altText;

    @JsonProperty("url")
    private String url;
}
