package com.shopify.sdk.model.storefront.order;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.MoneyV2;
import com.shopify.sdk.model.storefront.product.ProductVariant;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents an order line item in the Storefront API.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrderLineItem {

    @JsonProperty("title")
    private String title;

    @JsonProperty("quantity")
    private Integer quantity;

    @JsonProperty("currentQuantity")
    private Integer currentQuantity;

    @JsonProperty("originalTotalPrice")
    private MoneyV2 originalTotalPrice;

    @JsonProperty("discountedTotalPrice")
    private MoneyV2 discountedTotalPrice;

    @JsonProperty("variant")
    private ProductVariant variant;

    @JsonProperty("customAttributes")
    private List<OrderAttribute> customAttributes;
}
