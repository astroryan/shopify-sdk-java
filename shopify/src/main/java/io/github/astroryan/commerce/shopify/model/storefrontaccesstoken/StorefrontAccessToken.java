package io.github.astroryan.commerce.shopify.model.storefrontaccesstoken;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class StorefrontAccessToken {
    private String id;
    private String title;
    private String accessToken;
    private String createdAt;
}
