package io.github.astroryan.commerce.shopify.model.savedsearch;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class SavedSearch {
    private String id;
    private String name;
    private String query;
    private String resourceType;
    private JsonNode filters;
}
