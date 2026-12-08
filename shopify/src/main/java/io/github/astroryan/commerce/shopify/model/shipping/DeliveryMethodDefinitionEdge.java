package io.github.astroryan.commerce.shopify.model.shipping;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * An edge in a delivery method definition connection.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DeliveryMethodDefinitionEdge {

    /**
     * The method definition.
     */
    @JsonProperty("node")
    private DeliveryMethodDefinition node;

    /**
     * A cursor for use in pagination.
     */
    @JsonProperty("cursor")
    private String cursor;
}
