package io.github.astroryan.commerce.shopify.model.shop;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a shop address.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ShopAddress {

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

    @JsonProperty("phone")
    private String phone;

    @JsonProperty("province")
    private String province;

    @JsonProperty("provinceCode")
    private String provinceCode;

    @JsonProperty("zip")
    private String zip;
}
