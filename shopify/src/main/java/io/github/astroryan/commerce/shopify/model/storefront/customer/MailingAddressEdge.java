package io.github.astroryan.commerce.shopify.model.storefront.customer;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.storefront.common.MailingAddress;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Edge wrapper for MailingAddress in pagination.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MailingAddressEdge {

    @JsonProperty("node")
    private MailingAddress node;

    @JsonProperty("cursor")
    private String cursor;
}
