package io.github.astroryan.commerce.shopify.model.customer;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * The result of a customer merge operation.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CustomerMergeResult {

    /**
     * The resulting customer from the merge.
     */
    @JsonProperty("resultingCustomer")
    private Customer resultingCustomer;

    /**
     * The job that performs the merge asynchronously.
     */
    @JsonProperty("job")
    private CustomerMergeJob job;

    /**
     * The list of errors that occurred from executing the mutation.
     */
    @JsonProperty("userErrors")
    private List<CustomerMergeUserError> userErrors;
}
