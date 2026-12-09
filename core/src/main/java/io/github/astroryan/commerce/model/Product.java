package io.github.astroryan.commerce.model;

import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.extension.PlatformExtension;
import io.github.astroryan.commerce.extension.ProductExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * A product.
 *
 * @param variants at least one on a product that was read from a platform
 */
public record Product(StoreRef store, String id, String title, String descriptionHtml, String handle,
                      ProductStatus status, String vendor, List<String> tags, List<ProductOption> options,
                      List<Variant> variants, List<Image> images, Instant createdAt, Instant updatedAt,
                      Extensions<ProductExtension> extensions) {

    /** The record's text with the addresses in it cut down to scheme, host and path ({@link DiagnosticText}). */
    @Override
    public String toString() {
        return DiagnosticText.of(this);
    }

    public Product {
        tags = tags == null ? List.of() : List.copyOf(tags);
        options = options == null ? List.of() : List.copyOf(options);
        variants = variants == null ? List.of() : List.copyOf(variants);
        images = images == null ? List.of() : List.copyOf(images);
        extensions = extensions == null ? Extensions.none() : extensions;
    }

    /** The extension of the given class; empty for a product of another platform. */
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
        builder.title = title;
        builder.descriptionHtml = descriptionHtml;
        builder.handle = handle;
        builder.status = status;
        builder.vendor = vendor;
        builder.tags = tags;
        builder.options = options;
        builder.variants = variants;
        builder.images = images;
        builder.createdAt = createdAt;
        builder.updatedAt = updatedAt;
        builder.extensions = extensions;
        return builder;
    }

    public static final class Builder {

        private StoreRef store;
        private String id;
        private String title;
        private String descriptionHtml;
        private String handle;
        private ProductStatus status;
        private String vendor;
        private List<String> tags;
        private List<ProductOption> options;
        private List<Variant> variants;
        private List<Image> images;
        private Instant createdAt;
        private Instant updatedAt;
        private Extensions<ProductExtension> extensions = Extensions.none();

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

        public Builder variants(List<Variant> variants) {
            this.variants = variants;
            return this;
        }

        public Builder images(List<Image> images) {
            this.images = images;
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
        public Builder extension(ProductExtension extension) {
            this.extensions = extensions.with(extension);
            return this;
        }

        public Product build() {
            return new Product(store, id, title, descriptionHtml, handle, status, vendor, tags, options, variants,
                    images, createdAt, updatedAt, extensions);
        }
    }
}
