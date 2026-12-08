package io.github.astroryan.commerce.shopify.model.discount;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Represents a basic discount code from GraphQL API.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DiscountCodeBasic {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("title")
    private String title;

    @JsonProperty("summary")
    private String summary;

    @JsonProperty("status")
    private DiscountStatus status;

    @JsonProperty("usageLimit")
    private Integer usageLimit;

    @JsonProperty("asyncUsageCount")
    private Integer asyncUsageCount;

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

    @JsonProperty("codes")
    private DiscountRedeemCodeConnection codes;
}
