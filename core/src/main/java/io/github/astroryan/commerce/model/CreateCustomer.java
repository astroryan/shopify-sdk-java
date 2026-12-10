package io.github.astroryan.commerce.model;

import io.github.astroryan.commerce.extension.CustomerExtension;
import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.extension.RequestScopeExtension;

/**
 * A new customer.
 *
 * <p>Names: a platform with one name field takes {@code fullName}, or {@code firstName} and
 * {@code lastName} joined by a space when {@code fullName} is not set. A platform with two name
 * fields takes {@code firstName} and {@code lastName}, and rejects a request that sets only
 * {@code fullName}.
 */
public record CreateCustomer(String email, String phone, String fullName, String firstName, String lastName,
                             Address defaultAddress, Extensions<CustomerExtension> extensions,
                             Extensions<RequestScopeExtension> scope) {

    /** The record's text with the addresses in it cut down to scheme, host and path ({@link DiagnosticText}). */
    @Override
    public String toString() {
        return DiagnosticText.of(this);
    }

    public CreateCustomer {
        extensions = extensions == null ? Extensions.none() : extensions;
        scope = scope == null ? Extensions.none() : scope;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String email;
        private String phone;
        private String fullName;
        private String firstName;
        private String lastName;
        private Address defaultAddress;
        private Extensions<CustomerExtension> extensions = Extensions.none();
        private Extensions<RequestScopeExtension> scope = Extensions.none();

        private Builder() {
        }

        public Builder email(String email) {
            this.email = email;
            return this;
        }

        public Builder phone(String phone) {
            this.phone = phone;
            return this;
        }

        public Builder fullName(String fullName) {
            this.fullName = fullName;
            return this;
        }

        public Builder firstName(String firstName) {
            this.firstName = firstName;
            return this;
        }

        public Builder lastName(String lastName) {
            this.lastName = lastName;
            return this;
        }

        public Builder defaultAddress(Address defaultAddress) {
            this.defaultAddress = defaultAddress;
            return this;
        }

        /** @throws IllegalArgumentException when an extension of the same platform was already added */
        public Builder extension(CustomerExtension extension) {
            this.extensions = extensions.with(extension);
            return this;
        }

        /** @throws IllegalArgumentException when a scope extension of the same platform was already added */
        public Builder scope(RequestScopeExtension scope) {
            this.scope = this.scope.with(scope);
            return this;
        }

        public CreateCustomer build() {
            return new CreateCustomer(email, phone, fullName, firstName, lastName, defaultAddress, extensions, scope);
        }
    }
}
