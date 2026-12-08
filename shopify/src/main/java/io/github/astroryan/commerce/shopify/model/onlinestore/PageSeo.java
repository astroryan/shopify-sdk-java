package io.github.astroryan.commerce.shopify.model.onlinestore;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * SEO information for a page.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PageSeo {

    /**
     * The SEO title.
     */
    @JsonProperty("title")
    private String title;

    /**
     * The SEO description.
     */
    @JsonProperty("description")
    private String description;
}
