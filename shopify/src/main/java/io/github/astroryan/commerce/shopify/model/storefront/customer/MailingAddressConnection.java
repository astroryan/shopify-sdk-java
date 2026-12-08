package com.shopify.sdk.model.storefront.customer;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.PageInfo;
import com.shopify.sdk.model.storefront.common.MailingAddress;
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
