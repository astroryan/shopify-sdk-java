package io.github.astroryan.commerce.model;

import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.extension.RequestScopeExtension;

import java.time.Instant;

/**
 * Which orders to list. Every filter that is set must hold. A filter the platform cannot apply on
 * its server fails the call with {@code UnsupportedCapabilityException}, whose message contains the
 * filter's name as it is written here ({@code createdAfter}, {@code createdBefore},
 * {@code updatedAfter}, {@code updatedBefore}, {@code status}).
 *
 * @param createdAfter orders created at or after this time
 * @param createdBefore orders created at or before this time
 * @param updatedAfter orders updated at or after this time
 * @param updatedBefore orders updated at or before this time
 * @param pageSize null for the platform's default; a value above the platform's maximum for the
 *                 list is reduced to the maximum
 * @param cursor null for the first page, otherwise the {@code nextCursor} of the page before
 */
public record OrderQuery(Instant createdAfter, Instant createdBefore, Instant updatedAfter, Instant updatedBefore,
                         OrderStatus status, Integer pageSize, String cursor,
                         Extensions<RequestScopeExtension> scope) {

    /** The record's text with the addresses in it cut down to scheme, host and path ({@link DiagnosticText}). */
    @Override
    public String toString() {
        return DiagnosticText.of(this);
    }

    public OrderQuery {
        scope = scope == null ? Extensions.none() : scope;
    }

    /** The same query at another page. */
    public OrderQuery withCursor(String cursor) {
        return new OrderQuery(createdAfter, createdBefore, updatedAfter, updatedBefore, status, pageSize, cursor, scope);
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private Instant createdAfter;
        private Instant createdBefore;
        private Instant updatedAfter;
        private Instant updatedBefore;
        private OrderStatus status;
        private Integer pageSize;
        private String cursor;
        private Extensions<RequestScopeExtension> scope = Extensions.none();

        private Builder() {
        }

        public Builder createdAfter(Instant createdAfter) {
            this.createdAfter = createdAfter;
            return this;
        }

        public Builder createdBefore(Instant createdBefore) {
            this.createdBefore = createdBefore;
            return this;
        }

        public Builder updatedAfter(Instant updatedAfter) {
            this.updatedAfter = updatedAfter;
            return this;
        }

        public Builder updatedBefore(Instant updatedBefore) {
            this.updatedBefore = updatedBefore;
            return this;
        }

        public Builder status(OrderStatus status) {
            this.status = status;
            return this;
        }

        public Builder pageSize(Integer pageSize) {
            this.pageSize = pageSize;
            return this;
        }

        public Builder cursor(String cursor) {
            this.cursor = cursor;
            return this;
        }

        /** @throws IllegalArgumentException when a scope extension of the same platform was already added */
        public Builder scope(RequestScopeExtension scope) {
            this.scope = this.scope.with(scope);
            return this;
        }

        public OrderQuery build() {
            return new OrderQuery(createdAfter, createdBefore, updatedAfter, updatedBefore, status, pageSize, cursor,
                    scope);
        }
    }
}
