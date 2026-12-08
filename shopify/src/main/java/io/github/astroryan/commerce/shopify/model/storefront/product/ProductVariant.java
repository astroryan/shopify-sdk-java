package io.github.astroryan.commerce.shopify.model.storefront.product;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.MoneyV2;
import io.github.astroryan.commerce.shopify.model.storefront.common.StorefrontImage;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a product variant in the Storefront API.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProductVariant {

    @JsonProperty("id")
    private String id;

    @JsonProperty("title")
    private String title;

    @JsonProperty("sku")
    private String sku;

    @JsonProperty("barcode")
    private String barcode;

    @JsonProperty("availableForSale")
    private Boolean availableForSale;

    @JsonProperty("currentlyNotInStock")
    private Boolean currentlyNotInStock;

    @JsonProperty("quantityAvailable")
    private Integer quantityAvailable;

    @JsonProperty("requiresShipping")
    private Boolean requiresShipping;

    @JsonProperty("weight")
    private Double weight;

    @JsonProperty("weightUnit")
    private String weightUnit;

    @JsonProperty("price")
    private MoneyV2 price;

    @JsonProperty("compareAtPrice")
    private MoneyV2 compareAtPrice;

    @JsonProperty("unitPrice")
    private MoneyV2 unitPrice;

    @JsonProperty("unitPriceMeasurement")
    private UnitPriceMeasurement unitPriceMeasurement;

    @JsonProperty("image")
    private StorefrontImage image;

    @JsonProperty("selectedOptions")
    private List<SelectedOption> selectedOptions;

    @JsonProperty("product")
    private StorefrontProduct product;

    @JsonProperty("sellingPlanAllocations")
    private SellingPlanAllocationConnection sellingPlanAllocations;
}
