package io.github.astroryan.commerce.shopify.model.returns;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for a return line item.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReturnLineItemInput {

    @JsonProperty("fulfillmentLineItemId")
    private String fulfillmentLineItemId;

    @JsonProperty("quantity")
    private Integer quantity;

    @Deprecated // Not a field of ReturnLineItemInput in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonProperty("returnReason")
    private ReturnReason returnReason;

    @JsonProperty("returnReasonNote")
    private String returnReasonNote;

    /**
     * The ID of the return reason definition. Replaces {@code returnReason}.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonProperty("returnReasonDefinitionId")
    private String returnReasonDefinitionId;
}
