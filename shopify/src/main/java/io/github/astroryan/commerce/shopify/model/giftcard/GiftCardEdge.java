package io.github.astroryan.commerce.shopify.model.giftcard;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class GiftCardEdge {
    private GiftCard node;
    private String cursor;
}
