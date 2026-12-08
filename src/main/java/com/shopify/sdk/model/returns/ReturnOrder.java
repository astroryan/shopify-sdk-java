package com.shopify.sdk.model.returns;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Reference to the order associated with a return.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReturnOrder {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("name")
    private String name;
}
