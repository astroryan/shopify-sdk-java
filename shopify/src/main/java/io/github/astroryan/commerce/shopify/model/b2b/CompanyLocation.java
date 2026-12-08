package io.github.astroryan.commerce.shopify.model.b2b;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.Count;
import io.github.astroryan.commerce.shopify.model.common.DateTime;
import io.github.astroryan.commerce.shopify.model.common.ID;
import io.github.astroryan.commerce.shopify.model.customer.CustomerAddress;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a location for a B2B company.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CompanyLocation {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The name of the location.
     */
    @JsonProperty("name")
    private String name;

    /**
     * The external ID for the location.
     */
    @JsonProperty("externalId")
    private String externalId;

    /**
     * The locale of the location.
     */
    @JsonProperty("locale")
    private String locale;

    /**
     * The phone number for the location.
     */
    @JsonProperty("phone")
    private String phone;

    /**
     * A note about the location.
     */
    @JsonProperty("note")
    private String note;

    /**
     * The billing address.
     */
    @JsonProperty("billingAddress")
    private CompanyAddress billingAddress;

    /**
     * The shipping address.
     */
    @JsonProperty("shippingAddress")
    private CompanyAddress shippingAddress;

    /**
     * Whether tax is exempt.
     */
    @Deprecated // Deprecated by Shopify: Use `taxSettings` instead.
    @JsonProperty("taxExemptions")
    private java.util.List<String> taxExemptions;

    /**
     * The number of orders.
     */
    @JsonProperty("ordersCount")
    private Count ordersCount;

    /**
     * The date and time when the location was created.
     */
    @JsonProperty("createdAt")
    private DateTime createdAt;

    /**
     * The date and time when the location was last updated.
     */
    @JsonProperty("updatedAt")
    private DateTime updatedAt;

    /**
     * The company this location belongs to.
     */
    @JsonProperty("company")
    private Company company;
}
