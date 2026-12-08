package io.github.astroryan.commerce.shopify.model.storefront.menu;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a menu item in the Storefront API.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MenuItem {

    @JsonProperty("id")
    private String id;

    @JsonProperty("title")
    private String title;

    @JsonProperty("url")
    private String url;

    @JsonProperty("type")
    private String type;

    @JsonProperty("resourceId")
    private String resourceId;

    @JsonProperty("tags")
    private List<String> tags;

    @JsonProperty("items")
    private List<MenuItem> items;
}
