package io.github.astroryan.commerce.model;

import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.extension.RequestScopeExtension;

/**
 * Which customers to list.
 *
 * @param pageSize null for the platform's default; a value above the platform's maximum for the
 *                 list is reduced to the maximum
 * @param cursor null for the first page, otherwise the {@code nextCursor} of the page before
 */
public record CustomerQuery(Integer pageSize, String cursor, Extensions<RequestScopeExtension> scope) {

    /** The record's text with the addresses in it cut down to scheme, host and path ({@link DiagnosticText}). */
    @Override
    public String toString() {
        return DiagnosticText.of(this);
    }

    public CustomerQuery {
        scope = scope == null ? Extensions.none() : scope;
    }

    /** The same query at another page. */
    public CustomerQuery withCursor(String cursor) {
        return new CustomerQuery(pageSize, cursor, scope);
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private Integer pageSize;
        private String cursor;
        private Extensions<RequestScopeExtension> scope = Extensions.none();

        private Builder() {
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

        public CustomerQuery build() {
            return new CustomerQuery(pageSize, cursor, scope);
        }
    }
}
