package io.github.astroryan.commerce.shopify.model.storefront.customer;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.storefront.common.MailingAddress;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Represents a customer in the Storefront API.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StorefrontCustomer {

    @JsonProperty("id")
    private String id;

    @JsonProperty("email")
    private String email;

    @JsonProperty("firstName")
    private String firstName;

    @JsonProperty("lastName")
    private String lastName;

    @JsonProperty("displayName")
    private String displayName;

    @JsonProperty("phone")
    private String phone;

    @JsonProperty("acceptsMarketing")
    private Boolean acceptsMarketing;

    @JsonProperty("createdAt")
    private OffsetDateTime createdAt;

    @JsonProperty("updatedAt")
    private OffsetDateTime updatedAt;

    @JsonProperty("defaultAddress")
    private MailingAddress defaultAddress;

    @JsonProperty("addresses")
    private MailingAddressConnection addresses;

    @JsonProperty("orders")
    private StorefrontOrderConnection orders;

    @JsonProperty("tags")
    private List<String> tags;

    @JsonProperty("numberOfOrders")
    private String numberOfOrders;
}
