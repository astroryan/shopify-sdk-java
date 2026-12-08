package io.github.astroryan.commerce.shopify.model.marketing;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * Represents a marketing event in Shopify.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MarketingEvent {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("app")
    private MarketingApp app;

    @Deprecated // Deprecated by Shopify: Use `marketingChannelType` instead.
    @JsonProperty("channel")
    private MarketingChannel channel;

    @JsonProperty("description")
    private String description;

    @JsonProperty("endedAt")
    private OffsetDateTime endedAt;

    @JsonProperty("manageUrl")
    private String manageUrl;

    @JsonProperty("previewUrl")
    private String previewUrl;

    @JsonProperty("remoteId")
    private String remoteId;

    @JsonProperty("scheduledToEndAt")
    private OffsetDateTime scheduledToEndAt;

    @JsonProperty("sourceAndMedium")
    private String sourceAndMedium;

    @JsonProperty("startedAt")
    private OffsetDateTime startedAt;

    @JsonProperty("type")
    private MarketingTactic type;

    @JsonProperty("utmCampaign")
    private String utmCampaign;

    @JsonProperty("utmMedium")
    private String utmMedium;

    @JsonProperty("utmSource")
    private String utmSource;
}
