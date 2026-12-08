package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for checkout branding customizations.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingCustomizationsInput {

    @JsonProperty("checkbox")
    private CheckoutBrandingCheckboxInput checkbox;

    @JsonProperty("control")
    private CheckoutBrandingControlInput control;

    @JsonProperty("favicon")
    private CheckoutBrandingImageInput favicon;

    @JsonProperty("footer")
    private CheckoutBrandingFooterInput footer;

    @JsonProperty("header")
    private CheckoutBrandingHeaderInput header;

    @JsonProperty("headingLevel1")
    private CheckoutBrandingHeadingLevelInput headingLevel1;

    @JsonProperty("headingLevel2")
    private CheckoutBrandingHeadingLevelInput headingLevel2;

    @JsonProperty("headingLevel3")
    private CheckoutBrandingHeadingLevelInput headingLevel3;

    @JsonProperty("main")
    private CheckoutBrandingMainInput main;

    @JsonProperty("merchandiseThumbnail")
    private CheckoutBrandingMerchandiseThumbnailInput merchandiseThumbnail;

    @JsonProperty("orderSummary")
    private CheckoutBrandingOrderSummaryInput orderSummary;

    @JsonProperty("primaryButton")
    private CheckoutBrandingButtonInput primaryButton;

    @JsonProperty("secondaryButton")
    private CheckoutBrandingButtonInput secondaryButton;

    @JsonProperty("select")
    private CheckoutBrandingSelectInput select;

    @JsonProperty("textField")
    private CheckoutBrandingTextFieldInput textField;
}
