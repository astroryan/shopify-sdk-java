package io.github.astroryan.commerce.shopify.model.storefront.search;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Page result from predictive search.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SearchResultPage {

    @JsonProperty("id")
    private String id;

    @JsonProperty("title")
    private String title;

    @JsonProperty("handle")
    private String handle;

    @JsonProperty("url")
    private String url;

    @JsonProperty("trackingParameters")
    private String trackingParameters;
}
