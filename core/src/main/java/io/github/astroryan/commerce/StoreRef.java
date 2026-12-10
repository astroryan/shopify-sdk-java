package io.github.astroryan.commerce;

import java.util.Objects;

/**
 * Identifies one store. It is the key of tokens, throttles and listener events.
 *
 * @param storeId Shopify: the shop domain; SHOPLINE global: the store handle; SHOPLINE Asia: the
 *                merchant ID; Cafe24: the mall ID
 */
public record StoreRef(Platform platform, String storeId) {

    public StoreRef {
        Objects.requireNonNull(platform, "platform");
        if (storeId == null || storeId.isBlank()) {
            throw new IllegalArgumentException("storeId must not be blank");
        }
    }

    public static StoreRef of(Platform platform, String storeId) {
        return new StoreRef(platform, storeId);
    }
}
