package io.github.astroryan.commerce.shopify.model.common;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Details for count of elements.
 * Shopify returns this object for the *Count fields that used to be plain integers.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Count {

    /**
     * The count of elements.
     */
    @JsonProperty("count")
    private Integer count;

    /**
     * The count's precision, or the exactness of the value.
     */
    @JsonProperty("precision")
    private CountPrecision precision;
}
