package io.github.astroryan.commerce.shopify.model.b2b;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.Count;
import io.github.astroryan.commerce.shopify.model.common.DateTime;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a company in Shopify's B2B commerce.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Company {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The name of the company.
     */
    @JsonProperty("name")
    private String name;

    /**
     * The company's external ID.
     */
    @JsonProperty("externalId")
    private String externalId;

    /**
     * A note about the company.
     */
    @JsonProperty("note")
    private String note;

    /**
     * The main contact for the company.
     */
    @JsonProperty("mainContact")
    private CompanyContact mainContact;

    /**
     * The number of contacts.
     */
    @JsonProperty("contactsCount")
    private Count contactsCount;

    /**
     * The number of locations.
     */
    @JsonProperty("locationsCount")
    private Count locationsCount;

    /**
     * The number of orders.
     */
    @JsonProperty("ordersCount")
    private Count ordersCount;

    /**
     * The date and time when the company was created.
     */
    @JsonProperty("createdAt")
    private DateTime createdAt;

    /**
     * The date and time when the company was last updated.
     */
    @JsonProperty("updatedAt")
    private DateTime updatedAt;

    /**
     * The contacts for the company.
     */
    @JsonProperty("contacts")
    private CompanyContactConnection contacts;

    /**
     * The locations for the company.
     */
    @JsonProperty("locations")
    private CompanyLocationConnection locations;
}
