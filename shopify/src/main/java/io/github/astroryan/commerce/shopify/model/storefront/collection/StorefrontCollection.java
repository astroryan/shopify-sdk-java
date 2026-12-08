package com.shopify.sdk.model.storefront.collection;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.storefront.common.StorefrontImage;
import com.shopify.sdk.model.storefront.common.StorefrontSeo;
import com.shopify.sdk.model.storefront.product.StorefrontProductConnection;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * Represents a collection in the Storefront API.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StorefrontCollection {

    @JsonProperty("id")
    private String id;

    @JsonProperty("handle")
    private String handle;

    @JsonProperty("title")
    private String title;

    @JsonProperty("description")
    private String description;

    @JsonProperty("descriptionHtml")
    private String descriptionHtml;

    @JsonProperty("image")
    private StorefrontImage image;

    @JsonProperty("products")
    private StorefrontProductConnection products;

    @JsonProperty("seo")
    private StorefrontSeo seo;

    @JsonProperty("updatedAt")
    private OffsetDateTime updatedAt;

    @JsonProperty("onlineStoreUrl")
    private String onlineStoreUrl;
}
