package io.github.astroryan.commerce.shopify.model.customer;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for a mailing address.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class MailingAddressInput {

    /**
     * The first line of the address. Typically the street address or PO Box number.
     */
    @JsonProperty("address1")
    private String address1;

    /**
     * The second line of the address. Typically the number of the apartment, suite, or unit.
     */
    @JsonProperty("address2")
    private String address2;

    /**
     * The name of the city, district, village, or town.
     */
    @JsonProperty("city")
    private String city;

    /**
     * The name of the customer's company or organization.
     */
    @JsonProperty("company")
    private String company;

    /**
     * The two-letter code for the country of the address.
     */
    @JsonProperty("countryCode")
    private String countryCode;

    /**
     * The first name of the customer.
     */
    @JsonProperty("firstName")
    private String firstName;

    /**
     * The last name of the customer.
     */
    @JsonProperty("lastName")
    private String lastName;

    /**
     * A unique phone number for the customer.
     */
    @JsonProperty("phone")
    private String phone;

    /**
     * The code for the region of the address, such as the province, state, or district.
     */
    @JsonProperty("provinceCode")
    private String provinceCode;

    /**
     * The zip or postal code of the address.
     */
    @JsonProperty("zip")
    private String zip;
}
