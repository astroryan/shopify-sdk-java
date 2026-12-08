package io.github.astroryan.commerce.shopify.model.billing;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AppSubscription {
    
    private String id;
    private String name;
    private String status;
    private BigDecimal price;
    private String currencyCode;
    
    @JsonProperty("created_at")
    @JsonAlias("createdAt")
    private Instant createdAt;
    
    @JsonProperty("updated_at")
    private Instant updatedAt;
    
    @JsonProperty("activated_on")
    private Instant activatedOn;
    
    @JsonProperty("cancelled_on")
    private Instant cancelledOn;
    
    @JsonProperty("expires_on")
    private Instant expiresOn;
    
    @JsonProperty("trial_ends_on")
    private Instant trialEndsOn;
    
    @JsonProperty("trial_days")
    @JsonAlias("trialDays")
    private Integer trialDays;
    
    @JsonProperty("capped_amount")
    private BigDecimal cappedAmount;
    
    @JsonProperty("terms")
    private String terms;
    
    @JsonProperty("return_url")
    @JsonAlias("returnUrl")
    private String returnUrl;
    
    @JsonProperty("confirmation_url")
    private String confirmationUrl;
    
    @JsonProperty("test")
    private Boolean test;
    
    @JsonProperty("line_items")
    @JsonAlias("lineItems")
    private List<AppSubscriptionLineItem> lineItems;
    
    // GraphQL AppSubscription.currentPeriodEnd
    @JsonProperty("currentPeriodEnd")
    private Instant currentPeriodEnd;
    
    public boolean isActive() {
        return "active".equalsIgnoreCase(status);
    }
    
    public boolean isCancelled() {
        return "cancelled".equalsIgnoreCase(status);
    }
    
    public boolean isPending() {
        return "pending".equalsIgnoreCase(status);
    }
    
    public boolean isDeclined() {
        return "declined".equalsIgnoreCase(status);
    }
    
    public boolean isExpired() {
        return "expired".equalsIgnoreCase(status);
    }
    
    public boolean isFrozen() {
        return "frozen".equalsIgnoreCase(status);
    }
    
    public boolean hasTrialPeriod() {
        return trialDays != null && trialDays > 0;
    }
    
    public boolean isCapped() {
        return cappedAmount != null && cappedAmount.compareTo(BigDecimal.ZERO) > 0;
    }
    
    public boolean isTest() {
        return test != null && test;
    }
}