package io.github.astroryan.commerce.shopify.model.storefront.customer;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * Represents a customer access token.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CustomerAccessToken {

    @JsonProperty("accessToken")
    private String accessToken;

    @JsonProperty("expiresAt")
    private OffsetDateTime expiresAt;
}
