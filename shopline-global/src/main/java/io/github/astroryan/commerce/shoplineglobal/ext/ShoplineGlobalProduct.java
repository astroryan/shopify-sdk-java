package io.github.astroryan.commerce.shoplineglobal.ext;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.ProductExtension;

/**
 * The fields of a SHOPLINE global product that the unified product does not have. On a request, a field that
 * is not set is not sent; on a product read from the platform the extension is always present.
 *
 * @param subtitle           {@code subtitle}
 * @param spu                {@code spu}, the merchant's code of the product
 * @param productCategory    {@code product_category}, the category the merchant defined
 * @param standardCategoryId {@code standard_category_id}; SHOPLINE takes it on update only, so it is refused
 *                           on create
 * @param path               read only: {@code path}, the product's path in the online store
 * @param rawStatus          read only: {@code status} as SHOPLINE sent it
 */
public record ShoplineGlobalProduct(String subtitle, String spu, String productCategory, String standardCategoryId,
                                    String path, String rawStatus) implements ProductExtension {

    @Override
    public Platform platform() {
        return Platform.SHOPLINE_GLOBAL;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String subtitle;
        private String spu;
        private String productCategory;
        private String standardCategoryId;

        private Builder() {
        }

        public Builder subtitle(String subtitle) {
            this.subtitle = subtitle;
            return this;
        }

        public Builder spu(String spu) {
            this.spu = spu;
            return this;
        }

        public Builder productCategory(String productCategory) {
            this.productCategory = productCategory;
            return this;
        }

        public Builder standardCategoryId(String standardCategoryId) {
            this.standardCategoryId = standardCategoryId;
            return this;
        }

        public ShoplineGlobalProduct build() {
            return new ShoplineGlobalProduct(subtitle, spu, productCategory, standardCategoryId, null, null);
        }
    }
}
