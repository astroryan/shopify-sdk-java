package io.github.astroryan.commerce.shopify.model.b2b;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents an address for a B2B company.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CompanyAddress {

    /**
     * The first line of the address.
     */
    @JsonProperty("address1")
    private String address1;

    /**
     * The second line of the address.
     */
    @JsonProperty("address2")
    private String address2;

    /**
     * The city.
     */
    @JsonProperty("city")
    private String city;

    /**
     * The company name.
     */
    @JsonProperty("companyName")
    private String companyName;

    /**
     * The country.
     */
    @JsonProperty("country")
    private String country;

    /**
     * The country code.
     */
    @JsonProperty("countryCode")
    private String countryCode;

    /**
     * The first name.
     */
    @JsonProperty("firstName")
    private String firstName;

    /**
     * The last name.
     */
    @JsonProperty("lastName")
    private String lastName;

    /**
     * The phone number.
     */
    @JsonProperty("phone")
    private String phone;

    /**
     * The province.
     */
    @JsonProperty("province")
    private String province;

    /**
     * The recipient.
     */
    @JsonProperty("recipient")
    private String recipient;

    /**
     * The zip code.
     */
    @JsonProperty("zip")
    private String zip;

    /**
     * The zone code.
     */
    @JsonProperty("zoneCode")
    private String zoneCode;
}
