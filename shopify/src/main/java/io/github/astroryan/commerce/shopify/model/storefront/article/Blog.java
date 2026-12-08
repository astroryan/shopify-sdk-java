package io.github.astroryan.commerce.shopify.model.storefront.article;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.storefront.common.StorefrontSeo;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Storefront blog.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Blog {

    @JsonProperty("id")
    private String id;

    @JsonProperty("title")
    private String title;

    @JsonProperty("handle")
    private String handle;

    @JsonProperty("seo")
    private StorefrontSeo seo;

    @Deprecated // Not a field of Blog in the Storefront API (2026-01 to 2026-10).
    @JsonProperty("url")
    private String url;

    @JsonProperty("onlineStoreUrl")
    private String onlineStoreUrl;

    @JsonProperty("articles")
    private ArticleConnection articles;
}
