package io.github.astroryan.commerce.shopify.model.webhook;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a webhook endpoint configuration.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class WebhookEndpoint {

    @JsonProperty("__typename")
    private String typeName;

    @JsonProperty("callbackUrl")
    private String callbackUrl;

    // For EventBridge endpoints
    @JsonProperty("arn")
    private String arn;

    // For PubSub endpoints
    @JsonProperty("pubSubProject")
    private String pubSubProject;

    @JsonProperty("pubSubTopic")
    private String pubSubTopic;
}
