package io.github.astroryan.commerce.shopify.model.onlinestore;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Whether comments are allowed on the blog.
 */
public enum BlogCommentable {
    /**
     * No comments are allowed.
     */
    NO("NO"),

    /**
     * Comments are allowed with moderation.
     */
    MODERATE("MODERATE"),

    /**
     * Comments are allowed without moderation.
     */
    YES("YES");

    private final String value;

    BlogCommentable(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }

    @JsonCreator
    public static BlogCommentable fromValue(String value) {
        for (BlogCommentable commentable : values()) {
            if (commentable.value.equalsIgnoreCase(value)) {
                return commentable;
            }
        }
        return null;
    }
}
