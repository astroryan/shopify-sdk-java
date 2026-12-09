package io.github.astroryan.commerce.shoplineasia;

import io.github.astroryan.commerce.model.Money;

import java.math.BigDecimal;

/**
 * Reads an amount of SHOPLINE Asia: {@code dollars} with {@code currency_iso}, never {@code cents}.
 * For a currency the platform treats as having no decimals {@code cents} is not multiplied
 * (TWD: {@code "cents": 1000, "dollars": 1000}), while for the others it is
 * (HKD: {@code "cents": 1000, "dollars": 10}); {@code dollars} is the amount in both.
 *
 * Not confirmed with a live store: the documentation shows the two forms only in examples
 * (https://open-api.docs.shoplineapp.com/docs/webhook-topic-and-payload-examples, the payloads of
 * {@code product/create} and {@code product/remove}, read 2026-12-09).
 */
final class ShoplineAsiaMoney {

    private ShoplineAsiaMoney() {
    }

    /** Null when the platform sent no amount or no currency. */
    static Money of(io.github.astroryan.commerce.shoplineasia.openapi.model.Money money) {
        return money == null || money.getDollars() == null || money.getCurrencyIso() == null
            ? null : new Money(money.getDollars(), money.getCurrencyIso());
    }

    static BigDecimal amount(io.github.astroryan.commerce.shoplineasia.openapi.model.Money money) {
        return money == null ? null : money.getDollars();
    }

    /** An amount that is not set is sent as zero ({@code price_sale} of a product that is not on sale). */
    static boolean isSet(io.github.astroryan.commerce.shoplineasia.openapi.model.Money money) {
        return money != null && money.getDollars() != null && money.getDollars().signum() > 0;
    }
}
