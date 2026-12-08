package io.github.astroryan.commerce.shopify.model.storefront.customer;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import io.github.astroryan.commerce.shopify.model.storefront.common.MailingAddress;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Connection for paginated mailing addresses.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MailingAddressConnection {

    @JsonProperty("edges")
    private List<MailingAddressEdge> edges;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @JsonProperty("nodes")
    private List<MailingAddress> nodes;
}
