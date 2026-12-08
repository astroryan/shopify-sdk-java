package io.github.astroryan.commerce.shopify.model.customer;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a customer's payment method.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CustomerPaymentMethod {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The payment instrument for this payment method.
     */
    @JsonProperty("instrument")
    private CustomerPaymentInstrument instrument;

    /**
     * The URL to revoke this payment method.
     */
    @Deprecated // Not a field of CustomerPaymentMethod in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("revokeUrl")
    private String revokeUrl;

    /**
     * Whether this is the customer's default payment method.
     */
    @Deprecated // Not a field of CustomerPaymentMethod in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("isDefault")
    private Boolean isDefault;
}
