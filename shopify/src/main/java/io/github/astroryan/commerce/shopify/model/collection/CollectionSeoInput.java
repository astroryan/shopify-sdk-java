package io.github.astroryan.commerce.shopify.model.collection;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for collection SEO.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CollectionSeoInput {

    @JsonProperty("title")
    private String title;

    @JsonProperty("description")
    private String description;
}
