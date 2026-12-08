package io.github.astroryan.commerce.shopify.model.returns;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * Represents a return in Shopify.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Return {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("name")
    private String name;

    @JsonProperty("status")
    private ReturnStatus status;

    @JsonProperty("order")
    private ReturnOrder order;

    @JsonProperty("returnLineItems")
    private ReturnLineItemConnection returnLineItems;

    @JsonProperty("totalQuantity")
    private Integer totalQuantity;

    @JsonProperty("decline")
    private ReturnDecline decline;

    @JsonProperty("createdAt")
    private OffsetDateTime createdAt;

    @Deprecated // Not a field of Return in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("updatedAt")
    private OffsetDateTime updatedAt;
}
