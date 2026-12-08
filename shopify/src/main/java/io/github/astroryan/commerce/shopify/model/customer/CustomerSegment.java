package io.github.astroryan.commerce.shopify.model.customer;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.DateTime;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a customer segment in Shopify.
 * A segment is a group of customers based on specific criteria.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CustomerSegment {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The name of the segment.
     */
    @JsonProperty("name")
    private String name;

    /**
     * The query that defines which customers are included in this segment.
     */
    @JsonProperty("query")
    private String query;

    /**
     * The date and time when the segment was created.
     */
    @JsonProperty("createdAt")
    private DateTime createdAt;

    /**
     * The date and time when the segment was last updated.
     */
    @JsonProperty("updatedAt")
    private DateTime updatedAt;

    /**
     * The date and time of the last edit to the segment.
     */
    @JsonProperty("lastEditDate")
    private DateTime lastEditDate;
}
