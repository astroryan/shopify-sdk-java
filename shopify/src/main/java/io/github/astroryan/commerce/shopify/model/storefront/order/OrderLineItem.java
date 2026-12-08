package io.github.astroryan.commerce.shopify.model.storefront.order;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.MoneyV2;
import io.github.astroryan.commerce.shopify.model.storefront.product.ProductVariant;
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
