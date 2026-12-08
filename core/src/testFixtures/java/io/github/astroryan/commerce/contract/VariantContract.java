package io.github.astroryan.commerce.contract;

import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.contract.ContractBackend.Seed;
import io.github.astroryan.commerce.model.CreateProduct;
import io.github.astroryan.commerce.model.CreateVariant;
import io.github.astroryan.commerce.model.Product;
import io.github.astroryan.commerce.model.UpdateVariant;
import io.github.astroryan.commerce.model.Variant;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public abstract class VariantContract extends AbstractContract {

    @Test
    void listThenGet() {
        String scenario = "variant-list-get";
        CommerceClient client = backend().client(scenario);
        String productId = backend().seedId(Seed.PRODUCT);
        if (refused(client, Capability.VARIANT_LIST, () -> client.variants().list(productId))) {
            return;
        }

        List<Variant> variants = awaitAll(client.variants().list(productId));
        assertThat(variants).isNotEmpty();
        assertThat(variants).allSatisfy(variant -> {
            assertThat(variant.id()).isNotBlank();
            assertThat(variant.productId()).isEqualTo(productId);
            assertThat(variant.store()).isEqualTo(client.store());
            assertOwnPlatformOnly(client, variant.extensions());
        });

        String variantId = variants.get(0).id();
        if (!refused(client, Capability.VARIANT_GET, () -> client.variants().get(productId, variantId))) {
            Variant read = await(client.variants().get(productId, variantId));
            assertThat(read).isNotNull();
            assertThat(read.id()).isEqualTo(variantId);
            assertThat(read.productId()).isEqualTo(productId);
        }
        backend().verifyRecordedRequests(scenario);
    }

    @Test
    void createThenDelete() {
        String scenario = "variant-create-delete";
        CommerceClient client = backend().client(scenario);
        assumeWritesAllowed();
        CreateVariant request = backend().sample(CreateVariant.class);
        String seedProductId = backend().seedId(Seed.PRODUCT);
        if (refused(client, Capability.VARIANT_CREATE, () -> client.variants().create(seedProductId, request))) {
            return;
        }
        Product product = await(client.products().create(backend().sample(CreateProduct.class)));

        Variant created = await(client.variants().create(product.id(), request));
        assertThat(created.id()).isNotBlank();
        assertThat(created.productId()).isEqualTo(product.id());
        assertThat(created.sku()).isEqualTo(request.sku());
        assertThat(awaitAll(client.variants().list(product.id()))).extracting(Variant::id).contains(created.id());

        if (!refused(client, Capability.VARIANT_DELETE, () -> client.variants().delete(product.id(), created.id()))) {
            await(client.variants().delete(product.id(), created.id()));
            assertThat(await(client.variants().get(product.id(), created.id()))).as("get after delete").isNull();
        }
        await(client.products().delete(product.id()));
        backend().verifyRecordedRequests(scenario);
    }

    @Test
    void updateChangesOnlyTheFieldsThatAreSet() {
        String scenario = "variant-update";
        CommerceClient client = backend().client(scenario);
        assumeWritesAllowed();
        UpdateVariant change = UpdateVariant.builder().sku("sdk-contract-sku-updated").build();
        String seedProductId = backend().seedId(Seed.PRODUCT);
        if (refused(client, Capability.VARIANT_UPDATE, () -> client.variants().update(seedProductId, "0", change))) {
            return;
        }
        Product product = await(client.products().create(backend().sample(CreateProduct.class)));
        Variant variant = product.variants().get(0);

        Variant updated = await(client.variants().update(product.id(), variant.id(), change));
        assertThat(updated.id()).isEqualTo(variant.id());
        assertThat(updated.sku()).isEqualTo(change.sku());

        Variant read = await(client.variants().get(product.id(), variant.id()));
        assertThat(read.sku()).isEqualTo(change.sku());
        assertThat(read.price().amount()).isEqualByComparingTo(variant.price().amount());

        await(client.products().delete(product.id()));
        backend().verifyRecordedRequests(scenario);
    }
}
