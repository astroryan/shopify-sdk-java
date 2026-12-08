package io.github.astroryan.commerce.shopify.model.storefront.cart;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.storefront.common.MailingAddressInput;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Input for cart buyer identity.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CartBuyerIdentityInput {

    @JsonProperty("email")
    private String email;

    @JsonProperty("phone")
    private String phone;

    @JsonProperty("customerAccessToken")
    private String customerAccessToken;

    @JsonProperty("countryCode")
    private String countryCode;

    @Deprecated // Not a field of CartBuyerIdentityInput in the Storefront API (2026-01 to 2026-10).
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonProperty("deliveryAddressPreferences")
    private List<MailingAddressInput> deliveryAddressPreferences;
}
