package io.github.astroryan.commerce.shopify.model.storefront.menu;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a navigation menu in the Storefront API.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Menu {

    @JsonProperty("id")
    private String id;

    @JsonProperty("handle")
    private String handle;

    @JsonProperty("title")
    private String title;

    @JsonProperty("items")
    private List<MenuItem> items;

    @JsonProperty("itemsCount")
    private Integer itemsCount;
}
