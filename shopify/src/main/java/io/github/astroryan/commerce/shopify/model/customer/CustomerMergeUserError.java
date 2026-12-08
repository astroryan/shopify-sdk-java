package io.github.astroryan.commerce.shopify.model.customer;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents an error that occurred during a customer merge operation.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CustomerMergeUserError {

    /**
     * The error code.
     */
    @JsonProperty("code")
    private String code;

    /**
     * The path to the input field that caused the error.
     */
    @JsonProperty("field")
    private List<String> field;

    /**
     * The error message.
     */
    @JsonProperty("message")
    private String message;
}
