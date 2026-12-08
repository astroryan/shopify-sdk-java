package io.github.astroryan.commerce.shopify.model.webhook;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import io.github.astroryan.commerce.shopify.model.common.Connection;
import io.github.astroryan.commerce.shopify.model.common.Edge;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * A connection for webhook subscriptions.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class WebhookSubscriptionConnection extends Connection<WebhookSubscription> {

    @JsonProperty("edges")
    private List<WebhookSubscriptionEdge> edges;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @Override
    @JsonIgnore
    public List<Edge<WebhookSubscription>> getEdges() {
        return edges != null ? List.copyOf(edges) : List.of();
    }

    public List<WebhookSubscriptionEdge> getWebhookSubscriptionEdges() {
        return edges;
    }

    @JsonSetter("edges")
    public void setWebhookSubscriptionEdges(List<WebhookSubscriptionEdge> edges) {
        this.edges = edges;
    }

    public void setPageInfo(PageInfo pageInfo) {
        this.pageInfo = pageInfo;
    }
}
