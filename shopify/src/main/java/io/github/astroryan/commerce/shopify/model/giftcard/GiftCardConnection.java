package io.github.astroryan.commerce.shopify.model.giftcard;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import lombok.Data;

import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class GiftCardConnection {
    private List<GiftCardEdge> edges;
    private PageInfo pageInfo;
}
