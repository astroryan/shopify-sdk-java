package io.github.astroryan.commerce.shopify.model.discount;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * Input for creating or updating a basic discount code.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DiscountCodeBasicInput {

    @JsonProperty("title")
    private String title;

    @JsonProperty("code")
    private String code;

    @JsonProperty("usageLimit")
    private Integer usageLimit;

    @JsonProperty("appliesOncePerCustomer")
    private Boolean appliesOncePerCustomer;

    @JsonProperty("combinesWith")
    private DiscountCombinesWithInput combinesWith;

    @JsonProperty("startsAt")
    private OffsetDateTime startsAt;

    @JsonProperty("endsAt")
    private OffsetDateTime endsAt;

    @JsonProperty("customerGets")
    private DiscountCustomerGetsInput customerGets;

    @Deprecated // Not a field of DiscountCodeBasicInput in the Admin GraphQL API (2026-01 to 2026-10): use `context`.
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonProperty("customerSelection")
    private DiscountCustomerSelectionInput customerSelection;

    @JsonProperty("context")
    private DiscountContextInput context;

    @JsonProperty("minimumRequirement")
    private DiscountMinimumRequirementInput minimumRequirement;
}
