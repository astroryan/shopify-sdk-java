package io.github.astroryan.commerce.shopify.model.storefront.order;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.MoneyV2;
import io.github.astroryan.commerce.shopify.model.storefront.common.MailingAddress;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Represents an order in the Storefront API.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StorefrontOrder {

    @JsonProperty("id")
    private String id;

    @JsonProperty("name")
    private String name;

    @JsonProperty("orderNumber")
    private Integer orderNumber;

    @JsonProperty("email")
    private String email;

    @JsonProperty("phone")
    private String phone;

    @JsonProperty("processedAt")
    private OffsetDateTime processedAt;

    @JsonProperty("canceledAt")
    private OffsetDateTime canceledAt;

    @JsonProperty("cancelReason")
    private String cancelReason;

    @JsonProperty("fulfillmentStatus")
    private String fulfillmentStatus;

    @JsonProperty("financialStatus")
    private String financialStatus;

    @JsonProperty("currencyCode")
    private String currencyCode;

    @JsonProperty("currentTotalPrice")
    private MoneyV2 currentTotalPrice;

    @JsonProperty("currentSubtotalPrice")
    private MoneyV2 currentSubtotalPrice;

    @JsonProperty("currentTotalTax")
    private MoneyV2 currentTotalTax;

    @JsonProperty("totalPrice")
    private MoneyV2 totalPrice;

    @JsonProperty("subtotalPrice")
    private MoneyV2 subtotalPrice;

    @JsonProperty("totalTax")
    private MoneyV2 totalTax;

    @JsonProperty("totalShippingPrice")
    private MoneyV2 totalShippingPrice;

    @JsonProperty("shippingAddress")
    private MailingAddress shippingAddress;

    @JsonProperty("billingAddress")
    private MailingAddress billingAddress;

    @JsonProperty("lineItems")
    private OrderLineItemConnection lineItems;

    @JsonProperty("successfulFulfillments")
    private List<Fulfillment> successfulFulfillments;

    @JsonProperty("customerUrl")
    private String customerUrl;

    @JsonProperty("statusUrl")
    private String statusUrl;

    @JsonProperty("edited")
    private Boolean edited;

    @JsonProperty("customerLocale")
    private String customerLocale;
}
