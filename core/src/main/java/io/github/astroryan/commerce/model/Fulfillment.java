package io.github.astroryan.commerce.model;

import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.extension.FulfillmentExtension;
import io.github.astroryan.commerce.extension.PlatformExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * One shipment of an order.
 *
 * @param status see {@link FulfillmentStatus} for its meaning on a single fulfillment
 * @param lines the shipped lines; empty when the platform does not say which
 */
public record Fulfillment(StoreRef store, String id, String orderId, FulfillmentStatus status, String trackingNumber,
                          String trackingCompany, String trackingUrl, List<FulfillmentLine> lines, Instant createdAt,
                          Extensions<FulfillmentExtension> extensions) {

    /** The record's text with the addresses in it cut down to scheme, host and path ({@link DiagnosticText}). */
    @Override
    public String toString() {
        return DiagnosticText.of(this);
    }

    public Fulfillment {
        lines = lines == null ? List.of() : List.copyOf(lines);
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
        builder.orderId = orderId;
        builder.status = status;
        builder.trackingNumber = trackingNumber;
        builder.trackingCompany = trackingCompany;
        builder.trackingUrl = trackingUrl;
        builder.lines = lines;
        builder.createdAt = createdAt;
        builder.extensions = extensions;
        return builder;
    }

    public static final class Builder {

        private StoreRef store;
        private String id;
        private String orderId;
        private FulfillmentStatus status;
        private String trackingNumber;
        private String trackingCompany;
        private String trackingUrl;
        private List<FulfillmentLine> lines;
        private Instant createdAt;
        private Extensions<FulfillmentExtension> extensions = Extensions.none();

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

        public Builder orderId(String orderId) {
            this.orderId = orderId;
            return this;
        }

        public Builder status(FulfillmentStatus status) {
            this.status = status;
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

        public Builder lines(List<FulfillmentLine> lines) {
            this.lines = lines;
            return this;
        }

        public Builder createdAt(Instant createdAt) {
            this.createdAt = createdAt;
            return this;
        }

        /** @throws IllegalArgumentException when an extension of the same platform was already added */
        public Builder extension(FulfillmentExtension extension) {
            this.extensions = extensions.with(extension);
            return this;
        }

        public Fulfillment build() {
            return new Fulfillment(store, id, orderId, status, trackingNumber, trackingCompany, trackingUrl, lines,
                    createdAt, extensions);
        }
    }
}
