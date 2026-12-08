package io.github.astroryan.commerce.model;

import java.time.ZoneId;

/**
 * Facts about the store.
 *
 * @param currency the ISO 4217 code of the store's currency
 * @param defaultLocale a BCP 47 language tag
 */
public record StoreInfo(String name, String domain, String currency, ZoneId timeZone, String defaultLocale) {
}
