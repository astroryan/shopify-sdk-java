package io.github.astroryan.commerce.model;

import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.extension.PlatformExtension;
import io.github.astroryan.commerce.extension.VariantExtension;

import java.util.List;
import java.util.Optional;

/**
 * A sellable variant of a product.
 *
 * @param optionValues one value per option of the product; empty for a product without options
 * @param inventoryQuantity the total over all locations; null when the platform does not report it
 */
public record Variant(StoreRef store, String id, String productId, String sku, String barcode, Money price,
                      Money compareAtPrice, List<OptionValue> optionValues, Integer inventoryQuantity,
                      Extensions<VariantExtension> extensions) {

    /** The record's text with the addresses in it cut down to scheme, host and path ({@link DiagnosticText}). */
    @Override
    public String toString() {
        return DiagnosticText.of(this);
    }

    public Variant {
        optionValues = optionValues == null ? List.of() : List.copyOf(optionValues);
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
        builder.productId = productId;
        builder.sku = sku;
        builder.barcode = barcode;
        builder.price = price;
        builder.compareAtPrice = compareAtPrice;
        builder.optionValues = optionValues;
        builder.inventoryQuantity = inventoryQuantity;
        builder.extensions = extensions;
        return builder;
    }

    public static final class Builder {

        private StoreRef store;
        private String id;
        private String productId;
        private String sku;
        private String barcode;
        private Money price;
        private Money compareAtPrice;
        private List<OptionValue> optionValues;
        private Integer inventoryQuantity;
        private Extensions<VariantExtension> extensions = Extensions.none();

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

        public Builder productId(String productId) {
            this.productId = productId;
            return this;
        }

        public Builder sku(String sku) {
            this.sku = sku;
            return this;
        }

        public Builder barcode(String barcode) {
            this.barcode = barcode;
            return this;
        }

        public Builder price(Money price) {
            this.price = price;
            return this;
        }

        public Builder compareAtPrice(Money compareAtPrice) {
            this.compareAtPrice = compareAtPrice;
            return this;
        }

        public Builder optionValues(List<OptionValue> optionValues) {
            this.optionValues = optionValues;
            return this;
        }

        public Builder inventoryQuantity(Integer inventoryQuantity) {
            this.inventoryQuantity = inventoryQuantity;
            return this;
        }

        /** @throws IllegalArgumentException when an extension of the same platform was already added */
        public Builder extension(VariantExtension extension) {
            this.extensions = extensions.with(extension);
            return this;
        }

        public Variant build() {
            return new Variant(store, id, productId, sku, barcode, price, compareAtPrice, optionValues,
                    inventoryQuantity, extensions);
        }
    }
}
