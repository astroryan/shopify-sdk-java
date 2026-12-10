package io.github.astroryan.commerce.contract;

import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.model.StoreInfo;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public abstract class StoreContract extends AbstractContract {

    @Test
    void getReturnsTheFactsOfTheStore() {
        String scenario = "store-get";
        CommerceClient client = backend().client(scenario);
        if (refused(client, Capability.STORE_GET, () -> client.storeInfo().get())) {
            return;
        }

        StoreInfo info = await(client.storeInfo().get());
        assertThat(info.name()).isNotBlank();
        assertThat(info.domain()).isNotBlank();
        assertThat(info.currency()).matches("[A-Z]{3}");
        // No assertion on timeZone: it is null on a platform that has none, and never a guess
        assertThat(info.defaultLocale()).isNotBlank();
        backend().verifyRecordedRequests(scenario);
    }

    @Test
    void theClientNamesItsStoreAndRefusesAnUnknownNativeType() {
        CommerceClient client = backend().client("store-client");

        assertThat(client.store().platform()).isNotNull();
        assertThat(client.store().storeId()).isNotBlank();
        assertThat(client.capabilities()).isNotNull();
        assertThatThrownBy(() -> client.unwrap(NotANativeClient.class)).isInstanceOf(IllegalArgumentException.class);
        assertThat(backend().requestCount()).isZero();
    }

    private static final class NotANativeClient {
    }
}
