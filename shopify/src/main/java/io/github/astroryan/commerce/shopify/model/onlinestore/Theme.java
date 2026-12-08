package io.github.astroryan.commerce.shopify.model.onlinestore;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.DateTime;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a theme in Shopify's online store.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Theme {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The name of the theme.
     */
    @JsonProperty("name")
    private String name;

    /**
     * The role of the theme.
     */
    @JsonProperty("role")
    private ThemeRole role;

    /**
     * Whether the theme is processing.
     */
    @JsonProperty("processing")
    private Boolean processing;

    /**
     * The ID of the theme store.
     */
    @JsonProperty("themeStoreId")
    private Long themeStoreId;

    /**
     * Whether the theme is previewable.
     */
    @JsonProperty("previewable")
    private Boolean previewable;

    /**
     * The date and time when the theme was created.
     */
    @JsonProperty("createdAt")
    private DateTime createdAt;

    /**
     * The date and time when the theme was last updated.
     */
    @JsonProperty("updatedAt")
    private DateTime updatedAt;

    /**
     * The prefix for the theme.
     */
    @JsonProperty("prefix")
    private String prefix;
}
