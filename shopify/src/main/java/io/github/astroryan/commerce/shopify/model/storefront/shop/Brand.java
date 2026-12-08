package com.shopify.sdk.model.storefront.shop;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.storefront.common.StorefrontImage;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a brand in the Storefront API.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Brand {

    @JsonProperty("logo")
    private StorefrontImage logo;

    @JsonProperty("squareLogo")
    private StorefrontImage squareLogo;

    @JsonProperty("coverImage")
    private StorefrontImage coverImage;

    @JsonProperty("shortDescription")
    private String shortDescription;

    @JsonProperty("slogan")
    private String slogan;

    @JsonProperty("colors")
    private BrandColors colors;
}
