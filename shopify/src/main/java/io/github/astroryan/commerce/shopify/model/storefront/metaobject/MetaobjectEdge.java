package io.github.astroryan.commerce.shopify.model.storefront.metaobject;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Metaobject edge for pagination.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MetaobjectEdge {

    @JsonProperty("cursor")
    private String cursor;

    @JsonProperty("node")
    private Metaobject node;
}
