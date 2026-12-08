package io.github.astroryan.commerce.shopify.model.storefront.common;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a mailing address in the Storefront API.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MailingAddress {

    @JsonProperty("id")
    private String id;

    @JsonProperty("address1")
    private String address1;

    @JsonProperty("address2")
    private String address2;

    @JsonProperty("city")
    private String city;

    @JsonProperty("company")
    private String company;

    @JsonProperty("country")
    private String country;

    @JsonProperty("countryCodeV2")
    private String countryCodeV2;

    @JsonProperty("firstName")
    private String firstName;

    @JsonProperty("lastName")
    private String lastName;

    @JsonProperty("name")
    private String name;

    @JsonProperty("phone")
    private String phone;

    @JsonProperty("province")
    private String province;

    @JsonProperty("provinceCode")
    private String provinceCode;

    @JsonProperty("zip")
    private String zip;

    @JsonProperty("formatted")
    private String[] formatted;

    @JsonProperty("formattedArea")
    private String formattedArea;

    @JsonProperty("latitude")
    private Double latitude;

    @JsonProperty("longitude")
    private Double longitude;
}
