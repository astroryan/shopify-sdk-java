package io.github.astroryan.commerce.shopify.model.collection;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for collection rule.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CollectionRuleInput {

    @JsonProperty("column")
    private CollectionRuleColumn column;

    @JsonProperty("relation")
    private CollectionRuleRelation relation;

    @JsonProperty("condition")
    private String condition;
}
