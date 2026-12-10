package io.github.astroryan.commerce.shopify.ext;

import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.extension.ProductExtension;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** What an extension record prints. Re-review of 2026-12-10: no query or user information of an address. */
class ShopifyExtensionTextTest {

    @Test
    void aProductPrintsItsOnlineStoreUrlWithoutQueryAndUserInformation() {
        ShopifyProduct product = new ShopifyProduct("Shirts", null, null, null, null, "108828309",
            "https://preview:s3cret-user@acme.myshopify.com/products/board?preview_key=s3cret-key#s3cret-fragment", false);

        assertThat(product.toString()).doesNotContain("s3cret")
            .isEqualTo("ShopifyProduct[productType=Shirts, templateSuffix=null, seoTitle=null, seoDescription=null, category=null, "
                + "legacyResourceId=108828309, onlineStoreUrl=https://acme.myshopify.com/products/board?***, moreVariants=false]");
        // And as part of the entity that carries it
        assertThat(Extensions.<ProductExtension>none().with(product).toString()).doesNotContain("s3cret")
            .contains("https://acme.myshopify.com/products/board?***");
    }
}
