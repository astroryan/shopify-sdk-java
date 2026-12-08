package io.github.astroryan.commerce.shopify.model.carttransform;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import lombok.Data;

import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class CartTransformConnection {
    private List<CartTransformEdge> edges;
    private PageInfo pageInfo;
}
