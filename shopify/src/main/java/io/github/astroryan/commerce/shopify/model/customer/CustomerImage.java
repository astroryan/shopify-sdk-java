package io.github.astroryan.commerce.shopify.model.customer;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents an image associated with a customer.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CustomerImage {

    /**
     * The URL of the image.
     */
    @JsonProperty("url")
    private String url;

    /**
     * A word or phrase to describe the contents of the image for accessibility purposes.
     */
    @JsonProperty("altText")
    private String altText;
}
