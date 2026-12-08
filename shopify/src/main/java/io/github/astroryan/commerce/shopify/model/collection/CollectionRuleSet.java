package io.github.astroryan.commerce.shopify.model.collection;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents the rules for a smart collection.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CollectionRuleSet {

    @JsonProperty("appliedDisjunctively")
    private Boolean appliedDisjunctively;

    @JsonProperty("rules")
    private List<CollectionRule> rules;
}
