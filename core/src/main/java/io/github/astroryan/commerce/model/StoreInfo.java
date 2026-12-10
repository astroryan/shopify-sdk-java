package io.github.astroryan.commerce.model;

import java.time.ZoneId;

/**
 * Facts about the store.
 *
 * @param currency the ISO 4217 code of the store's currency
 * @param timeZone the store's time zone; null on a platform that has none (SHOPLINE Asia, unless the
 *                 application configured one). It is never a guess
 * @param defaultLocale a BCP 47 language tag
 */
public record StoreInfo(String name, String domain, String currency, ZoneId timeZone, String defaultLocale) {

    /** The record's text with the addresses in it cut down to scheme, host and path ({@link DiagnosticText}). */
    @Override
    public String toString() {
        return DiagnosticText.of(this);
    }
}
