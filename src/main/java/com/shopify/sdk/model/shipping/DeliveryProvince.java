package com.shopify.sdk.model.shipping;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a province in a delivery country.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DeliveryProvince {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The province code.
     */
    @JsonProperty("code")
    private String code;

    /**
     * The province name.
     */
    @JsonProperty("name")
    private String name;
}
