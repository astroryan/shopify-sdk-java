package com.shopify.sdk.model.storefront.product;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.MoneyV2;
import com.shopify.sdk.model.storefront.collection.StorefrontCollectionConnection;
import com.shopify.sdk.model.storefront.common.StorefrontImage;
import com.shopify.sdk.model.storefront.common.StorefrontSeo;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Represents a product in the Storefront API.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StorefrontProduct {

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

    @JsonProperty("vendor")
    private String vendor;

    @JsonProperty("productType")
    private String productType;

    @JsonProperty("tags")
    private List<String> tags;

    @JsonProperty("availableForSale")
    private Boolean availableForSale;

    @JsonProperty("createdAt")
    private OffsetDateTime createdAt;

    @JsonProperty("updatedAt")
    private OffsetDateTime updatedAt;

    @JsonProperty("publishedAt")
    private OffsetDateTime publishedAt;

    @JsonProperty("onlineStoreUrl")
    private String onlineStoreUrl;

    @JsonProperty("featuredImage")
    private StorefrontImage featuredImage;

    @JsonProperty("images")
    private StorefrontImageConnection images;

    @JsonProperty("variants")
    private ProductVariantConnection variants;

    @JsonProperty("options")
    private List<ProductOption> options;

    @JsonProperty("priceRange")
    private ProductPriceRange priceRange;

    @JsonProperty("compareAtPriceRange")
    private ProductPriceRange compareAtPriceRange;

    @JsonProperty("seo")
    private StorefrontSeo seo;

    @JsonProperty("totalInventory")
    private Integer totalInventory;

    @JsonProperty("requiresSellingPlan")
    private Boolean requiresSellingPlan;

    @JsonProperty("sellingPlanGroups")
    private SellingPlanGroupConnection sellingPlanGroups;

    @JsonProperty("collections")
    private StorefrontCollectionConnection collections;
}
