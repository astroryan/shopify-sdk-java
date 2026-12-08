package io.github.astroryan.commerce.api.standin;

/** Stand-in for {@code io.github.astroryan.commerce.Platform}. */
public enum Platform {
    SHOPIFY("shopify"),
    SHOPLINE_GLOBAL("shopline-global"),
    SHOPLINE_ASIA("shopline-asia"),
    CAFE24("cafe24");

    private final String key;

    Platform(String key) {
        this.key = key;
    }

    public String key() {
        return key;
    }
}
