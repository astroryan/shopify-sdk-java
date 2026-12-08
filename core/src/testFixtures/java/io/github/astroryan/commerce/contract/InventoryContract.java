package io.github.astroryan.commerce.contract;

import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.contract.ContractBackend.Seed;
import io.github.astroryan.commerce.model.AdjustInventory;
import io.github.astroryan.commerce.model.CreateProduct;
import io.github.astroryan.commerce.model.InventoryLevel;
import io.github.astroryan.commerce.model.Location;
import io.github.astroryan.commerce.model.Product;
import io.github.astroryan.commerce.model.SetInventory;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;

public abstract class InventoryContract extends AbstractContract {

    @Test
    void getReturnsTheLevelsOfAVariant() {
        String scenario = "inventory-get";
        CommerceClient client = backend().client(scenario);
        String productId = backend().seedId(Seed.PRODUCT);
        if (refused(client, Capability.INVENTORY_GET, () -> client.inventory().get(productId, "0"))) {
            return;
        }
        String variantId = awaitAll(client.variants().list(productId)).get(0).id();

        List<InventoryLevel> levels = awaitAll(client.inventory().get(productId, variantId));
        assertThat(levels).isNotEmpty();
        assertThat(levels).allSatisfy(level -> {
            assertThat(level.productId()).isEqualTo(productId);
            assertThat(level.variantId()).isEqualTo(variantId);
            assertOwnPlatformOnly(client, level.extensions());
        });
        backend().verifyRecordedRequests(scenario);
    }

    @Test
    void setReplacesTheQuantity() {
        String scenario = "inventory-set";
        CommerceClient client = backend().client(scenario);
        assumeWritesAllowed();
        String seedProductId = backend().seedId(Seed.PRODUCT);
        if (refused(client, Capability.INVENTORY_SET,
                () -> client.inventory().set(seedProductId, "0", SetInventory.builder().quantity(7).build()))) {
            return;
        }
        Product product = await(client.products().create(backend().sample(CreateProduct.class)));
        String variantId = product.variants().get(0).id();
        String locationId = awaitAll(client.inventory().get(product.id(), variantId)).get(0).locationId();

        InventoryLevel set = await(client.inventory().set(product.id(), variantId,
                SetInventory.builder().locationId(locationId).quantity(7).build()));
        assertThat(set.available()).isEqualTo(7);
        assertThat(set.locationId()).isEqualTo(locationId);
        assertThat(availableAt(client, product.id(), variantId, locationId)).isEqualTo(7);

        await(client.products().delete(product.id()));
        backend().verifyRecordedRequests(scenario);
    }

    @Test
    void adjustAddsTheDifference() {
        String scenario = "inventory-adjust";
        CommerceClient client = backend().client(scenario);
        assumeWritesAllowed();
        String seedProductId = backend().seedId(Seed.PRODUCT);
        if (refused(client, Capability.INVENTORY_ADJUST,
                () -> client.inventory().adjust(seedProductId, "0", AdjustInventory.builder().delta(1).build()))) {
            return;
        }
        Product product = await(client.products().create(backend().sample(CreateProduct.class)));
        String variantId = product.variants().get(0).id();
        String locationId = awaitAll(client.inventory().get(product.id(), variantId)).get(0).locationId();
        await(client.inventory().set(product.id(), variantId,
                SetInventory.builder().locationId(locationId).quantity(5).build()));

        InventoryLevel raised = await(client.inventory().adjust(product.id(), variantId,
                AdjustInventory.builder().locationId(locationId).delta(3).build()));
        assertThat(raised.available()).isEqualTo(8);
        InventoryLevel lowered = await(client.inventory().adjust(product.id(), variantId,
                AdjustInventory.builder().locationId(locationId).delta(-2).build()));
        assertThat(lowered.available()).isEqualTo(6);
        assertThat(availableAt(client, product.id(), variantId, locationId)).isEqualTo(6);

        await(client.products().delete(product.id()));
        backend().verifyRecordedRequests(scenario);
    }

    @Test
    void locationsAreListed() {
        String scenario = "inventory-locations";
        CommerceClient client = backend().client(scenario);
        if (refused(client, Capability.LOCATION_LIST, () -> client.inventory().locations())) {
            return;
        }

        List<Location> locations = awaitAll(client.inventory().locations());
        assertThat(locations).isNotEmpty();
        assertThat(locations).allSatisfy(location -> {
            assertThat(location.id()).isNotBlank();
            assertThat(location.name()).isNotBlank();
        });
        backend().verifyRecordedRequests(scenario);
    }

    private static Integer availableAt(CommerceClient client, String productId, String variantId, String locationId) {
        return awaitAll(client.inventory().get(productId, variantId)).stream()
                .filter(level -> Objects.equals(level.locationId(), locationId))
                .findFirst().orElseThrow().available();
    }
}
