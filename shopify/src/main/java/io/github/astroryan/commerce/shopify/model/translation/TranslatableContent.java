package io.github.astroryan.commerce.shopify.model.translation;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents translatable content.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TranslatableContent {

    @JsonProperty("key")
    private String key;

    @JsonProperty("value")
    private String value;

    @JsonProperty("digest")
    private String digest;

    @JsonProperty("locale")
    private String locale;
}
