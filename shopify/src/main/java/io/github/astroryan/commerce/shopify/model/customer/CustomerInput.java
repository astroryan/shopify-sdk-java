package io.github.astroryan.commerce.shopify.model.customer;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Input for creating or updating a customer.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CustomerInput {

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
    @JsonProperty("email")
    private String email;

    /**
     * The customer's phone number.
     */
    @JsonProperty("phone")
    private String phone;

    /**
     * A note about the customer.
     */
    @JsonProperty("note")
    private String note;

    /**
     * Whether the customer has consented to receive email marketing.
     */
    @JsonProperty("emailMarketingConsent")
    private CustomerEmailMarketingConsentInput emailMarketingConsent;

    /**
     * Whether the customer has consented to receive SMS marketing.
     */
    @JsonProperty("smsMarketingConsent")
    private CustomerSmsMarketingConsentInput smsMarketingConsent;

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
     * The customer's addresses.
     */
    @Deprecated // Not a field of CustomerInput in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonProperty("addresses")
    private List<MailingAddressInput> addresses;

    /**
     * The customer's locale.
     */
    @JsonProperty("locale")
    private String locale;

    /**
     * The metafields to associate with the customer.
     */
    @JsonProperty("metafields")
    private List<CustomerMetafieldInput> metafields;
}
