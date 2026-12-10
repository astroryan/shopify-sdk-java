package io.github.astroryan.commerce;

/**
 * The commerce platforms the SDK supports. The two SHOPLINE platforms share only the brand name
 * and are separate platforms here.
 */
public enum Platform {

    SHOPIFY("shopify"),
    /** SHOPLINE global, stores at {@code *.myshopline.com}. */
    SHOPLINE_GLOBAL("shopline-global"),
    /** SHOPLINE Asia, stores at {@code *.shoplineapp.com}. */
    SHOPLINE_ASIA("shopline-asia"),
    CAFE24("cafe24");

    private final String key;

    Platform(String key) {
        this.key = key;
    }

    /** The name used in configuration keys and in the SDK's own JSON: {@code shopline-global}. */
    public String key() {
        return key;
    }
}
