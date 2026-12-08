package io.github.astroryan.commerce.shopify.model.storefront.shop;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents payment settings for a shop.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaymentSettings {

    @JsonProperty("acceptedCardBrands")
    private List<String> acceptedCardBrands;

    @JsonProperty("cardVaultUrl")
    private String cardVaultUrl;

    @JsonProperty("countryCode")
    private String countryCode;

    @JsonProperty("currencyCode")
    private String currencyCode;

    @JsonProperty("enabledPresentmentCurrencies")
    private List<String> enabledPresentmentCurrencies;

    @JsonProperty("shopifyPaymentsAccountId")
    private String shopifyPaymentsAccountId;

    @JsonProperty("supportedDigitalWallets")
    private List<String> supportedDigitalWallets;
}
