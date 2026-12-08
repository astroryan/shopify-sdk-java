package com.shopify.sdk.model.metaobject;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class MetaobjectEdge {
    private Metaobject node;
    private String cursor;
}
