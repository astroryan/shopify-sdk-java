package io.github.astroryan.commerce.shopify.model.storefront.product;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.MoneyV2;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents the price range of a product.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProductPriceRange {

    @JsonProperty("minVariantPrice")
    private MoneyV2 minVariantPrice;

    @JsonProperty("maxVariantPrice")
    private MoneyV2 maxVariantPrice;
}
