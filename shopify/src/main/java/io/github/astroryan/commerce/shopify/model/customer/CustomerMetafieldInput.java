package io.github.astroryan.commerce.shopify.model.customer;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for a customer metafield.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CustomerMetafieldInput {

    /**
     * The unique identifier for the metafield within the namespace.
     */
    @JsonProperty("key")
    private String key;

    /**
     * The namespace for the metafield.
     */
    @JsonProperty("namespace")
    private String namespace;

    /**
     * The value of the metafield.
     */
    @JsonProperty("value")
    private String value;

    /**
     * The type of the metafield.
     */
    @JsonProperty("type")
    private String type;
}
