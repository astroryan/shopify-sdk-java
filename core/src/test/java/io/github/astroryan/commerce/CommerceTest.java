package io.github.astroryan.commerce;

import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.contract.fake.FakeCommerceClient;
import io.github.astroryan.commerce.contract.fake.FakeCommerceClient.Profile;
import io.github.astroryan.commerce.spi.CommerceAdapter;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CommerceTest {

    @Test
    void givesTheClientOfTheStoresPlatform() {
        Commerce commerce = Commerce.of(adapter(Platform.SHOPIFY), adapter(Platform.CAFE24));

        CommerceClient client = commerce.client(StoreRef.of(Platform.CAFE24, "acmemall"));

        assertThat(commerce.platforms()).containsExactlyInAnyOrder(Platform.SHOPIFY, Platform.CAFE24);
        assertThat(client.store()).isEqualTo(StoreRef.of(Platform.CAFE24, "acmemall"));
        assertThat(commerce.client(StoreRef.of(Platform.SHOPIFY, "acme.myshopify.com")).store().platform())
            .isEqualTo(Platform.SHOPIFY);
    }

    @Test
    void refusesTwoAdaptersOfOnePlatform() {
        assertThatThrownBy(() -> Commerce.of(adapter(Platform.CAFE24), adapter(Platform.CAFE24)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("CAFE24");
    }

    @Test
    void refusesAStoreOfAPlatformWithoutAdapterAndNamesTheRegisteredOnes() {
        Commerce commerce = Commerce.of(adapter(Platform.SHOPIFY));

        assertThatThrownBy(() -> commerce.client(StoreRef.of(Platform.SHOPLINE_ASIA, "5f0c1b2a3d4e5f6a7b8c9d0e")))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("SHOPLINE_ASIA")
            .hasMessageContaining("SHOPIFY");
    }

    private static CommerceAdapter adapter(Platform platform) {
        return new CommerceAdapter() {
            @Override
            public Platform platform() {
                return platform;
            }

            @Override
            public CommerceClient client(StoreRef store) {
                return new FakeCommerceClient(store, Profile.FULL, (target, extensionType) -> { });
            }
        };
    }
}
