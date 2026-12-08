package io.github.astroryan.commerce.shopify.model.marketing;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import io.github.astroryan.commerce.shopify.model.common.MoneyV2;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * Represents a marketing activity in Shopify.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MarketingActivity {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("title")
    private String title;

    @JsonProperty("activityListUrl")
    private String activityListUrl;

    @JsonProperty("adSpend")
    private MoneyV2 adSpend;

    @JsonProperty("app")
    private MarketingApp app;

    @JsonProperty("budget")
    private MarketingBudget budget;

    @JsonProperty("createdAt")
    private OffsetDateTime createdAt;

    @JsonProperty("formData")
    private String formData;

    @Deprecated // Deprecated by Shopify: Use `marketingChannelType` instead.
    @JsonProperty("marketingChannel")
    private MarketingChannel marketingChannel;

    @JsonProperty("sourceAndMedium")
    private String sourceAndMedium;

    @JsonProperty("status")
    private MarketingActivityStatus status;

    @Deprecated // Deprecated by Shopify: Use `statusBadgeTypeV2` instead.
    @JsonProperty("statusBadgeType")
    private MarketingActivityStatusBadgeType statusBadgeType;

    @JsonProperty("statusLabel")
    private String statusLabel;

    @JsonProperty("statusTransitionedAt")
    private OffsetDateTime statusTransitionedAt;

    @JsonProperty("tactic")
    private MarketingTactic tactic;

    @JsonProperty("targetStatus")
    private MarketingActivityStatus targetStatus;

    @JsonProperty("updatedAt")
    private OffsetDateTime updatedAt;

    @JsonProperty("urlParameterValue")
    private String urlParameterValue;

    @JsonProperty("utmParameters")
    private UtmParameters utmParameters;

    /**
     * The medium through which the marketing activity reached consumers. Replaces {@code marketingChannel}.
     */
    @JsonProperty("marketingChannelType")
    private MarketingChannel marketingChannelType;

    /**
     * The severity of the status badge (a BadgeType value). Replaces {@code statusBadgeType}.
     */
    @JsonProperty("statusBadgeTypeV2")
    private String statusBadgeTypeV2;
}
