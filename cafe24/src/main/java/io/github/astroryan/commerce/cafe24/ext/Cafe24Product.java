package io.github.astroryan.commerce.cafe24.ext;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.ProductExtension;

import java.math.BigDecimal;
import java.util.List;

/**
 * What a Cafe24 product has beyond the unified one. Flags are Cafe24's letters ({@code "T"},
 * {@code "F"}), codes are Cafe24's own.
 *
 * @param supplyPrice       <b>required on create</b>; Cafe24 refuses a product without it
 * @param display           {@code "T"} shown in the shop. Set on a write it wins over the unified status
 * @param selling           {@code "T"} on sale. Set on a write it wins over the unified status
 * @param taxType           {@code A} taxable, {@code B} duty-free, {@code C} small goods
 * @param categoryNos       the categories the product is displayed in; written on create only
 * @param productCondition  {@code N} new, {@code U} pre-owned, and Cafe24's other letters
 * @param productCode       read only: Cafe24's own code, such as {@code P000000T}
 * @param shopNo            read only: the shop the product was read from
 * @param soldOut           read only
 * @param approveStatus     read only
 */
public record Cafe24Product(@JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal supplyPrice, String display,
                            String selling, @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal retailPrice,
                            String taxType, Integer taxRate, String customProductCode, String brandCode,
                            String manufacturerCode, String supplierCode, List<Integer> categoryNos, String hscode,
                            String productCondition, String engProductName, String productCode, Integer shopNo,
                            String soldOut, String approveStatus) implements ProductExtension {

    public Cafe24Product {
        categoryNos = categoryNos == null ? null : List.copyOf(categoryNos);
    }

    @Override
    @JsonIgnore
    public Platform platform() {
        return Platform.CAFE24;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** The fields a caller may write; the read-only ones have no method. */
    public static final class Builder {

        private BigDecimal supplyPrice;
        private String display;
        private String selling;
        private BigDecimal retailPrice;
        private String taxType;
        private Integer taxRate;
        private String customProductCode;
        private String brandCode;
        private String manufacturerCode;
        private String supplierCode;
        private List<Integer> categoryNos;
        private String hscode;
        private String productCondition;
        private String engProductName;

        private Builder() {
        }

        public Builder supplyPrice(BigDecimal supplyPrice) {
            this.supplyPrice = supplyPrice;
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

        public Builder retailPrice(BigDecimal retailPrice) {
            this.retailPrice = retailPrice;
            return this;
        }

        public Builder taxType(String taxType) {
            this.taxType = taxType;
            return this;
        }

        public Builder taxRate(Integer taxRate) {
            this.taxRate = taxRate;
            return this;
        }

        public Builder customProductCode(String customProductCode) {
            this.customProductCode = customProductCode;
            return this;
        }

        public Builder brandCode(String brandCode) {
            this.brandCode = brandCode;
            return this;
        }

        public Builder manufacturerCode(String manufacturerCode) {
            this.manufacturerCode = manufacturerCode;
            return this;
        }

        public Builder supplierCode(String supplierCode) {
            this.supplierCode = supplierCode;
            return this;
        }

        public Builder categoryNos(List<Integer> categoryNos) {
            this.categoryNos = categoryNos;
            return this;
        }

        public Builder hscode(String hscode) {
            this.hscode = hscode;
            return this;
        }

        public Builder productCondition(String productCondition) {
            this.productCondition = productCondition;
            return this;
        }

        public Builder engProductName(String engProductName) {
            this.engProductName = engProductName;
            return this;
        }

        public Cafe24Product build() {
            return new Cafe24Product(supplyPrice, display, selling, retailPrice, taxType, taxRate, customProductCode,
                brandCode, manufacturerCode, supplierCode, categoryNos, hscode, productCondition, engProductName, null,
                null, null, null);
        }
    }
}
