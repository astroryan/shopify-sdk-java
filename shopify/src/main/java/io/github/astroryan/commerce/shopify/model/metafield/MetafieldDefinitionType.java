package io.github.astroryan.commerce.shopify.model.metafield;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

/**
 * The type of a metafield or metaobject field definition.
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class MetafieldDefinitionType {
    private String name;
    private String category;
}
