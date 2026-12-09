package io.github.astroryan.commerce.model;

import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.extension.RequestScopeExtension;
import io.github.astroryan.commerce.extension.VariantExtension;

import java.util.List;

/** A new variant, inside {@link CreateProduct} or for {@code variants().create}. */
public record CreateVariant(String sku, String barcode, Money price, Money compareAtPrice,
                            List<OptionValue> optionValues, Extensions<VariantExtension> extensions,
                            Extensions<RequestScopeExtension> scope) {

    /** The record's text with the addresses in it cut down to scheme, host and path ({@link DiagnosticText}). */
    @Override
    public String toString() {
        return DiagnosticText.of(this);
    }

    public CreateVariant {
        optionValues = optionValues == null ? List.of() : List.copyOf(optionValues);
        extensions = extensions == null ? Extensions.none() : extensions;
        scope = scope == null ? Extensions.none() : scope;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String sku;
        private String barcode;
        private Money price;
        private Money compareAtPrice;
        private List<OptionValue> optionValues;
        private Extensions<VariantExtension> extensions = Extensions.none();
        private Extensions<RequestScopeExtension> scope = Extensions.none();

        private Builder() {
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

        /** @throws IllegalArgumentException when an extension of the same platform was already added */
        public Builder extension(VariantExtension extension) {
            this.extensions = extensions.with(extension);
            return this;
        }

        /** @throws IllegalArgumentException when a scope extension of the same platform was already added */
        public Builder scope(RequestScopeExtension scope) {
            this.scope = this.scope.with(scope);
            return this;
        }

        public CreateVariant build() {
            return new CreateVariant(sku, barcode, price, compareAtPrice, optionValues, extensions, scope);
        }
    }
}
