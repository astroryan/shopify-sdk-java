package io.github.astroryan.commerce.contract;

import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.CapabilitySupport;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.model.AdjustInventory;
import io.github.astroryan.commerce.model.CancelOrder;
import io.github.astroryan.commerce.model.CreateCustomer;
import io.github.astroryan.commerce.model.CreateFulfillment;
import io.github.astroryan.commerce.model.CreateProduct;
import io.github.astroryan.commerce.model.CreateVariant;
import io.github.astroryan.commerce.model.CustomerQuery;
import io.github.astroryan.commerce.model.OrderQuery;
import io.github.astroryan.commerce.model.ProductQuery;
import io.github.astroryan.commerce.model.SetInventory;
import io.github.astroryan.commerce.model.UpdateCustomer;
import io.github.astroryan.commerce.model.UpdateProduct;
import io.github.astroryan.commerce.model.UpdateTracking;
import io.github.astroryan.commerce.model.UpdateVariant;
import io.github.astroryan.commerce.model.WebhookTopic;
import org.junit.jupiter.api.Test;
import org.reactivestreams.Publisher;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The capability table of the adapter is complete and true: every unsupported operation refuses the
 * call before anything is sent, whatever its arguments are. No scenario here sends a request.
 */
public abstract class CapabilityContract extends AbstractContract {

    @Test
    void everyCapabilityIsDescribed() {
        CommerceClient client = backend().client("capability-table");

        for (Capability capability : Capability.values()) {
            CapabilitySupport support = client.capabilities().describe(capability);
            assertThat(support).as("%s", capability).isNotNull();
            assertThat(client.capabilities().supports(capability)).as("%s", capability).isEqualTo(support.supported());
            if (!support.supported()) {
                assertThat(support.note()).as("what to use instead of %s", capability).isNotBlank();
                assertThat(support.requiredExtension()).as("%s", capability).isEmpty();
            }
            if (support.requiredExtension().isPresent()) {
                assertThat(support.note()).as("the required field of %s", capability).isNotBlank();
            }
        }
        assertThat(backend().requestCount()).isZero();
    }

    @Test
    void everyUnsupportedOperationIsRefusedBeforeAnyRequest() {
        CommerceClient client = backend().client("capability-unsupported");

        for (Capability capability : Capability.values()) {
            refused(client, capability, () -> call(client, capability));
        }
        assertThat(backend().requestCount()).isZero();
    }

    private static Publisher<?> call(CommerceClient client, Capability capability) {
        String id = "0";
        return switch (capability) {
            case PRODUCT_GET -> client.products().get(id);
            case PRODUCT_LIST -> client.products().list(ProductQuery.builder().build());
            case PRODUCT_CREATE -> client.products().create(CreateProduct.builder().build());
            case PRODUCT_UPDATE -> client.products().update(id, UpdateProduct.builder().build());
            case PRODUCT_DELETE -> client.products().delete(id);
            case VARIANT_LIST -> client.variants().list(id);
            case VARIANT_GET -> client.variants().get(id, id);
            case VARIANT_CREATE -> client.variants().create(id, CreateVariant.builder().build());
            case VARIANT_UPDATE -> client.variants().update(id, id, UpdateVariant.builder().build());
            case VARIANT_DELETE -> client.variants().delete(id, id);
            case INVENTORY_GET -> client.inventory().get(id, id);
            case INVENTORY_SET -> client.inventory().set(id, id, SetInventory.builder().build());
            case INVENTORY_ADJUST -> client.inventory().adjust(id, id, AdjustInventory.builder().build());
            case LOCATION_LIST -> client.inventory().locations();
            case ORDER_GET -> client.orders().get(id);
            case ORDER_LIST -> client.orders().list(OrderQuery.builder().build());
            case ORDER_CANCEL -> client.orders().cancel(id, CancelOrder.builder().build());
            case FULFILLMENT_LIST -> client.fulfillments().list(id);
            case FULFILLMENT_CREATE -> client.fulfillments().create(id, CreateFulfillment.builder().build());
            case FULFILLMENT_UPDATE_TRACKING ->
                    client.fulfillments().updateTracking(id, id, UpdateTracking.builder().build());
            case CUSTOMER_GET -> client.customers().get(id);
            case CUSTOMER_LIST -> client.customers().list(CustomerQuery.builder().build());
            case CUSTOMER_CREATE -> client.customers().create(CreateCustomer.builder().build());
            case CUSTOMER_UPDATE -> client.customers().update(id, UpdateCustomer.builder().build());
            case CUSTOMER_DELETE -> client.customers().delete(id);
            case WEBHOOK_LIST -> client.webhooks().list();
            case WEBHOOK_SUBSCRIBE ->
                    client.webhooks().subscribe(WebhookTopic.ORDER_CREATED, URI.create("https://sdk-contract.example/"));
            case WEBHOOK_UNSUBSCRIBE -> client.webhooks().unsubscribe(id);
            case STORE_GET -> client.storeInfo().get();
        };
    }
}
