package io.github.astroryan.commerce.shopify.model.collection;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.Count;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * Represents a collection in Shopify.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Collection {

    @JsonProperty("id")
    private ID id;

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

    @JsonProperty("productsCount")
    private Count productsCount;

    @JsonProperty("image")
    private CollectionImage image;

    @JsonProperty("seo")
    private CollectionSeo seo;

    @Deprecated // Deprecated by Shopify: Use `sources` instead.
    @JsonProperty("ruleSet")
    private CollectionRuleSet ruleSet;

    @JsonProperty("updatedAt")
    private OffsetDateTime updatedAt;

    @Deprecated // Not a field of Collection in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("publishedAt")
    private OffsetDateTime publishedAt;
}
