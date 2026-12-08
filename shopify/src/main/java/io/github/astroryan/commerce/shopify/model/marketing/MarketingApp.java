package io.github.astroryan.commerce.shopify.model.marketing;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a marketing app.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MarketingApp {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("title")
    private String title;

    @JsonProperty("apiKey")
    private String apiKey;
}
