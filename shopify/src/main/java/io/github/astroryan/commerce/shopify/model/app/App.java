package io.github.astroryan.commerce.shopify.model.app;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents an app in Shopify.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class App {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("title")
    private String title;

    @JsonProperty("description")
    private String description;

    @JsonProperty("handle")
    private String handle;

    @JsonProperty("apiKey")
    private String apiKey;

    @JsonProperty("developerName")
    private String developerName;

    @JsonProperty("developerType")
    private String developerType;

    @JsonProperty("embedded")
    private Boolean embedded;

    @JsonProperty("icon")
    private AppImage icon;

    @JsonProperty("pricingDetails")
    private String pricingDetails;

    @JsonProperty("pricingDetailsSummary")
    private String pricingDetailsSummary;

    @JsonProperty("privacyPolicyUrl")
    private String privacyPolicyUrl;

    @JsonProperty("publicCategory")
    private String publicCategory;

    @JsonProperty("published")
    private Boolean published;
}
