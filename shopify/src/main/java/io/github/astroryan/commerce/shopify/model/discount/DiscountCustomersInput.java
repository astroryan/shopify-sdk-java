package io.github.astroryan.commerce.shopify.model.discount;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Input for specific customer selection.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DiscountCustomersInput {

    @JsonProperty("add")
    private List<String> add;

    @JsonProperty("remove")
    private List<String> remove;
}
