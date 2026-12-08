package io.github.astroryan.commerce.shopify.model.storefront.shop;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a shop policy.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ShopPolicy {

    @JsonProperty("id")
    private String id;

    @JsonProperty("title")
    private String title;

    @JsonProperty("body")
    private String body;

    @JsonProperty("handle")
    private String handle;

    @JsonProperty("url")
    private String url;
}
