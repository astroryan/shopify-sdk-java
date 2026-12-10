package io.github.astroryan.commerce.model;

import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.extension.CustomerExtension;
import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.extension.PlatformExtension;

import java.time.Instant;
import java.util.Optional;

/**
 * A customer.
 *
 * @param firstName null where the platform has one name field
 * @param lastName null where the platform has one name field
 */
public record Customer(StoreRef store, String id, String email, String phone, String fullName, String firstName,
                       String lastName, Address defaultAddress, Instant createdAt, Instant updatedAt,
                       Extensions<CustomerExtension> extensions) {

    /** The record's text with the addresses in it cut down to scheme, host and path ({@link DiagnosticText}). */
    @Override
    public String toString() {
        return DiagnosticText.of(this);
    }

    public Customer {
        extensions = extensions == null ? Extensions.none() : extensions;
    }

    public <E extends PlatformExtension> Optional<E> extension(Class<E> type) {
        return extensions.get(type);
    }

    public static Builder builder() {
        return new Builder();
    }

    public Builder toBuilder() {
        Builder builder = new Builder();
        builder.store = store;
        builder.id = id;
        builder.email = email;
        builder.phone = phone;
        builder.fullName = fullName;
        builder.firstName = firstName;
        builder.lastName = lastName;
        builder.defaultAddress = defaultAddress;
        builder.createdAt = createdAt;
        builder.updatedAt = updatedAt;
        builder.extensions = extensions;
        return builder;
    }

    public static final class Builder {

        private StoreRef store;
        private String id;
        private String email;
        private String phone;
        private String fullName;
        private String firstName;
        private String lastName;
        private Address defaultAddress;
        private Instant createdAt;
        private Instant updatedAt;
        private Extensions<CustomerExtension> extensions = Extensions.none();

        private Builder() {
        }

        public Builder store(StoreRef store) {
            this.store = store;
            return this;
        }

        public Builder id(String id) {
            this.id = id;
            return this;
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

        public Builder createdAt(Instant createdAt) {
            this.createdAt = createdAt;
            return this;
        }

        public Builder updatedAt(Instant updatedAt) {
            this.updatedAt = updatedAt;
            return this;
        }

        /** @throws IllegalArgumentException when an extension of the same platform was already added */
        public Builder extension(CustomerExtension extension) {
            this.extensions = extensions.with(extension);
            return this;
        }

        public Customer build() {
            return new Customer(store, id, email, phone, fullName, firstName, lastName, defaultAddress, createdAt,
                    updatedAt, extensions);
        }
    }
}
