package io.github.astroryan.commerce.model;

import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.extension.ProductExtension;
import io.github.astroryan.commerce.extension.RequestScopeExtension;

import java.util.List;

/**
 * A change to a product. A field that is not set is left unchanged; an empty tag list removes all
 * tags. Variants are changed through the variant operations.
 */
public record UpdateProduct(String title, String descriptionHtml, String handle, ProductStatus status, String vendor,
                            List<String> tags, Extensions<ProductExtension> extensions,
                            Extensions<RequestScopeExtension> scope) {

    /** The record's text with the addresses in it cut down to scheme, host and path ({@link DiagnosticText}). */
    @Override
    public String toString() {
        return DiagnosticText.of(this);
    }

    public UpdateProduct {
        tags = tags == null ? null : List.copyOf(tags);
        extensions = extensions == null ? Extensions.none() : extensions;
        scope = scope == null ? Extensions.none() : scope;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String title;
        private String descriptionHtml;
        private String handle;
        private ProductStatus status;
        private String vendor;
        private List<String> tags;
        private Extensions<ProductExtension> extensions = Extensions.none();
        private Extensions<RequestScopeExtension> scope = Extensions.none();

        private Builder() {
        }

        public Builder title(String title) {
            this.title = title;
            return this;
        }

        public Builder descriptionHtml(String descriptionHtml) {
            this.descriptionHtml = descriptionHtml;
            return this;
        }

        public Builder handle(String handle) {
            this.handle = handle;
            return this;
        }

        public Builder status(ProductStatus status) {
            this.status = status;
            return this;
        }

        public Builder vendor(String vendor) {
            this.vendor = vendor;
            return this;
        }

        public Builder tags(List<String> tags) {
            this.tags = tags;
            return this;
        }

        /** @throws IllegalArgumentException when an extension of the same platform was already added */
        public Builder extension(ProductExtension extension) {
            this.extensions = extensions.with(extension);
            return this;
        }

        /** @throws IllegalArgumentException when a scope extension of the same platform was already added */
        public Builder scope(RequestScopeExtension scope) {
            this.scope = this.scope.with(scope);
            return this;
        }

        public UpdateProduct build() {
            return new UpdateProduct(title, descriptionHtml, handle, status, vendor, tags, extensions, scope);
        }
    }
}
