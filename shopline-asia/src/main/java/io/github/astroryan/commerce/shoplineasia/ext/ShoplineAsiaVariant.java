package io.github.astroryan.commerce.shoplineasia.ext;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.VariantExtension;

import java.math.BigDecimal;

/**
 * What a SHOPLINE Asia variation (or a product without variations) has beyond the unified
 * {@code Variant}. Amounts are in the store's currency.
 *
 * @param priceSale the platform's sale price as it is stored; zero means "not on sale". The unified
 *                  {@code price} is this value when it is above zero, and {@code compareAtPrice}
 *                  is then the platform's {@code price}. On a write it cannot be combined with
 *                  {@code compareAtPrice}
 * @param mpn       on a write only for a product without variations
 */
public record ShoplineAsiaVariant(BigDecimal memberPrice, BigDecimal retailPrice, BigDecimal cost, BigDecimal priceSale,
                                  String gtin, String mpn, Long preorderLimit) implements VariantExtension {

    @Override
    public Platform platform() {
        return Platform.SHOPLINE_ASIA;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private BigDecimal memberPrice;
        private BigDecimal retailPrice;
        private BigDecimal cost;
        private BigDecimal priceSale;
        private String gtin;
        private String mpn;
        private Long preorderLimit;

        private Builder() {
        }

        public Builder memberPrice(BigDecimal memberPrice) {
            this.memberPrice = memberPrice;
            return this;
        }

        public Builder retailPrice(BigDecimal retailPrice) {
            this.retailPrice = retailPrice;
            return this;
        }

        public Builder cost(BigDecimal cost) {
            this.cost = cost;
            return this;
        }

        public Builder priceSale(BigDecimal priceSale) {
            this.priceSale = priceSale;
            return this;
        }

        public Builder gtin(String gtin) {
            this.gtin = gtin;
            return this;
        }

        public Builder mpn(String mpn) {
            this.mpn = mpn;
            return this;
        }

        public Builder preorderLimit(Long preorderLimit) {
            this.preorderLimit = preorderLimit;
            return this;
        }

        public ShoplineAsiaVariant build() {
            return new ShoplineAsiaVariant(memberPrice, retailPrice, cost, priceSale, gtin, mpn, preorderLimit);
        }
    }
}
