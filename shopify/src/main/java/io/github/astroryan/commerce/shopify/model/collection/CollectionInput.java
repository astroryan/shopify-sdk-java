package io.github.astroryan.commerce.shopify.model.collection;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Input for creating or updating a collection.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CollectionInput {

    @JsonProperty("title")
    private String title;

    @JsonProperty("handle")
    private String handle;

    @JsonProperty("descriptionHtml")
    private String descriptionHtml;

    @JsonProperty("sortOrder")
    private CollectionSortOrder sortOrder;

    @JsonProperty("templateSuffix")
    private String templateSuffix;

    @JsonProperty("image")
    private CollectionImageInput image;

    @JsonProperty("seo")
    private CollectionSeoInput seo;

    @JsonProperty("ruleSet")
    private CollectionRuleSetInput ruleSet;

    @JsonProperty("products")
    private List<String> products;
}
