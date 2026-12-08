package com.shopify.sdk.model.translation;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a translatable resource in Shopify.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TranslatableResource {

    @JsonProperty("resourceId")
    private ID resourceId;

    @JsonProperty("translatableContent")
    private List<TranslatableContent> translatableContent;

    @JsonProperty("translations")
    private List<Translation> translations;
}
