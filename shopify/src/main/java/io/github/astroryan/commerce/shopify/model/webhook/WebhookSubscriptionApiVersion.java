package io.github.astroryan.commerce.shopify.model.webhook;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * The API version a webhook subscription is serialized with (the GraphQL ApiVersion object).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WebhookSubscriptionApiVersion {

    @JsonProperty("displayName")
    private String displayName;

    @JsonProperty("handle")
    private String handle;

    @JsonProperty("supported")
    private Boolean supported;
}
