package io.github.astroryan.commerce.shopify.model.subscription;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Reference to a customer in a subscription.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SubscriptionCustomer {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("email")
    private String email;

    @JsonProperty("firstName")
    private String firstName;

    @JsonProperty("lastName")
    private String lastName;
}
