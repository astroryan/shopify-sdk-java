package io.github.astroryan.commerce.cafe24.ext;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.VariantExtension;

import java.math.BigDecimal;

/**
 * What a Cafe24 variant has beyond the unified one.
 *
 * @param additionalAmount what the variant costs more (or, negative, less) than the product; the
 *                         unified price is the product's price plus this. On a write the unified
 *                         price decides, and a value here is used only when no price is set
 * @param useInventory     {@code "T"} when Cafe24 counts the stock of this variant
 * @param display          {@code "T"} shown
 * @param selling          {@code "T"} on sale
 */
public record Cafe24Variant(@JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal additionalAmount,
                            String useInventory, String display, String selling) implements VariantExtension {

    @Override
    @JsonIgnore
    public Platform platform() {
        return Platform.CAFE24;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private BigDecimal additionalAmount;
        private String useInventory;
        private String display;
        private String selling;

        private Builder() {
        }

        public Builder additionalAmount(BigDecimal additionalAmount) {
            this.additionalAmount = additionalAmount;
            return this;
        }

        public Builder useInventory(String useInventory) {
            this.useInventory = useInventory;
            return this;
        }

        public Builder display(String display) {
            this.display = display;
            return this;
        }

        public Builder selling(String selling) {
            this.selling = selling;
            return this;
        }

        public Cafe24Variant build() {
            return new Cafe24Variant(additionalAmount, useInventory, display, selling);
        }
    }
}
