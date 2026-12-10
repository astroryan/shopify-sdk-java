package io.github.astroryan.commerce.shopify.ext;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.ProductExtension;
import io.github.astroryan.commerce.model.DiagnosticText;

/**
 * What a Shopify product has beyond the unified fields. On create and update a field that is null is
 * not sent; no field is required.
 *
 * @param productType      free text, for example {@code Shirts}
 * @param templateSuffix   the theme template of the product page
 * @param seoTitle         the title for search engines
 * @param seoDescription   the description for search engines
 * @param category         the ID of the product's taxonomy category ({@code gid://shopify/TaxonomyCategory/…})
 * @param legacyResourceId read only: the numeric ID that the REST Admin API uses
 * @param onlineStoreUrl   read only: null when the product is not published to the online store
 * @param moreVariants     read only: true when the product has more variants than {@code Product.variants}
 *                         shows; {@code variants().list(productId)} returns all of them
 */
public record ShopifyProduct(String productType, String templateSuffix, String seoTitle, String seoDescription,
                             String category, String legacyResourceId, String onlineStoreUrl, Boolean moreVariants)
    implements ProductExtension {

    @Override
    @JsonIgnore
    public Platform platform() {
        return Platform.SHOPIFY;
    }

    /** The record's text with {@code onlineStoreUrl} cut down to scheme, host and path ({@link DiagnosticText}). */
    @Override
    public String toString() {
        return DiagnosticText.of(this);
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String productType;
        private String templateSuffix;
        private String seoTitle;
        private String seoDescription;
        private String category;

        private Builder() {
        }

        public Builder productType(String productType) {
            this.productType = productType;
            return this;
        }

        public Builder templateSuffix(String templateSuffix) {
            this.templateSuffix = templateSuffix;
            return this;
        }

        public Builder seoTitle(String seoTitle) {
            this.seoTitle = seoTitle;
            return this;
        }

        public Builder seoDescription(String seoDescription) {
            this.seoDescription = seoDescription;
            return this;
        }

        public Builder category(String category) {
            this.category = category;
            return this;
        }

        public ShopifyProduct build() {
            return new ShopifyProduct(productType, templateSuffix, seoTitle, seoDescription, category, null, null, null);
        }
    }
}
