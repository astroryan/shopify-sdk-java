package io.github.astroryan.commerce.shopify.model.webhook;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Represents a webhook subscription in Shopify.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WebhookSubscription {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("topic")
    private String topic;

    @Deprecated // Deprecated by Shopify: Use `uri` instead.
    @JsonProperty("callbackUrl")
    private String callbackUrl;

    /**
     * The destination URI: an HTTPS URL, an Amazon EventBridge ARN or a pubsub://project:topic URI.
     */
    @JsonProperty("uri")
    private String uri;

    @JsonProperty("format")
    private WebhookSubscriptionFormat format;

    @JsonProperty("filter")
    private String filter;

    /**
     * Available from API version 2026-04.
     */
    @JsonProperty("name")
    private String name;

    @Deprecated // Deprecated by Shopify: Use `uri` instead.
    @JsonProperty("endpoint")
    private WebhookEndpoint endpoint;

    @JsonProperty("includeFields")
    private List<String> includeFields;

    @JsonProperty("metafieldNamespaces")
    private List<String> metafieldNamespaces;

    @Deprecated // Removed by Shopify with private metafields: not in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("privateMetafieldNamespaces")
    private List<String> privateMetafieldNamespaces;

    @JsonProperty("apiVersion")
    private WebhookSubscriptionApiVersion apiVersion;

    @JsonProperty("createdAt")
    private OffsetDateTime createdAt;

    @JsonProperty("updatedAt")
    private OffsetDateTime updatedAt;
}