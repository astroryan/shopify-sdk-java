package io.github.astroryan.commerce.shopify.model.refund;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents the original line item that was refunded.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RefundedLineItem {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("title")
    private String title;

    @JsonProperty("variantTitle")
    private String variantTitle;

    @JsonProperty("sku")
    private String sku;

    @JsonProperty("quantity")
    private Integer quantity;
}
