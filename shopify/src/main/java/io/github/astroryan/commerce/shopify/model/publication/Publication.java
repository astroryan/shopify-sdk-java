package io.github.astroryan.commerce.shopify.model.publication;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * Represents a publication (sales channel) in Shopify.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Publication {

    @JsonProperty("id")
    private ID id;

    @Deprecated // Deprecated by Shopify: Use `Catalog.title` instead.
    @JsonProperty("name")
    private String name;

    @JsonProperty("supportsFuturePublishing")
    private Boolean supportsFuturePublishing;

    @Deprecated // Deprecated by Shopify: Use `AppCatalog.apps` instead.
    @JsonProperty("app")
    private PublicationApp app;

    @JsonProperty("createdAt")
    private OffsetDateTime createdAt;

    /**
     * The catalog of the publication ({@code id}, {@code title}). Its title replaces {@code name}.
     */
    @JsonProperty("catalog")
    private JsonNode catalog;
}
