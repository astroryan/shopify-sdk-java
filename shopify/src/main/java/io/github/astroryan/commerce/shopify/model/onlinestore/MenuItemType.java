package io.github.astroryan.commerce.shopify.model.onlinestore;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * The type of a menu item.
 */
public enum MenuItemType {
    /**
     * A link to the shop's home page.
     */
    FRONTPAGE("FRONTPAGE"),

    /**
     * A link to a collection.
     */
    COLLECTION("COLLECTION"),

    /**
     * A link to a list of collections.
     */
    COLLECTIONS("COLLECTIONS"),

    /**
     * A link to a product.
     */
    PRODUCT("PRODUCT"),

    /**
     * A link to a catalog.
     */
    CATALOG("CATALOG"),

    /**
     * A link to a page.
     */
    PAGE("PAGE"),

    /**
     * A link to a blog.
     */
    BLOG("BLOG"),

    /**
     * A link to an article.
     */
    ARTICLE("ARTICLE"),

    /**
     * A link to search.
     */
    SEARCH("SEARCH"),

    /**
     * A link to the customer's account page.
     */
    @Deprecated // Not a value of MenuItemType in the Admin GraphQL API (2026-01 to 2026-10).
    ACCOUNT("ACCOUNT"),

    /**
     * An HTTP link.
     */
    HTTP("HTTP"),

    /**
     * A link to a shop policy.
     */
    SHOP_POLICY("SHOP_POLICY"),

    METAOBJECT("METAOBJECT"),

    CUSTOMER_ACCOUNT_PAGE("CUSTOMER_ACCOUNT_PAGE");

    private final String value;

    MenuItemType(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }

    @JsonCreator
    public static MenuItemType fromValue(String value) {
        for (MenuItemType type : values()) {
            if (type.value.equalsIgnoreCase(value)) {
                return type;
            }
        }
        return HTTP;
    }
}
