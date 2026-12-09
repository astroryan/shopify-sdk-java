package io.github.astroryan.commerce.shoplineglobal.adapter;

import io.github.astroryan.commerce.model.Money;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;

/**
 * How the scalar values of SHOPLINE global's Admin REST are read. The stored specification types IDs, amounts
 * and times as plain strings; the formats here are the ones of its examples.
 */
final class ShoplineGlobalValues {

    private ShoplineGlobalValues() {
    }

    /** Null for a missing or empty text; SHOPLINE writes {@code ""} where a value is not set. */
    static String text(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    /**
     * A time: {@code 2024-10-21T11:32:56+08:00} in nearly every example. One example (the fulfillment that
     * "create a fulfillment" returns) has the milliseconds since 1970 instead, so digits alone are read as that.
     */
    static Instant instant(String value) {
        if (text(value) == null) {
            return null;
        }
        if (value.chars().allMatch(Character::isDigit)) {
            return Instant.ofEpochMilli(Long.parseLong(value));
        }
        return OffsetDateTime.parse(value).toInstant();
    }

    /** A time as a query parameter: ISO 8601 in UTC. */
    static String parameter(Instant time) {
        return time == null ? null : time.toString();
    }

    /** An amount such as {@code "274.72"}; null when there is none or no currency to give it. */
    static Money money(String amount, String currency) {
        if (text(amount) == null || text(currency) == null) {
            return null;
        }
        return new Money(new BigDecimal(amount), currency);
    }

    /** An amount as SHOPLINE takes it: a plain decimal text without a currency. */
    static String amount(Money money) {
        return money == null ? null : money.amount().toPlainString();
    }
}
