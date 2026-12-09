package io.github.astroryan.commerce.contract;

import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.contract.ContractBackend.RefusedValue;
import io.github.astroryan.commerce.contract.ContractBackend.Seed;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.FieldError;
import io.github.astroryan.commerce.error.ValidationException;
import io.github.astroryan.commerce.model.UpdateProduct;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code get} of a missing resource is empty; every other operation on it, and a read below it, fails
 * with NOT_FOUND. A value the platform cannot take is a validation error, not "unsupported".
 */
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

    /**
     * The levels of a variant that does not exist are not an empty result, which would read as
     * "stocked nowhere": only {@code get} of one resource completes empty.
     */
    @Test
    void inventoryOfAMissingVariantFailsWithNotFound() {
        String scenario = "error-inventory-missing-variant";
        CommerceClient client = backend().client(scenario);
        String productId = backend().seedId(Seed.PRODUCT);
        String missing = backend().missingId(Seed.VARIANT);
        if (refused(client, Capability.INVENTORY_GET, () -> client.inventory().get(productId, missing))) {
            return;
        }

        assertNotFound(failureOf(client.inventory().get(productId, missing)));
        backend().verifyRecordedRequests(scenario);
    }

    /**
     * "Unsupported" is for a whole operation or a filter. A value of a request that the platform
     * cannot take fails as a validation error that names the field, before anything is sent.
     */
    @Test
    void aValueThePlatformCannotTakeIsAValidationErrorThatNamesTheField() {
        CommerceClient client = backend().client("error-refused-values");
        List<RefusedValue> refused = backend().refusedValues(client);
        assertThat(refused).as("the values this platform refuses").isNotEmpty();

        for (RefusedValue value : refused) {
            Throwable failure = failureOf(value.call().get());
            assertThat(failure).as("the refusal of %s", value.field()).isInstanceOf(ValidationException.class);
            assertThat(((ValidationException) failure).fieldErrors()).extracting(FieldError::field)
                    .as("the field errors of the refusal of %s", value.field()).contains(value.field());
        }
        assertThat(backend().requestCount()).as("requests sent for refused values").isZero();
    }

    private static void assertNotFound(Throwable failure) {
        assertThat(failure).isInstanceOf(CommerceException.class);
        assertThat(((CommerceException) failure).kind()).isEqualTo(ErrorKind.NOT_FOUND);
    }
}
