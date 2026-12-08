package io.github.astroryan.commerce.shopify.model.metaobject;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class MetaobjectField {
    private String key;
    private String value;
    private String type;
}
