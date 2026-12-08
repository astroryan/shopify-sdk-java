package io.github.astroryan.commerce.shopify.model.storefront.shop;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.storefront.common.StorefrontImage;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a shop in the Storefront API.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StorefrontShop {

    @JsonProperty("id")
    private String id;

    @JsonProperty("name")
    private String name;

    @JsonProperty("description")
    private String description;

    @JsonProperty("brand")
    private Brand brand;

    @JsonProperty("primaryDomain")
    private Domain primaryDomain;

    @JsonProperty("moneyFormat")
    private String moneyFormat;

    @JsonProperty("paymentSettings")
    private PaymentSettings paymentSettings;

    @JsonProperty("shipsToCountries")
    private List<String> shipsToCountries;

    @JsonProperty("privacyPolicy")
    private ShopPolicy privacyPolicy;

    @JsonProperty("refundPolicy")
    private ShopPolicy refundPolicy;

    @JsonProperty("shippingPolicy")
    private ShopPolicy shippingPolicy;

    @JsonProperty("termsOfService")
    private ShopPolicy termsOfService;

    @JsonProperty("subscriptionPolicy")
    private ShopPolicy subscriptionPolicy;
}
