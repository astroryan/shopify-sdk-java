package io.github.astroryan.commerce.model;

import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.extension.FulfillmentExtension;
import io.github.astroryan.commerce.extension.RequestScopeExtension;

import java.util.List;

/**
 * Ships an order or a part of it.
 *
 * @param lines what to ship; empty means everything that is not shipped yet. A platform that can
 *              only ship a whole order rejects a value
 * @param notifyCustomer whether the platform tells the customer; not set means it does not, and the
 *                       adapter sends that "no" where the platform has a switch
 */
public record CreateFulfillment(List<FulfillmentLine> lines, String trackingNumber, String trackingCompany,
                                String trackingUrl, Boolean notifyCustomer,
                                Extensions<FulfillmentExtension> extensions,
                                Extensions<RequestScopeExtension> scope) {

    /** The record's text with the addresses in it cut down to scheme, host and path ({@link DiagnosticText}). */
    @Override
    public String toString() {
        return DiagnosticText.of(this);
    }

    public CreateFulfillment {
        lines = lines == null ? List.of() : List.copyOf(lines);
        extensions = extensions == null ? Extensions.none() : extensions;
        scope = scope == null ? Extensions.none() : scope;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private List<FulfillmentLine> lines;
        private String trackingNumber;
        private String trackingCompany;
        private String trackingUrl;
        private Boolean notifyCustomer;
        private Extensions<FulfillmentExtension> extensions = Extensions.none();
        private Extensions<RequestScopeExtension> scope = Extensions.none();

        private Builder() {
        }

        public Builder lines(List<FulfillmentLine> lines) {
            this.lines = lines;
            return this;
        }

        public Builder trackingNumber(String trackingNumber) {
            this.trackingNumber = trackingNumber;
            return this;
        }

        public Builder trackingCompany(String trackingCompany) {
            this.trackingCompany = trackingCompany;
            return this;
        }

        public Builder trackingUrl(String trackingUrl) {
            this.trackingUrl = trackingUrl;
            return this;
        }

        public Builder notifyCustomer(Boolean notifyCustomer) {
            this.notifyCustomer = notifyCustomer;
            return this;
        }

        /** @throws IllegalArgumentException when an extension of the same platform was already added */
        public Builder extension(FulfillmentExtension extension) {
            this.extensions = extensions.with(extension);
            return this;
        }

        /** @throws IllegalArgumentException when a scope extension of the same platform was already added */
        public Builder scope(RequestScopeExtension scope) {
            this.scope = this.scope.with(scope);
            return this;
        }

        public CreateFulfillment build() {
            return new CreateFulfillment(lines, trackingNumber, trackingCompany, trackingUrl, notifyCustomer,
                    extensions, scope);
        }
    }
}
