package io.github.astroryan.commerce.api.standin;

/** Stand-in for {@code io.github.astroryan.commerce.StoreRef}. */
public record StoreRef(Platform platform, String storeId) {

    public static StoreRef of(Platform platform, String storeId) {
        return new StoreRef(platform, storeId);
    }
}
