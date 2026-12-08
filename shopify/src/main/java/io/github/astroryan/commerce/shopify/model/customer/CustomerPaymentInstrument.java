package io.github.astroryan.commerce.shopify.model.customer;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a payment instrument for a customer payment method.
 * This is a union type in GraphQL that can be CustomerCreditCard, CustomerPaypalBillingAgreement, etc.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CustomerPaymentInstrument {

    /**
     * The type of payment instrument (e.g., "CustomerCreditCard").
     */
    @JsonProperty("__typename")
    private String typeName;

    /**
     * The brand of the credit card (for CustomerCreditCard).
     */
    @JsonProperty("brand")
    private String brand;

    /**
     * The last 4 digits of the credit card (for CustomerCreditCard).
     */
    @JsonProperty("lastDigits")
    private String lastDigits;

    /**
     * The expiry month of the credit card (for CustomerCreditCard).
     */
    @JsonProperty("expiryMonth")
    private Integer expiryMonth;

    /**
     * The expiry year of the credit card (for CustomerCreditCard).
     */
    @JsonProperty("expiryYear")
    private Integer expiryYear;

    /**
     * The name on the credit card (for CustomerCreditCard).
     */
    @JsonProperty("name")
    private String name;

    /**
     * The billing address for this payment instrument.
     */
    @JsonProperty("billingAddress")
    private CustomerAddress billingAddress;

    /**
     * The PayPal billing agreement ID (for CustomerPaypalBillingAgreement).
     */
    @JsonProperty("billingAgreementId")
    private String billingAgreementId;

    /**
     * The payer ID for PayPal (for CustomerPaypalBillingAgreement).
     */
    @JsonProperty("payerId")
    private String payerId;

    /**
     * The email address of the PayPal account (for CustomerPaypalBillingAgreement).
     */
    @JsonProperty("paypalAccountEmail")
    private String paypalAccountEmail;
}
