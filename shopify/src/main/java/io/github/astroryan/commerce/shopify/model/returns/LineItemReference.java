package io.github.astroryan.commerce.shopify.model.returns;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Reference to a line item.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LineItemReference {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("title")
    private String title;

    @JsonProperty("variantTitle")
    private String variantTitle;

    @JsonProperty("sku")
    private String sku;
}
