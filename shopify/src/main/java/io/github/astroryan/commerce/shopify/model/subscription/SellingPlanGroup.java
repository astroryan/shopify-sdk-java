package io.github.astroryan.commerce.shopify.model.subscription;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Represents a selling plan group in Shopify.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SellingPlanGroup {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("name")
    private String name;

    @JsonProperty("description")
    private String description;

    @JsonProperty("merchantCode")
    private String merchantCode;

    @JsonProperty("options")
    private List<String> options;

    @JsonProperty("position")
    private Integer position;

    @JsonProperty("sellingPlans")
    private SellingPlanConnection sellingPlans;

    @JsonProperty("summary")
    private String summary;

    @JsonProperty("createdAt")
    private OffsetDateTime createdAt;
}
