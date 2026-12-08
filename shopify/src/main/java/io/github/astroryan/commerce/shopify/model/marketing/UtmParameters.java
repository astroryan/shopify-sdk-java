package io.github.astroryan.commerce.shopify.model.marketing;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * UTM parameters for marketing tracking.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UtmParameters {

    @JsonProperty("campaign")
    private String campaign;

    @JsonProperty("content")
    private String content;

    @JsonProperty("medium")
    private String medium;

    @JsonProperty("source")
    private String source;

    @JsonProperty("term")
    private String term;
}
