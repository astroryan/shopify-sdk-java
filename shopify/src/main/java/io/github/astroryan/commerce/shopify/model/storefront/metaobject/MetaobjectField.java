package io.github.astroryan.commerce.shopify.model.storefront.metaobject;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * A field on a metaobject.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MetaobjectField {

    @JsonProperty("key")
    private String key;

    @JsonProperty("value")
    private String value;

    @JsonProperty("type")
    private String type;

    @JsonProperty("reference")
    private Object reference;

    @JsonProperty("references")
    private MetaobjectReferenceConnection references;
}
