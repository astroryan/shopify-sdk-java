package io.github.astroryan.commerce.shopify.model.webhook;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.Edge;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * An edge in a webhook subscription connection.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class WebhookSubscriptionEdge extends Edge<WebhookSubscription> {

    @JsonProperty("node")
    private WebhookSubscription node;

    @JsonProperty("cursor")
    private String cursor;
}
