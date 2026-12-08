package io.github.astroryan.commerce.shopify.model.collection;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * A rule for a smart collection.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CollectionRule {

    @JsonProperty("column")
    private CollectionRuleColumn column;

    @JsonProperty("relation")
    private CollectionRuleRelation relation;

    @JsonProperty("condition")
    private String condition;
}
