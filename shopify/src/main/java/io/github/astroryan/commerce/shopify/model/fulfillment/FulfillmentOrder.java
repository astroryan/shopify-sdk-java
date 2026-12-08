package io.github.astroryan.commerce.shopify.model.fulfillment;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class FulfillmentOrder {
    private String id;
    private String status;
    private String requestStatus;
    private JsonNode assignedLocation;
    private JsonNode destination;
    private JsonNode lineItems;
    private JsonNode fulfillments;
    private String createdAt;
    private String updatedAt;
}
