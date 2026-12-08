package io.github.astroryan.commerce.shopify.model.shop;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a shop domain.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ShopDomain {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("host")
    private String host;

    @JsonProperty("url")
    private String url;

    @JsonProperty("sslEnabled")
    private Boolean sslEnabled;
}
