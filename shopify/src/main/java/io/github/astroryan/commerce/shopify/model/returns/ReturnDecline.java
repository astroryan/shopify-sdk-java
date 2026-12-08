package io.github.astroryan.commerce.shopify.model.returns;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Information about a declined return.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReturnDecline {

    @JsonProperty("reason")
    private ReturnDeclineReason reason;

    @JsonProperty("note")
    private String note;
}
