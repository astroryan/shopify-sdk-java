package io.github.astroryan.commerce.model;

import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.extension.ProductExtension;
import io.github.astroryan.commerce.extension.RequestScopeExtension;

import java.util.ArrayList;
import java.util.List;

/**
 * A new product. The same request can be sent to any platform: each adapter reads the extension of
 * its own platform and ignores the others.
 */
public record CreateProduct(String title, String descriptionHtml, String handle, ProductStatus status, String vendor,
                            List<String> tags, List<ProductOption> options, List<CreateVariant> variants,
                            List<Image> images, Extensions<ProductExtension> extensions,
                            Extensions<RequestScopeExtension> scope) {

    /** The record's text with the addresses in it cut down to scheme, host and path ({@link DiagnosticText}). */
    @Override
    public String toString() {
        return DiagnosticText.of(this);
    }

    public CreateProduct {
        tags = tags == null ? List.of() : List.copyOf(tags);
        options = options == null ? List.of() : List.copyOf(options);
        variants = variants == null ? List.of() : List.copyOf(variants);
        images = images == null ? List.of() : List.copyOf(images);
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
        private List<ProductOption> options;
        private final List<CreateVariant> variants = new ArrayList<>();
        private List<Image> images;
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

        public Builder options(List<ProductOption> options) {
            this.options = options;
            return this;
        }

        /** Adds one variant. */
        public Builder variant(CreateVariant variant) {
            this.variants.add(variant);
            return this;
        }

        public Builder images(List<Image> images) {
            this.images = images;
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

        public CreateProduct build() {
            return new CreateProduct(title, descriptionHtml, handle, status, vendor, tags, options, variants, images,
                    extensions, scope);
        }
    }
}
