package io.github.astroryan.commerce.contract;

import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.CapabilitySupport;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.contract.ContractBackend.Seed;
import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.model.CreateFulfillment;
import io.github.astroryan.commerce.model.Fulfillment;
import io.github.astroryan.commerce.model.UpdateTracking;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public abstract class FulfillmentContract extends AbstractContract {

    @Test
    void listReturnsTheFulfillmentsOfAnOrder() {
        String scenario = "fulfillment-list";
        CommerceClient client = backend().client(scenario);
        String orderId = backend().seedId(Seed.ORDER);
        if (refused(client, Capability.FULFILLMENT_LIST, () -> client.fulfillments().list(orderId))) {
            return;
        }

        assertThat(awaitAll(client.fulfillments().list(orderId))).allSatisfy(fulfillment -> {
            assertThat(fulfillment.id()).isNotBlank();
            assertThat(fulfillment.orderId()).isEqualTo(orderId);
            assertThat(fulfillment.store()).isEqualTo(client.store());
            assertOwnPlatformOnly(client, fulfillment.extensions());
        });
        backend().verifyRecordedRequests(scenario);
    }

    @Test
    void createThenUpdateTracking() {
        String scenario = "fulfillment-create-update-tracking";
        CommerceClient client = backend().client(scenario);
        assumeWritesAllowed();
        String orderId = backend().seedId(Seed.UNSHIPPED_ORDER);
        CreateFulfillment request = backend().sample(CreateFulfillment.class);
        // The caller does not ask for a message to the customer: the fixtures hold the "no" the adapter sends
        assertThat(request.notifyCustomer()).as("the sample asks for no message to the customer").isNull();
        if (refused(client, Capability.FULFILLMENT_CREATE, () -> client.fulfillments().create(orderId, request))) {
            return;
        }

        Fulfillment created = await(client.fulfillments().create(orderId, request));
        assertThat(created.id()).isNotBlank();
        assertThat(created.orderId()).isEqualTo(orderId);
        assertThat(created.trackingNumber()).isEqualTo(request.trackingNumber());
        if (!refused(client, Capability.FULFILLMENT_LIST, () -> client.fulfillments().list(orderId))) {
            assertThat(awaitAll(client.fulfillments().list(orderId))).extracting(Fulfillment::id).contains(created.id());
        }

        UpdateTracking change = backend().sample(UpdateTracking.class);
        assertThat(change.notifyCustomer()).as("the sample asks for no message to the customer").isNull();
        if (!refused(client, Capability.FULFILLMENT_UPDATE_TRACKING,
                () -> client.fulfillments().updateTracking(orderId, created.id(), change))) {
            Fulfillment updated = await(client.fulfillments().updateTracking(orderId, created.id(), change));
            assertThat(updated.id()).isEqualTo(created.id());
            assertThat(updated.trackingNumber()).isEqualTo(change.trackingNumber());
        }
        backend().verifyRecordedRequests(scenario);
    }

    @Test
    void aMissingRequiredExtensionFailsBeforeAnyRequest() {
        CommerceClient client = backend().client("fulfillment-create-missing-extension");
        CapabilitySupport support = client.capabilities().describe(Capability.FULFILLMENT_CREATE);
        Assumptions.assumeTrue(support.requiredExtension().isPresent(), "fulfillment creation requires no extension here");
        CreateFulfillment sample = backend().sample(CreateFulfillment.class);
        CreateFulfillment request = new CreateFulfillment(sample.lines(), sample.trackingNumber(),
                sample.trackingCompany(), sample.trackingUrl(), sample.notifyCustomer(), Extensions.none(), sample.scope());

        assertMissingExtensionRefused(support.requiredExtension().get(),
                () -> client.fulfillments().create(backend().seedId(Seed.UNSHIPPED_ORDER), request));
    }
}
