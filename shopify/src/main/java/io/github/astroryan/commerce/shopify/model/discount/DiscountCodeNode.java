package io.github.astroryan.commerce.shopify.model.discount;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * Represents a discount code from GraphQL API.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DiscountCodeNode {

    @JsonProperty("id")
    private ID id;

    @Deprecated // Not a field of DiscountCodeNode in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("code")
    private String code;

    @Deprecated // Not a field of DiscountCodeNode in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("usageLimit")
    private Integer usageLimit;

    @Deprecated // Not a field of DiscountCodeNode in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("asyncUsageCount")
    private Integer asyncUsageCount;

    @JsonProperty("createdAt")
    private OffsetDateTime createdAt;

    @Deprecated // Not a field of DiscountCodeNode in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("updatedAt")
    private OffsetDateTime updatedAt;
}
