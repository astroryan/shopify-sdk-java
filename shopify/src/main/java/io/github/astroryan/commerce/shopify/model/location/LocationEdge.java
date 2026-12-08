package io.github.astroryan.commerce.shopify.model.location;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class LocationEdge {
    private Location node;
    private String cursor;
}
