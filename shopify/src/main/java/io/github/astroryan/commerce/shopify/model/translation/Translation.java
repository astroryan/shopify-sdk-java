package io.github.astroryan.commerce.shopify.model.translation;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * Represents a translation.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Translation {

    @JsonProperty("key")
    private String key;

    @JsonProperty("value")
    private String value;

    @JsonProperty("locale")
    private String locale;

    @JsonProperty("outdated")
    private Boolean outdated;

    @JsonProperty("updatedAt")
    private OffsetDateTime updatedAt;
}
