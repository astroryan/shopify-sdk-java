package io.github.astroryan.commerce.cafe24.ext;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.RequestScopeExtension;

/**
 * The shop of a mall a request is for. A mall has one shop per language or market, numbered by
 * {@code shop_no}; without this scope Cafe24 uses shop 1.
 *
 * <p>The scope travels on request and query objects ({@code ProductQuery.builder().scope(Cafe24Shop.of(2))}).
 * An operation that takes only IDs ({@code get}, {@code delete}, the variant and inventory reads,
 * {@code fulfillments().list}, {@code storeInfo()}) cannot carry it and works on shop 1; for another
 * shop there, use the native client.
 */
public record Cafe24Shop(int shopNo) implements RequestScopeExtension {

    public Cafe24Shop {
        if (shopNo < 1) {
            throw new IllegalArgumentException("shopNo starts at 1: " + shopNo);
        }
    }

    public static Cafe24Shop of(int shopNo) {
        return new Cafe24Shop(shopNo);
    }

    @Override
    @JsonIgnore
    public Platform platform() {
        return Platform.CAFE24;
    }
}
