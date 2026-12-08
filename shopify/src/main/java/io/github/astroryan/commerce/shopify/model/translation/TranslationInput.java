package io.github.astroryan.commerce.shopify.model.translation;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for creating a translation.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TranslationInput {

    @JsonProperty("key")
    private String key;

    @JsonProperty("value")
    private String value;

    @JsonProperty("locale")
    private String locale;

    @JsonProperty("translatableContentDigest")
    private String translatableContentDigest;
}
