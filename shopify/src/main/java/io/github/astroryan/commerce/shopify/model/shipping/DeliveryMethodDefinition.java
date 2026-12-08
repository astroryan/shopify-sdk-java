package io.github.astroryan.commerce.shopify.model.shipping;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import io.github.astroryan.commerce.shopify.graphql.scalar.MoneyScalar;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a delivery method definition.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DeliveryMethodDefinition {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The name of the method definition.
     */
    @JsonProperty("name")
    private String name;

    /**
     * Whether the method is active.
     */
    @JsonProperty("active")
    private Boolean active;

    /**
     * The description.
     */
    @JsonProperty("description")
    private String description;

    /**
     * The method definition type.
     */
    @Deprecated // Not a field of DeliveryMethodDefinition in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("methodDefinitionType")
    private DeliveryMethodDefinitionType methodDefinitionType;

    /**
     * The rate provider.
     */
    @JsonProperty("rateProvider")
    private DeliveryRateProvider rateProvider;
}
