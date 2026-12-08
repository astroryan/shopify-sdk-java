package io.github.astroryan.commerce.shopify.model.collection;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Input for collection rule set.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CollectionRuleSetInput {

    @JsonProperty("appliedDisjunctively")
    private Boolean appliedDisjunctively;

    @JsonProperty("rules")
    private List<CollectionRuleInput> rules;
}
