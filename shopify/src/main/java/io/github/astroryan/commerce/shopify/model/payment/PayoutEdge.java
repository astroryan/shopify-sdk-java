package io.github.astroryan.commerce.shopify.model.payment;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.Edge;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * An edge in a payout connection.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class PayoutEdge extends Edge<Payout> {

    @JsonProperty("node")
    private Payout node;

    @JsonProperty("cursor")
    private String cursor;
}
