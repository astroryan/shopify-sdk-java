package io.github.astroryan.commerce.api;

import io.github.astroryan.commerce.extension.OpaqueExtension;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CapabilitiesTest {

    @Test
    void aTableAnswersForEveryKindOfSupport() {
        Capabilities capabilities = Capabilities.builder().supported(Capability.values())
                .limited(Capability.ORDER_CANCEL, "no refund at the payment gateway")
                .requires(Capability.PRODUCT_CREATE, OpaqueExtension.class, "supplyPrice is required")
                .unsupported(Capability.LOCATION_LIST, "the platform has no locations")
                .build();

        assertThat(capabilities.supports(Capability.PRODUCT_GET)).isTrue();
        assertThat(capabilities.describe(Capability.PRODUCT_GET).note()).isNull();
        assertThat(capabilities.describe(Capability.PRODUCT_GET).requiredExtension()).isEmpty();

        assertThat(capabilities.supports(Capability.ORDER_CANCEL)).isTrue();
        assertThat(capabilities.describe(Capability.ORDER_CANCEL).note()).isEqualTo("no refund at the payment gateway");

        assertThat(capabilities.supports(Capability.PRODUCT_CREATE)).isTrue();
        assertThat(capabilities.describe(Capability.PRODUCT_CREATE).requiredExtension()).contains(OpaqueExtension.class);

        assertThat(capabilities.supports(Capability.LOCATION_LIST)).isFalse();
        assertThat(capabilities.describe(Capability.LOCATION_LIST).supported()).isFalse();
        assertThat(capabilities.describe(Capability.LOCATION_LIST)).hasToString("unsupported: the platform has no locations");
    }

    @Test
    void aTableWithoutARowForEveryCapabilityCannotBeBuilt() {
        Capabilities.Builder builder = Capabilities.builder().supported(Capability.PRODUCT_GET, Capability.PRODUCT_LIST);

        assertThatThrownBy(builder::build).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("STORE_GET")
                .hasMessageNotContaining("PRODUCT_GET");
    }

    @Test
    void theTableIsFixedOnceBuilt() {
        Capabilities.Builder builder = Capabilities.builder().supported(Capability.values());
        Capabilities capabilities = builder.build();

        builder.unsupported(Capability.STORE_GET, "changed after build");

        assertThat(capabilities.supports(Capability.STORE_GET)).isTrue();
    }
}
