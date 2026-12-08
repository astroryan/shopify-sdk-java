package io.github.astroryan.commerce.shopify.model.storefront.shop;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents brand colors.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class BrandColors {

    @JsonProperty("primary")
    private List<BrandColorGroup> primary;

    @JsonProperty("secondary")
    private List<BrandColorGroup> secondary;
}
