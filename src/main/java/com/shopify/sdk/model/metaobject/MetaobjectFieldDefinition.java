package com.shopify.sdk.model.metaobject;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.shopify.sdk.model.metafield.MetafieldDefinitionType;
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
