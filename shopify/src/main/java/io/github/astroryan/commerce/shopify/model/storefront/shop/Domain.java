package io.github.astroryan.commerce.shopify.model.storefront.shop;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a domain in the Storefront API.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Domain {

    @JsonProperty("host")
    private String host;

    @JsonProperty("url")
    private String url;

    @JsonProperty("sslEnabled")
    private Boolean sslEnabled;
}
