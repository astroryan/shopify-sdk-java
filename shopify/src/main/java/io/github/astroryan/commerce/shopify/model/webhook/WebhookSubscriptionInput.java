package io.github.astroryan.commerce.shopify.model.webhook;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Input for creating or updating a webhook subscription.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WebhookSubscriptionInput {

    @Deprecated // Removed by Shopify (not in 2026-01 to 2026-10): use `uri` instead.
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonProperty("callbackUrl")
    private String callbackUrl;

    /**
     * The destination URI: an HTTPS URL, an Amazon EventBridge ARN or a pubsub://project:topic URI.
     */
    @JsonProperty("uri")
    private String uri;

    @JsonProperty("filter")
    private String filter;

    /**
     * Available from API version 2026-04.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonProperty("name")
    private String name;

    @JsonProperty("format")
    private WebhookSubscriptionFormat format;

    @JsonProperty("includeFields")
    private List<String> includeFields;

    @JsonProperty("metafieldNamespaces")
    private List<String> metafieldNamespaces;

    @Deprecated // Removed by Shopify with private metafields: not in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonProperty("privateMetafieldNamespaces")
    private List<String> privateMetafieldNamespaces;
}
