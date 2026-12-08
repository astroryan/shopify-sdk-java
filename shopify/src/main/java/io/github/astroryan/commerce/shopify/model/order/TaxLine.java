package io.github.astroryan.commerce.shopify.model.order;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.graphql.scalar.MoneyScalar;
import io.github.astroryan.commerce.shopify.model.refund.MoneyBag;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a tax line for an order.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TaxLine {
    
    /**
     * Whether the channel that submitted the tax line is liable for remitting.
     */
    @JsonProperty("channelLiable")
    private Boolean channelLiable;
    
    /**
     * The amount of tax to be charged.
     */
    @Deprecated // Deprecated by Shopify: Use `priceSet` instead.
    @JsonProperty("price")
    private MoneyScalar price;
    
    /**
     * The amount of tax, in shop and presentment currencies, after discounts and before returns.
     */
    @JsonProperty("priceSet")
    private MoneyBag priceSet;
    
    /**
     * The proportion of the line item price that the tax represents as a decimal.
     */
    @JsonProperty("rate")
    private Double rate;
    
    /**
     * The proportion of the line item price that the tax represents as a percentage.
     */
    @JsonProperty("ratePercentage")
    private Double ratePercentage;
    
    /**
     * The name of the tax.
     */
    @JsonProperty("title")
    private String title;
}