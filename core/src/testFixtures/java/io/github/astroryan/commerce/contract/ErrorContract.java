package io.github.astroryan.commerce.contract;

import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.contract.ContractBackend.Seed;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.model.UpdateProduct;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** {@code get} of a missing resource is empty; every other operation on it fails with NOT_FOUND. */
public abstract class ErrorContract extends AbstractContract {

    @Test
    void getOfAMissingProductIsEmpty() {
        String scenario = "error-get-missing-product";
        CommerceClient client = backend().client(scenario);
        String missing = backend().missingId(Seed.PRODUCT);
        if (refused(client, Capability.PRODUCT_GET, () -> client.products().get(missing))) {
            return;
        }

        assertThat(await(client.products().get(missing))).isNull();
        backend().verifyRecordedRequests(scenario);
    }

    /** The product exists and the variant does not: empty too, not a failure and not another product's variant. */
    @Test
    void getOfAMissingVariantOfAnExistingProductIsEmpty() {
        String scenario = "error-get-missing-variant";
        CommerceClient client = backend().client(scenario);
        String productId = backend().seedId(Seed.PRODUCT);
        String missing = backend().missingId(Seed.VARIANT);
        if (refused(client, Capability.VARIANT_GET, () -> client.variants().get(productId, missing))) {
            return;
        }

        assertThat(await(client.variants().get(productId, missing))).isNull();
        backend().verifyRecordedRequests(scenario);
    }

    @Test
    void getOfAMissingOrderIsEmpty() {
        String scenario = "error-get-missing-order";
        CommerceClient client = backend().client(scenario);
        String missing = backend().missingId(Seed.ORDER);
        if (refused(client, Capability.ORDER_GET, () -> client.orders().get(missing))) {
            return;
        }

        assertThat(await(client.orders().get(missing))).isNull();
        backend().verifyRecordedRequests(scenario);
    }

    @Test
    void getOfAMissingCustomerIsEmpty() {
        String scenario = "error-get-missing-customer";
        CommerceClient client = backend().client(scenario);
        String missing = backend().missingId(Seed.CUSTOMER);
        if (refused(client, Capability.CUSTOMER_GET, () -> client.customers().get(missing))) {
            return;
        }

        assertThat(await(client.customers().get(missing))).isNull();
        backend().verifyRecordedRequests(scenario);
    }

    @Test
    void updateOfAMissingProductFailsWithNotFound() {
        String scenario = "error-update-missing-product";
        CommerceClient client = backend().client(scenario);
        assumeWritesAllowed();
        String missing = backend().missingId(Seed.PRODUCT);
        UpdateProduct change = UpdateProduct.builder().title("sdk-contract-missing").build();
        if (refused(client, Capability.PRODUCT_UPDATE, () -> client.products().update(missing, change))) {
            return;
        }

        assertNotFound(failureOf(client.products().update(missing, change)));
        backend().verifyRecordedRequests(scenario);
    }

    @Test
    void deleteOfAMissingProductFailsWithNotFound() {
        String scenario = "error-delete-missing-product";
        CommerceClient client = backend().client(scenario);
        assumeWritesAllowed();
        String missing = backend().missingId(Seed.PRODUCT);
        if (refused(client, Capability.PRODUCT_DELETE, () -> client.products().delete(missing))) {
            return;
        }

        assertNotFound(failureOf(client.products().delete(missing)));
        backend().verifyRecordedRequests(scenario);
    }

    private static void assertNotFound(Throwable failure) {
        assertThat(failure).isInstanceOf(CommerceException.class);
        assertThat(((CommerceException) failure).kind()).isEqualTo(ErrorKind.NOT_FOUND);
    }
}
