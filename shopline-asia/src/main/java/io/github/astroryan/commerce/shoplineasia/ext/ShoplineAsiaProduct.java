package io.github.astroryan.commerce.shoplineasia.ext;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.ProductExtension;

import java.util.List;
import java.util.Map;

/**
 * What a SHOPLINE Asia product has beyond the unified {@code Product}.
 *
 * <p>Text is a translation object on this platform. The unified {@code title} and
 * {@code descriptionHtml} are the text in the store's default language; the maps here hold every
 * language, keyed as the platform writes them ({@code en}, {@code zh-hant}, {@code zh-cn},
 * {@code vi}, {@code ms}, {@code ja}, {@code th}, {@code id}, {@code de}, {@code fr}). On a write
 * the maps are sent together with the unified text, which wins for the default language.
 *
 * @param summaryTranslations the short text under the title; it has no unified field
 * @param retailStatus        read only: the POS status, {@code active} or {@code draft}
 * @param samePrice           whether all variations take the product's prices
 * @param unlimitedQuantity   true when the platform does not count inventory for the product
 * @param rawStatus           read only: {@code active}, {@code draft}, {@code hidden} or {@code removed}
 * @param syntheticVariant    read only: true when the product has no variations, so that its one
 *                            unified variant is the product itself and has the product's ID
 */
public record ShoplineAsiaProduct(Map<String, String> titleTranslations, Map<String, String> descriptionTranslations,
                                  Map<String, String> summaryTranslations, List<String> categoryIds,
                                  String retailStatus, Boolean samePrice, Boolean unlimitedQuantity, String rawStatus,
                                  Boolean syntheticVariant) implements ProductExtension {

    @Override
    public Platform platform() {
        return Platform.SHOPLINE_ASIA;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private Map<String, String> titleTranslations;
        private Map<String, String> descriptionTranslations;
        private Map<String, String> summaryTranslations;
        private List<String> categoryIds;
        private Boolean samePrice;
        private Boolean unlimitedQuantity;

        private Builder() {
        }

        public Builder titleTranslations(Map<String, String> titleTranslations) {
            this.titleTranslations = titleTranslations;
            return this;
        }

        public Builder descriptionTranslations(Map<String, String> descriptionTranslations) {
            this.descriptionTranslations = descriptionTranslations;
            return this;
        }

        public Builder summaryTranslations(Map<String, String> summaryTranslations) {
            this.summaryTranslations = summaryTranslations;
            return this;
        }

        public Builder categoryIds(List<String> categoryIds) {
            this.categoryIds = categoryIds;
            return this;
        }

        public Builder samePrice(Boolean samePrice) {
            this.samePrice = samePrice;
            return this;
        }

        public Builder unlimitedQuantity(Boolean unlimitedQuantity) {
            this.unlimitedQuantity = unlimitedQuantity;
            return this;
        }

        public ShoplineAsiaProduct build() {
            return new ShoplineAsiaProduct(titleTranslations, descriptionTranslations, summaryTranslations, categoryIds,
                null, samePrice, unlimitedQuantity, null, null);
        }
    }
}
