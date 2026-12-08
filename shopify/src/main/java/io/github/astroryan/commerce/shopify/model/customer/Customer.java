package io.github.astroryan.commerce.shopify.model.customer;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.DateTime;
import io.github.astroryan.commerce.shopify.model.common.ID;
import io.github.astroryan.commerce.shopify.model.common.MoneyV2;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a customer in Shopify.
 * Customers can make orders and pay for goods and services.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Customer {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The customer's first name.
     */
    @JsonProperty("firstName")
    private String firstName;

    /**
     * The customer's last name.
     */
    @JsonProperty("lastName")
    private String lastName;

    /**
     * The customer's email address.
     */
    @Deprecated // Deprecated by Shopify: Use `defaultEmailAddress.emailAddress` instead.
    @JsonProperty("email")
    private String email;

    /**
     * The customer's phone number.
     */
    @Deprecated // Deprecated by Shopify: Use `defaultPhoneNumber.phoneNumber` instead.
    @JsonProperty("phone")
    private String phone;

    /**
     * A note about the customer.
     */
    @JsonProperty("note")
    private String note;

    /**
     * The state of the customer's account.
     */
    @JsonProperty("state")
    private CustomerState state;

    /**
     * Whether the customer has agreed to receive marketing materials.
     */
    @Deprecated // Deprecated by Shopify: Use `defaultEmailAddress.marketingState`, `.marketingOptInLevel` and `.marketingUpdatedAt` instead.
    @JsonProperty("emailMarketingConsent")
    private CustomerEmailMarketingConsentState emailMarketingConsent;

    /**
     * Whether the customer has agreed to receive SMS marketing materials.
     */
    @Deprecated // Deprecated by Shopify: Use `defaultPhoneNumber.smsMarketingConsent` (2026-10+) instead.
    @JsonProperty("smsMarketingConsent")
    private CustomerSmsMarketingConsentState smsMarketingConsent;

    /**
     * Whether the customer is exempt from taxes.
     */
    @JsonProperty("taxExempt")
    private Boolean taxExempt;

    /**
     * A list of the customer's tax exemptions.
     */
    @JsonProperty("taxExemptions")
    private List<String> taxExemptions;

    /**
     * A comma-separated list of tags associated with the customer.
     */
    @JsonProperty("tags")
    private List<String> tags;

    /**
     * The total amount that the customer has spent on orders.
     */
    @JsonProperty("amountSpent")
    private MoneyV2 amountSpent;

    /**
     * The number of orders placed by the customer.
     */
    @Deprecated // Removed by Shopify: use `numberOfOrders` instead.
    @JsonProperty("ordersCount")
    private Integer ordersCount;

    /**
     * The number of orders placed by the customer (UnsignedInt64).
     */
    @JsonProperty("numberOfOrders")
    private Long numberOfOrders;

    /**
     * The customer's default email address and its marketing state.
     */
    @JsonProperty("defaultEmailAddress")
    private CustomerEmailAddress defaultEmailAddress;

    /**
     * The customer's default phone number and its marketing state.
     */
    @JsonProperty("defaultPhoneNumber")
    private CustomerPhoneNumber defaultPhoneNumber;

    /**
     * The default address associated with the customer.
     */
    @JsonProperty("defaultAddress")
    private CustomerAddress defaultAddress;

    /**
     * List of all addresses associated with the customer.
     */
    @Deprecated // Deprecated by Shopify: Limited to 250 addresses.
    @JsonProperty("addresses")
    private List<CustomerAddress> addresses;

    /**
     * Whether the customer can be deleted.
     */
    @JsonProperty("canDelete")
    private Boolean canDelete;

    /**
     * The date and time when the customer was created.
     */
    @JsonProperty("createdAt")
    private DateTime createdAt;

    /**
     * The date and time when the customer was last updated.
     */
    @JsonProperty("updatedAt")
    private DateTime updatedAt;

    /**
     * Whether the customer has a verified email address.
     */
    @JsonProperty("verifiedEmail")
    private Boolean verifiedEmail;

    /**
     * The customer's locale.
     */
    @JsonProperty("locale")
    private String locale;

    /**
     * The full name of the customer.
     */
    @JsonProperty("displayName")
    private String displayName;

    /**
     * The image associated with the customer.
     */
    @JsonProperty("image")
    private CustomerImage image;

    /**
     * The ID of the last order placed by the customer.
     */
    @JsonProperty("lastOrder")
    private CustomerLastOrder lastOrder;

    /**
     * A list of the customer's payment methods.
     */
    @JsonProperty("paymentMethods")
    private CustomerPaymentMethodConnection paymentMethods;

    /**
     * The metafields associated with the customer.
     */
    @JsonProperty("metafields")
    private CustomerMetafieldConnection metafields;
}
