package io.github.astroryan.commerce.shopify.model.onlinestore;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a navigation menu in Shopify's online store.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Menu {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The title of the menu.
     */
    @JsonProperty("title")
    private String title;

    /**
     * The handle of the menu.
     */
    @JsonProperty("handle")
    private String handle;

    /**
     * The menu items.
     */
    @JsonProperty("items")
    private List<MenuItem> items;

    /**
     * The number of items in the menu.
     */
    @Deprecated // Not a field of Menu in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("itemsCount")
    private Integer itemsCount;
}
