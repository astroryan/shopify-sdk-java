package io.github.astroryan.commerce.model;

import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.extension.RequestScopeExtension;

/**
 * How to cancel an order. Nothing moves money and nothing writes to the customer unless it is asked
 * for: {@code refund} and {@code notifyCustomer} that are not set mean "no" on every platform, and the
 * adapter sends that "no" where the platform has a switch. {@code restock} that is not set takes the
 * platform's default.
 *
 * @param reason free text for the merchant
 * @param restock whether the items go back into inventory
 * @param notifyCustomer whether the platform tells the customer; not set means it does not
 * @param refund whether the payment is refunded with the cancellation; not set means it is not. A
 *               platform that cannot do what is asked refuses the request with a
 *               {@code ValidationException} on this field
 */
public record CancelOrder(String reason, Boolean restock, Boolean notifyCustomer, Boolean refund,
                          Extensions<RequestScopeExtension> scope) {

    /** The record's text with the addresses in it cut down to scheme, host and path ({@link DiagnosticText}). */
    @Override
    public String toString() {
        return DiagnosticText.of(this);
    }

    public CancelOrder {
        scope = scope == null ? Extensions.none() : scope;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String reason;
        private Boolean restock;
        private Boolean notifyCustomer;
        private Boolean refund;
        private Extensions<RequestScopeExtension> scope = Extensions.none();

        private Builder() {
        }

        public Builder reason(String reason) {
            this.reason = reason;
            return this;
        }

        public Builder restock(Boolean restock) {
            this.restock = restock;
            return this;
        }

        public Builder notifyCustomer(Boolean notifyCustomer) {
            this.notifyCustomer = notifyCustomer;
            return this;
        }

        public Builder refund(Boolean refund) {
            this.refund = refund;
            return this;
        }

        /** @throws IllegalArgumentException when a scope extension of the same platform was already added */
        public Builder scope(RequestScopeExtension scope) {
            this.scope = this.scope.with(scope);
            return this;
        }

        public CancelOrder build() {
            return new CancelOrder(reason, restock, notifyCustomer, refund, scope);
        }
    }
}
