package io.github.astroryan.commerce.shopify.model.onlinestore;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * The role of a theme in the store.
 */
public enum ThemeRole {
    /**
     * The theme is the main active theme.
     */
    MAIN("MAIN"),

    /**
     * The theme is not published.
     */
    UNPUBLISHED("UNPUBLISHED"),

    /**
     * The theme is a demo theme.
     */
    DEMO("DEMO"),

    /**
     * The theme is in development.
     */
    DEVELOPMENT("DEVELOPMENT"),

    ARCHIVED("ARCHIVED"),

    LOCKED("LOCKED"),

    @Deprecated // Deprecated by Shopify.
    MOBILE("MOBILE");

    private final String value;

    ThemeRole(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }

    @JsonCreator
    public static ThemeRole fromValue(String value) {
        for (ThemeRole role : values()) {
            if (role.value.equalsIgnoreCase(value)) {
                return role;
            }
        }
        return null;
    }
}
