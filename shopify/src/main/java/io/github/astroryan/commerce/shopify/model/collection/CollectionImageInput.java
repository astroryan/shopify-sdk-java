package io.github.astroryan.commerce.shopify.model.collection;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for collection image.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CollectionImageInput {

    @JsonProperty("src")
    private String src;

    @JsonProperty("altText")
    private String altText;
}
