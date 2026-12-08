package io.github.astroryan.commerce.shopify.model.metaobject;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class Metaobject {
    private String id;
    private String type;
    private String handle;
    private String displayName;
    private JsonNode capabilities;
    private List<MetaobjectField> fields;
    private String updatedAt;
}
