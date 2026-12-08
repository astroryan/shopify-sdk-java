package com.shopify.sdk.model.customer;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.DateTime;
import com.shopify.sdk.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents the last order placed by a customer.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CustomerLastOrder {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The name of the order.
     */
    @JsonProperty("name")
    private String name;

    /**
     * The date and time when the order was created.
     */
    @JsonProperty("createdAt")
    private DateTime createdAt;
}
