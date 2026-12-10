package io.github.astroryan.commerce.model;

import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.extension.OrderExtension;
import io.github.astroryan.commerce.extension.PlatformExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * An order.
 *
 * @param number the number the merchant and the customer see
 * @param currency the ISO 4217 code of the amounts
 * @param customerId null for a guest order
 */
public record Order(StoreRef store, String id, String number, OrderStatus status, PaymentStatus paymentStatus,
                    FulfillmentStatus fulfillmentStatus, String currency, Money subtotal, Money shippingTotal,
                    Money taxTotal, Money total, String customerId, String email, List<OrderLine> lines,
                    Address shippingAddress, Instant createdAt, Instant updatedAt, Instant cancelledAt,
                    Extensions<OrderExtension> extensions) {

    /** The record's text with the addresses in it cut down to scheme, host and path ({@link DiagnosticText}). */
    @Override
    public String toString() {
        return DiagnosticText.of(this);
    }

    public Order {
        lines = lines == null ? List.of() : List.copyOf(lines);
        extensions = extensions == null ? Extensions.none() : extensions;
    }

    /** The extension of the given class; empty for an order of another platform. */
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
        builder.number = number;
        builder.status = status;
        builder.paymentStatus = paymentStatus;
        builder.fulfillmentStatus = fulfillmentStatus;
        builder.currency = currency;
        builder.subtotal = subtotal;
        builder.shippingTotal = shippingTotal;
        builder.taxTotal = taxTotal;
        builder.total = total;
        builder.customerId = customerId;
        builder.email = email;
        builder.lines = lines;
        builder.shippingAddress = shippingAddress;
        builder.createdAt = createdAt;
        builder.updatedAt = updatedAt;
        builder.cancelledAt = cancelledAt;
        builder.extensions = extensions;
        return builder;
    }

    public static final class Builder {

        private StoreRef store;
        private String id;
        private String number;
        private OrderStatus status;
        private PaymentStatus paymentStatus;
        private FulfillmentStatus fulfillmentStatus;
        private String currency;
        private Money subtotal;
        private Money shippingTotal;
        private Money taxTotal;
        private Money total;
        private String customerId;
        private String email;
        private List<OrderLine> lines;
        private Address shippingAddress;
        private Instant createdAt;
        private Instant updatedAt;
        private Instant cancelledAt;
        private Extensions<OrderExtension> extensions = Extensions.none();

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

        public Builder number(String number) {
            this.number = number;
            return this;
        }

        public Builder status(OrderStatus status) {
            this.status = status;
            return this;
        }

        public Builder paymentStatus(PaymentStatus paymentStatus) {
            this.paymentStatus = paymentStatus;
            return this;
        }

        public Builder fulfillmentStatus(FulfillmentStatus fulfillmentStatus) {
            this.fulfillmentStatus = fulfillmentStatus;
            return this;
        }

        public Builder currency(String currency) {
            this.currency = currency;
            return this;
        }

        public Builder subtotal(Money subtotal) {
            this.subtotal = subtotal;
            return this;
        }

        public Builder shippingTotal(Money shippingTotal) {
            this.shippingTotal = shippingTotal;
            return this;
        }

        public Builder taxTotal(Money taxTotal) {
            this.taxTotal = taxTotal;
            return this;
        }

        public Builder total(Money total) {
            this.total = total;
            return this;
        }

        public Builder customerId(String customerId) {
            this.customerId = customerId;
            return this;
        }

        public Builder email(String email) {
            this.email = email;
            return this;
        }

        public Builder lines(List<OrderLine> lines) {
            this.lines = lines;
            return this;
        }

        public Builder shippingAddress(Address shippingAddress) {
            this.shippingAddress = shippingAddress;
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

        public Builder cancelledAt(Instant cancelledAt) {
            this.cancelledAt = cancelledAt;
            return this;
        }

        /** @throws IllegalArgumentException when an extension of the same platform was already added */
        public Builder extension(OrderExtension extension) {
            this.extensions = extensions.with(extension);
            return this;
        }

        public Order build() {
            return new Order(store, id, number, status, paymentStatus, fulfillmentStatus, currency, subtotal,
                    shippingTotal, taxTotal, total, customerId, email, lines, shippingAddress, createdAt, updatedAt,
                    cancelledAt, extensions);
        }
    }
}
