package com.shopify.sdk.model.metaobject;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class MetaobjectDefinition {
    private String id;
    private String type;
    private String name;
    private String description;
    private List<MetaobjectFieldDefinition> fieldDefinitions;
}
