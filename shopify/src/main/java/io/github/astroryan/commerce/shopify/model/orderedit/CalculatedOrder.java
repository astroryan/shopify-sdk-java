package io.github.astroryan.commerce.shopify.model.orderedit;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class CalculatedOrder {
    private String id;
    private JsonNode originalOrder;
    private JsonNode addedLineItems;
    private JsonNode subtotalPriceSet;
}
