package io.github.astroryan.commerce.shopify.model.onlinestore;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a menu item in a navigation menu.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MenuItem {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The title of the menu item.
     */
    @JsonProperty("title")
    private String title;

    /**
     * The URL of the menu item.
     */
    @JsonProperty("url")
    private String url;

    /**
     * The type of menu item.
     */
    @JsonProperty("type")
    private MenuItemType type;

    /**
     * The resource ID that the menu item links to.
     */
    @JsonProperty("resourceId")
    private ID resourceId;

    /**
     * The tags associated with the menu item.
     */
    @JsonProperty("tags")
    private List<String> tags;

    /**
     * The child menu items.
     */
    @JsonProperty("items")
    private List<MenuItem> items;
}
