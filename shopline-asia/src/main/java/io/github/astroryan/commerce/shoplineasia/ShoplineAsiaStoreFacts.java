package io.github.astroryan.commerce.shoplineasia;

import io.github.astroryan.commerce.model.StoreInfo;
import io.github.astroryan.commerce.shoplineasia.openapi.model.Merchant;

import java.time.ZoneId;
import java.util.Locale;

/**
 * What the adapter must know about a store before it can read or write text: the language the
 * unified {@code String} fields are in. It is read once per store with Get Merchant and kept by
 * the adapter.
 *
 * @param defaultLanguage as the platform writes it ({@code zh-hant}); null when the merchant has none
 * @param currency        the ISO 4217 code of the store's amounts
 */
record ShoplineAsiaStoreFacts(String defaultLanguage, String currency) {

    static ShoplineAsiaStoreFacts of(Merchant merchant) {
        return new ShoplineAsiaStoreFacts(merchant.getDefaultLanguageCode(), merchant.getBaseCurrencyCode());
    }

    /**
     * SHOPLINE Asia has no time zone in its API: every time it sends is UTC, and Get Merchant has
     * the country only. The zone of the store is therefore the one the application configured
     * ({@code ShoplineAsiaApp.timeZone}), and null without it. It is never derived from the
     * country: a merchant may run the store in another zone than its country's, and a guess would
     * look like a fact of the platform.
     *
     * @param configured the zone of the application's configuration, or null
     */
    static StoreInfo storeInfo(Merchant merchant, ZoneId configured) {
        String domain = merchant.getCustomDomain() != null && !merchant.getCustomDomain().isBlank()
            ? merchant.getCustomDomain() : merchant.getHandle() + ".shoplineapp.com";
        String language = merchant.getDefaultLanguageCode();
        return new StoreInfo(merchant.getName(), domain, merchant.getBaseCurrencyCode(), configured,
            language == null ? null : Locale.forLanguageTag(language).toLanguageTag());
    }
}
