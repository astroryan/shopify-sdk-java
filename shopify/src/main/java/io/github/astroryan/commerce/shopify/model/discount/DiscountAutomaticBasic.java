package io.github.astroryan.commerce.shopify.model.discount;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * Represents an automatic basic discount from GraphQL API.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DiscountAutomaticBasic {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("title")
    private String title;

    @JsonProperty("summary")
    private String summary;

    @JsonProperty("status")
    private DiscountStatus status;

    @JsonProperty("combinesWith")
    private DiscountCombinesWith combinesWith;

    @JsonProperty("startsAt")
    private OffsetDateTime startsAt;

    @JsonProperty("endsAt")
    private OffsetDateTime endsAt;

    @JsonProperty("createdAt")
    private OffsetDateTime createdAt;

    @JsonProperty("updatedAt")
    private OffsetDateTime updatedAt;
}
