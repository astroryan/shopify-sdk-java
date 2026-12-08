package com.shopify.sdk.model.customer;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a customer merge job.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CustomerMergeJob {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * Whether the job is done.
     */
    @JsonProperty("done")
    private Boolean done;
}
