package io.github.astroryan.commerce.shopify.model.order;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import io.github.astroryan.commerce.shopify.model.common.Weight;
import io.github.astroryan.commerce.shopify.model.refund.MoneyBag;
import io.github.astroryan.commerce.shopify.graphql.scalar.MoneyScalar;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a single line in an order.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrderLineItem {
    
    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;
    
    /**
     * The quantity of the line item.
     */
    @JsonProperty("quantity")
    private Integer quantity;
    
    /**
     * The title of the product.
     */
    @JsonProperty("title")
    private String title;
    
    /**
     * The product variant title of the line item.
     */
    @JsonProperty("variantTitle")
    private String variantTitle;
    
    /**
     * The name of the product variant.
     */
    @JsonProperty("name")
    private String name;
    
    /**
     * The SKU (stock keeping unit) associated with the variant.
     */
    @JsonProperty("sku")
    private String sku;
    
    /**
     * The vendor of the product variant.
     */
    @JsonProperty("vendor")
    private String vendor;
    
    /**
     * The weight of the line item (a Weight object, API version 2026-04 and later).
     */
    @JsonProperty("weight")
    private Weight weight;
    
    /**
     * Whether the line item requires shipping.
     */
    @JsonProperty("requiresShipping")
    private Boolean requiresShipping;
    
    /**
     * Whether the line item is taxable.
     */
    @JsonProperty("taxable")
    private Boolean taxable;
    
    /**
     * Whether the line item is a gift card.
     */
    @Deprecated // Not a field of LineItem in the Admin GraphQL API (2026-01 to 2026-10): use `isGiftCard`.
    @JsonProperty("giftCard")
    private Boolean giftCard;
    
    /**
     * Whether the line item represents the purchase of a gift card.
     */
    @JsonProperty("isGiftCard")
    private Boolean isGiftCard;
    
    /**
     * The fulfillment status of this line item.
     */
    @Deprecated // Deprecated by Shopify: Use `FulfillmentOrderLineItem.remainingQuantity` instead.
    @JsonProperty("fulfillmentStatus")
    private String fulfillmentStatus;
    
    /**
     * The amount available to fulfill, calculated as follows: quantity - fulfillableQuantity - pendingFulfillmentQuantity
     */
    @Deprecated // Deprecated by Shopify: Use `FulfillmentOrderLineItem.remainingQuantity` instead.
    @JsonProperty("fulfillableQuantity")
    private Integer fulfillableQuantity;
    
    /**
     * The total amount available to refund.
     */
    @JsonProperty("refundableQuantity")
    private Integer refundableQuantity;
    
    /**
     * The price of the line item.
     */
    @Deprecated // Deprecated by Shopify: Use `originalUnitPriceSet` instead.
    @JsonProperty("originalUnitPrice")
    private MoneyScalar originalUnitPrice;
    
    /**
     * The discounted price of the line item.
     */
    @Deprecated // Deprecated by Shopify: Use `discountedUnitPriceSet` instead.
    @JsonProperty("discountedUnitPrice")
    private MoneyScalar discountedUnitPrice;
    
    /**
     * The total price of the line item.
     */
    @Deprecated // Not a field of LineItem in the Admin GraphQL API (2026-01 to 2026-10): use `originalTotalSet`.
    @JsonProperty("originalTotalPrice")
    private MoneyScalar originalTotalPrice;
    
    /**
     * The discounted total price of the line item.
     */
    @Deprecated // Not a field of LineItem in the Admin GraphQL API (2026-01 to 2026-10): use `discountedTotalSet`.
    @JsonProperty("discountedTotalPrice")
    private MoneyScalar discountedTotalPrice;
    
    /**
     * The total amount of the discount allocated to the line item.
     */
    @Deprecated // Deprecated by Shopify: Use `totalDiscountSet` instead.
    @JsonProperty("totalDiscount")
    private MoneyScalar totalDiscount;
    
    /**
     * The variant unit price without discounts, in shop and presentment currencies.
     */
    @JsonProperty("originalUnitPriceSet")
    private MoneyBag originalUnitPriceSet;
    
    /**
     * The unit price after line-level discounts, in shop and presentment currencies.
     */
    @JsonProperty("discountedUnitPriceSet")
    private MoneyBag discountedUnitPriceSet;
    
    /**
     * The total price without discounts, in shop and presentment currencies.
     */
    @JsonProperty("originalTotalSet")
    private MoneyBag originalTotalSet;
    
    /**
     * The total price after line-level discounts, in shop and presentment currencies.
     */
    @JsonProperty("discountedTotalSet")
    private MoneyBag discountedTotalSet;
    
    /**
     * The total discount allocated to the line item, in shop and presentment currencies.
     */
    @JsonProperty("totalDiscountSet")
    private MoneyBag totalDiscountSet;
    
    /**
     * List of custom attributes associated to the line item.
     */
    @JsonProperty("customAttributes")
    private List<Attribute> customAttributes;
    
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Attribute {
        
        @JsonProperty("key")
        private String key;
        
        @JsonProperty("value")
        private String value;
    }
}