package io.github.astroryan.commerce.shopify.model.storefront.search;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.storefront.product.StorefrontProduct;
import io.github.astroryan.commerce.shopify.model.storefront.collection.StorefrontCollection;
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
