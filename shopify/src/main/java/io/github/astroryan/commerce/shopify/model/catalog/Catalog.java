package io.github.astroryan.commerce.shopify.model.catalog;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class Catalog {
    private String id;
    private String title;
    private String status;
    private JsonNode priceList;
    private JsonNode publication;
    private String createdAt;
    private String updatedAt;
}
