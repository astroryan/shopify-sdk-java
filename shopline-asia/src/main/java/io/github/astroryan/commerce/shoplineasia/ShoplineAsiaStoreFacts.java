package io.github.astroryan.commerce.shoplineasia;

import io.github.astroryan.commerce.model.StoreInfo;
import io.github.astroryan.commerce.shoplineasia.openapi.model.Merchant;

import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Map;

/**
 * What the adapter must know about a store before it can read or write text: the language the
 * unified {@code String} fields are in. It is read once per store with Get Merchant and kept by
 * the adapter.
 *
 * @param defaultLanguage as the platform writes it ({@code zh-hant}); null when the merchant has none
 * @param currency        the ISO 4217 code of the store's amounts
 */
record ShoplineAsiaStoreFacts(String defaultLanguage, String currency) {

    /**
     * SHOPLINE Asia has no time zone in its API: every time it sends is UTC, and Get Merchant has
     * the country only. For the countries below, which have one zone each, the zone of the
     * country is reported; for any other country it is UTC.
     *
     * Not confirmed with a live store, and not a fact of the platform: a merchant may run the
     * store in another zone than its country's.
     */
    private static final Map<String, String> ZONE_OF_COUNTRY = Map.of(
        "TW", "Asia/Taipei", "HK", "Asia/Hong_Kong", "MO", "Asia/Macau", "SG", "Asia/Singapore",
        "MY", "Asia/Kuala_Lumpur", "TH", "Asia/Bangkok", "VN", "Asia/Ho_Chi_Minh", "JP", "Asia/Tokyo",
        "PH", "Asia/Manila", "CN", "Asia/Shanghai");

    static ShoplineAsiaStoreFacts of(Merchant merchant) {
        return new ShoplineAsiaStoreFacts(merchant.getDefaultLanguageCode(), merchant.getBaseCurrencyCode());
    }

    static StoreInfo storeInfo(Merchant merchant) {
        String domain = merchant.getCustomDomain() != null && !merchant.getCustomDomain().isBlank()
            ? merchant.getCustomDomain() : merchant.getHandle() + ".shoplineapp.com";
        String language = merchant.getDefaultLanguageCode();
        return new StoreInfo(merchant.getName(), domain, merchant.getBaseCurrencyCode(),
            timeZone(merchant.getBaseCountryCode()),
            language == null ? null : Locale.forLanguageTag(language).toLanguageTag());
    }

    static ZoneId timeZone(String countryCode) {
        String zone = countryCode == null ? null : ZONE_OF_COUNTRY.get(countryCode.toUpperCase(Locale.ROOT));
        return zone == null ? ZoneOffset.UTC : ZoneId.of(zone);
    }
}
