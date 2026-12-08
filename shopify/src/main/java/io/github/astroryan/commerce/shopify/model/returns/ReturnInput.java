package io.github.astroryan.commerce.shopify.model.returns;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Input for creating a return.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReturnInput {

    @JsonProperty("orderId")
    private String orderId;

    @JsonProperty("returnLineItems")
    private List<ReturnLineItemInput> returnLineItems;

    @Deprecated // Not a field of ReturnInput in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonProperty("notifyCustomer")
    private Boolean notifyCustomer;

    @JsonProperty("requestedAt")
    private String requestedAt;
}
