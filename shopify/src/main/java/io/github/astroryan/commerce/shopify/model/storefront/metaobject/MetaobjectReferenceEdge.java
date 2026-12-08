package io.github.astroryan.commerce.shopify.model.storefront.metaobject;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Metaobject reference edge for pagination.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MetaobjectReferenceEdge {

    @JsonProperty("cursor")
    private String cursor;

    @JsonProperty("node")
    private Object node;
}
