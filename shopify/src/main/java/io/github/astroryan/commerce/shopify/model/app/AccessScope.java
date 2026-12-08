package io.github.astroryan.commerce.shopify.model.app;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents an access scope for an app.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AccessScope {

    @JsonProperty("handle")
    private String handle;

    @JsonProperty("description")
    private String description;
}
