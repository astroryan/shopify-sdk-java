package io.github.astroryan.commerce.shopify.model.checkout;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Checkout branding customizations.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutBrandingCustomizations {

    @JsonProperty("checkbox")
    private CheckoutBrandingCheckbox checkbox;

    @JsonProperty("control")
    private CheckoutBrandingControl control;

    @JsonProperty("favicon")
    private CheckoutBrandingImage favicon;

    @JsonProperty("footer")
    private CheckoutBrandingFooter footer;

    @JsonProperty("header")
    private CheckoutBrandingHeader header;

    @JsonProperty("headingLevel1")
    private CheckoutBrandingHeadingLevel headingLevel1;

    @JsonProperty("headingLevel2")
    private CheckoutBrandingHeadingLevel headingLevel2;

    @JsonProperty("headingLevel3")
    private CheckoutBrandingHeadingLevel headingLevel3;

    @JsonProperty("main")
    private CheckoutBrandingMain main;

    @JsonProperty("merchandiseThumbnail")
    private CheckoutBrandingMerchandiseThumbnail merchandiseThumbnail;

    @JsonProperty("orderSummary")
    private CheckoutBrandingOrderSummary orderSummary;

    @JsonProperty("primaryButton")
    private CheckoutBrandingButton primaryButton;

    @JsonProperty("secondaryButton")
    private CheckoutBrandingButton secondaryButton;

    @JsonProperty("select")
    private CheckoutBrandingSelect select;

    @JsonProperty("textField")
    private CheckoutBrandingTextField textField;
}
