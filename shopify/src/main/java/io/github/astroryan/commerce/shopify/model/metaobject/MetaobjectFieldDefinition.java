package io.github.astroryan.commerce.shopify.model.metaobject;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.shopify.model.metafield.MetafieldDefinitionType;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class MetaobjectFieldDefinition {
    private String key;
    private String name;
    private String description;
    private MetafieldDefinitionType type;
    private boolean required;
    private JsonNode validations;
}
