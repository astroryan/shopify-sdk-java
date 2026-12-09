package io.github.astroryan.commerce.shopify.admin;

import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminMutations;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminQueries;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The cost estimate by Shopify's published rules: scalar 0, object 1, connection by its size, mutation 10. */
class ShopifyQueryCostTest {

    @Test
    void scalarsAreFreeAndAnObjectCostsOne() {
        assertThat(ShopifyQueryCost.estimate(AdminQueries.shop(), null)).isEqualTo(1);
        assertThat(ShopifyQueryCost.estimate(AdminQueries.product("1").select(p -> p.id().title().seo(s -> s.title())), null)).isEqualTo(2);
        // a list of scalars has no selection
        assertThat(ShopifyQueryCost.estimate(AdminQueries.articleTags(10), null)).isZero();
    }

    @Test
    void aConnectionCostsTwoPlusItsNodes() {
        assertThat(ShopifyQueryCost.estimate(AdminQueries.products().first(50), null)).isEqualTo(2 + 50);
        assertThat(ShopifyQueryCost.estimate(AdminQueries.products(), 250)).isEqualTo(2 + 250);
        assertThat(ShopifyQueryCost.estimate(AdminQueries.products().first(10)
            .select(p -> p.id().variants(5, v -> v.id().product(x -> x.id()))), null)).isEqualTo(2 + 10 * (1 + 2 + 5 * (1 + 1)));
        assertThat(ShopifyQueryCost.estimate(AdminQueries.product("1").select(p -> p.variants(100, v -> v.sku())), null)).isEqualTo(1 + 2 + 100);
    }

    @Test
    void anInterfaceOrUnionCostsItsLargestFragment() {
        assertThat(ShopifyQueryCost.estimate(AdminQueries.node("1").select(node -> node.id()
            .onProduct(p -> p.seo(s -> s.title()))
            .onOrder(o -> o.customer(c -> c.id()).shippingAddress(a -> a.city()))), null)).isEqualTo(1 + 2);
    }

    @Test
    void aMutationCostsTenPlusWhatItSelects() {
        // the payload, its user errors, and the product
        assertThat(ShopifyQueryCost.estimate(AdminMutations.productCreate().select(r -> r.product(p -> p.id())), null)).isEqualTo(10 + 1 + 1 + 1);
    }

    @Test
    void aConnectionWithoutAPageSizeHasNoCost() {
        assertThatThrownBy(() -> ShopifyQueryCost.estimate(AdminQueries.orders(), null))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("orders is a connection");
    }
}
