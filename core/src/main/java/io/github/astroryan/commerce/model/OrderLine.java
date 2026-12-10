package io.github.astroryan.commerce.model;

import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.extension.OrderLineExtension;
import io.github.astroryan.commerce.extension.PlatformExtension;

import java.util.Optional;

/**
 * One line of an order.
 *
 * @param unitPrice the price of one unit before discounts
 * @param total what the customer pays for the line
 */
public record OrderLine(String id, String productId, String variantId, String sku, String title, Integer quantity,
                        Money unitPrice, Money total, Extensions<OrderLineExtension> extensions) {

    /** The record's text with the addresses in it cut down to scheme, host and path ({@link DiagnosticText}). */
    @Override
    public String toString() {
        return DiagnosticText.of(this);
    }

    public OrderLine {
        extensions = extensions == null ? Extensions.none() : extensions;
    }

    public <E extends PlatformExtension> Optional<E> extension(Class<E> type) {
        return extensions.get(type);
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String id;
        private String productId;
        private String variantId;
        private String sku;
        private String title;
        private Integer quantity;
        private Money unitPrice;
        private Money total;
        private Extensions<OrderLineExtension> extensions = Extensions.none();

        private Builder() {
        }

        public Builder id(String id) {
            this.id = id;
            return this;
        }

        public Builder productId(String productId) {
            this.productId = productId;
            return this;
        }

        public Builder variantId(String variantId) {
            this.variantId = variantId;
            return this;
        }

        public Builder sku(String sku) {
            this.sku = sku;
            return this;
        }

        public Builder title(String title) {
            this.title = title;
            return this;
        }

        public Builder quantity(Integer quantity) {
            this.quantity = quantity;
            return this;
        }

        public Builder unitPrice(Money unitPrice) {
            this.unitPrice = unitPrice;
            return this;
        }

        public Builder total(Money total) {
            this.total = total;
            return this;
        }

        /** @throws IllegalArgumentException when an extension of the same platform was already added */
        public Builder extension(OrderLineExtension extension) {
            this.extensions = extensions.with(extension);
            return this;
        }

        public OrderLine build() {
            return new OrderLine(id, productId, variantId, sku, title, quantity, unitPrice, total, extensions);
        }
    }
}
