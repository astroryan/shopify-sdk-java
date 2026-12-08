package com.shopify.sdk.model.storefront.search;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.storefront.product.StorefrontProduct;
import com.shopify.sdk.model.storefront.collection.StorefrontCollection;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Predictive search result containing products, collections, articles, pages, and queries.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PredictiveSearchResult {

    @JsonProperty("products")
    private List<StorefrontProduct> products;

    @JsonProperty("collections")
    private List<StorefrontCollection> collections;

    @JsonProperty("articles")
    private List<SearchResultArticle> articles;

    @JsonProperty("pages")
    private List<SearchResultPage> pages;

    @JsonProperty("queries")
    private List<SearchQuerySuggestion> queries;
}
