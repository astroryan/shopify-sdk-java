package io.github.astroryan.commerce.shopify.model.storefront.search;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Query suggestion from predictive search.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SearchQuerySuggestion {

    @JsonProperty("text")
    private String text;

    @JsonProperty("styledText")
    private String styledText;

    @JsonProperty("trackingParameters")
    private String trackingParameters;
}
