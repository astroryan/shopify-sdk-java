package io.github.astroryan.commerce.extension;

import io.github.astroryan.commerce.api.standin.Platform;
import io.github.astroryan.commerce.model.CreateProduct;
import io.github.astroryan.commerce.model.ProductQuery;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The rules of design section 6.2 that the core enforces for every adapter. */
class ExtensionsTest {

    private static final TestCafe24Product CAFE24 = new TestCafe24Product(new BigDecimal("21000.00"), null);
    private static final TestShopifyProduct SHOPIFY = new TestShopifyProduct("Shirts");

    /** What a CommerceListener would be told: "target platform:ignored class". */
    private final List<String> reported = new ArrayList<>();
    private final BiConsumer<Platform, Class<?>> listener =
            (target, extensionType) -> reported.add(target + ":" + extensionType.getSimpleName());

    @Test
    void aForeignExtensionIsIgnoredAndReportedToTheListener() {
        Extensions<ProductExtension> extensions = Extensions.of(List.of(CAFE24, SHOPIFY));

        assertThat(extensions.select(Platform.SHOPIFY, TestShopifyProduct.class, listener)).contains(SHOPIFY);

        assertThat(reported).containsExactly("SHOPIFY:TestCafe24Product");
    }

    @Test
    void theSameRequestServesEveryPlatform() {
        CreateProduct request = CreateProduct.builder().title("Linen shirt").extension(CAFE24).extension(SHOPIFY).build();

        assertThat(request.extensions().select(Platform.CAFE24, TestCafe24Product.class, listener)).contains(CAFE24);
        assertThat(request.extensions().select(Platform.SHOPIFY, TestShopifyProduct.class, listener)).contains(SHOPIFY);
        assertThat(request.extensions().select(Platform.SHOPLINE_ASIA, TestShopifyProduct.class, listener)).isEmpty();

        assertThat(reported).containsExactly("CAFE24:TestShopifyProduct", "SHOPIFY:TestCafe24Product",
                "SHOPLINE_ASIA:TestShopifyProduct", "SHOPLINE_ASIA:TestCafe24Product");
    }

    @Test
    void aPlatformWithoutAnExtensionForTheEntityStillReportsTheForeignOnes() {
        Extensions.<ProductExtension>of(List.of(CAFE24)).reportIgnored(Platform.SHOPLINE_GLOBAL, listener);

        assertThat(reported).containsExactly("SHOPLINE_GLOBAL:TestCafe24Product");
    }

    @Test
    void aForeignScopeExtensionOnAQueryIsReportedToo() {
        ProductQuery query = ProductQuery.builder().scope(new TestCafe24Shop(2)).build();

        query.scope().reportIgnored(Platform.SHOPIFY, listener);

        assertThat(reported).containsExactly("SHOPIFY:TestCafe24Shop");
    }

    @Test
    void nothingIsReportedWhenTheRequestHasOnlyTheTargetsExtension() {
        assertThat(Extensions.<ProductExtension>of(List.of(CAFE24)).select(Platform.CAFE24, TestCafe24Product.class, listener))
                .contains(CAFE24);

        assertThat(reported).isEmpty();
    }

    @Test
    void aDuplicateOfTheSamePlatformAndEntityIsRejectedByTheBuilder() {
        CreateProduct.Builder builder = CreateProduct.builder().extension(CAFE24);

        assertThatThrownBy(() -> builder.extension(new TestCafe24Product(BigDecimal.ONE, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("CAFE24")
                .hasMessageContaining("TestCafe24Product");
    }

    @Test
    void aDuplicateScopeExtensionIsRejectedByTheBuilder() {
        ProductQuery.Builder builder = ProductQuery.builder().scope(new TestCafe24Shop(1));

        assertThatThrownBy(() -> builder.scope(new TestCafe24Shop(2))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aDuplicateIsRejectedWhenExtensionsAreBuiltFromAList() {
        assertThatThrownBy(() -> Extensions.<ProductExtension>of(List.of(CAFE24, CAFE24)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void anEntityExtensionAndAScopeExtensionOfOnePlatformDoNotCollide() {
        CreateProduct request = CreateProduct.builder().extension(CAFE24).scope(new TestCafe24Shop(2)).build();

        assertThat(request.extensions().get(TestCafe24Product.class)).contains(CAFE24);
        assertThat(request.scope().get(TestCafe24Shop.class)).contains(new TestCafe24Shop(2));
    }

    @Test
    void anExtensionOfTheTargetPlatformOfTheWrongClassIsAnError() {
        Extensions<ProductExtension> extensions =
                Extensions.of(List.of(new OpaqueExtension(Platform.SHOPIFY, com.fasterxml.jackson.databind.node.NullNode.instance)));

        assertThatThrownBy(() -> extensions.select(Platform.SHOPIFY, TestShopifyProduct.class, listener))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("TestShopifyProduct");
    }

    @Test
    void getFindsAnExtensionByItsClassAndIsEmptyForAnotherPlatform() {
        Extensions<ProductExtension> extensions = Extensions.of(List.of(CAFE24));

        assertThat(extensions.get(TestCafe24Product.class)).contains(CAFE24);
        assertThat(extensions.get(TestShopifyProduct.class)).isEmpty();
        assertThat(Extensions.none().get(TestCafe24Product.class)).isEmpty();
    }

    @Test
    void withReturnsACopyAndLeavesTheOriginalUnchanged() {
        Extensions<ProductExtension> one = Extensions.<ProductExtension>none().with(CAFE24);
        Extensions<ProductExtension> two = one.with(SHOPIFY);

        assertThat(one.all()).containsExactly(CAFE24);
        assertThat(two.all()).containsExactly(SHOPIFY, CAFE24);
        assertThat(Extensions.none().isEmpty()).isTrue();
    }

    @Test
    void aFieldErrorNamesTheExtensionClassAndTheField() {
        assertThat(Extensions.fieldName(TestCafe24Product.class, "supplyPrice")).isEqualTo("TestCafe24Product.supplyPrice");
    }
}
