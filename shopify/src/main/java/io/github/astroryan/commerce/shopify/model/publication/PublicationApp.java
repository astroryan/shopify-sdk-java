package io.github.astroryan.commerce.shopify.model.publication;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Reference to an app associated with a publication.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PublicationApp {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("title")
    private String title;
}
