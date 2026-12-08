package io.github.astroryan.commerce.shopify.model.product;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.DateTime;
import io.github.astroryan.commerce.shopify.model.common.ID;
import io.github.astroryan.commerce.shopify.model.inventory.InventoryItem;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a product variant in Shopify.
 * <p>
 * Weight, SKU tracking, cost and shipping requirements live on {@code inventoryItem},
 * and options are read through {@code selectedOptions}: the former variant fields
 * (weight, weightUnit, requiresShipping, inventoryManagement, fulfillmentService)
 * are not part of any supported API version.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProductVariant {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The title of the product variant.
     */
    @JsonProperty("title")
    private String title;

    /**
     * The display name of the variant, based on the product's title and the variant's title.
     */
    @JsonProperty("displayName")
    private String displayName;

    /**
     * The SKU of the variant.
     */
    @JsonProperty("sku")
    private String sku;

    /**
     * The value of the barcode associated with the product.
     */
    @Deprecated // Deprecated by Shopify in 2026-10: Use `barcodes` instead.
    @JsonProperty("barcode")
    private String barcode;

    /**
     * The price of the product variant in the default shop currency.
     */
    @JsonProperty("price")
    private String price;

    /**
     * The compare-at price of the variant in the default shop currency.
     */
    @JsonProperty("compareAtPrice")
    private String compareAtPrice;

    /**
     * The order of the product variant in the list of product variants.
     */
    @JsonProperty("position")
    private Integer position;

    /**
     * Whether a tax is charged when the product variant is sold.
     */
    @JsonProperty("taxable")
    private Boolean taxable;

    /**
     * Whether the product variant is available for sale.
     */
    @JsonProperty("availableForSale")
    private Boolean availableForSale;

    /**
     * The total sellable quantity of the variant.
     */
    @JsonProperty("inventoryQuantity")
    private Integer inventoryQuantity;

    /**
     * Whether customers are allowed to place an order for the variant when it's out of stock.
     */
    @JsonProperty("inventoryPolicy")
    private ProductVariantInventoryPolicy inventoryPolicy;

    /**
     * The inventory item, which is used to query for inventory information.
     */
    @JsonProperty("inventoryItem")
    private InventoryItem inventoryItem;

    /**
     * The options and their values that this variant has selected.
     */
    @JsonProperty("selectedOptions")
    private List<SelectedOption> selectedOptions;

    /**
     * The date and time when the variant was created.
     */
    @JsonProperty("createdAt")
    private DateTime createdAt;

    /**
     * The date and time when the variant was last modified.
     */
    @JsonProperty("updatedAt")
    private DateTime updatedAt;
}
