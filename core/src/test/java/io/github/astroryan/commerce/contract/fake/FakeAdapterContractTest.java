package io.github.astroryan.commerce.contract.fake;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.contract.CapabilityContract;
import io.github.astroryan.commerce.contract.ContractBackend;
import io.github.astroryan.commerce.contract.CustomerContract;
import io.github.astroryan.commerce.contract.ErrorContract;
import io.github.astroryan.commerce.contract.FulfillmentContract;
import io.github.astroryan.commerce.contract.InventoryContract;
import io.github.astroryan.commerce.contract.OrderContract;
import io.github.astroryan.commerce.contract.PagingContract;
import io.github.astroryan.commerce.contract.ProductContract;
import io.github.astroryan.commerce.contract.StoreContract;
import io.github.astroryan.commerce.contract.VariantContract;
import io.github.astroryan.commerce.contract.WebhookReceiveContract;
import io.github.astroryan.commerce.contract.WebhookSubscriptionContract;
import io.github.astroryan.commerce.contract.fake.FakeCommerceClient.Profile;
import io.github.astroryan.commerce.webhook.WebhookRequest;
import io.github.astroryan.commerce.webhook.WebhookVerifier;
import org.junit.jupiter.api.Nested;

/**
 * Runs every contract class against the fake adapter, once with a platform that supports everything
 * and once with a restricted one, so that both the scenarios and their refusal paths are proven to
 * run. A platform module does the same with one subclass per contract class.
 */
class FakeAdapterContractTest {

    @Nested
    class FullPlatform extends AllContracts {
        FullPlatform() {
            super(new FakeBackend(Platform.SHOPLINE_GLOBAL, Profile.FULL));
        }
    }

    @Nested
    class RestrictedPlatform extends AllContracts {
        RestrictedPlatform() {
            super(new FakeBackend(Platform.CAFE24, Profile.RESTRICTED));
        }
    }

    @Nested
    class WebhookReceive extends WebhookReceiveContract {

        private static final String KEY = "fake-webhook-key";

        @Override
        protected WebhookVerifier verifier() {
            return new FakeWebhookVerifier(Platform.CAFE24, KEY);
        }

        @Override
        protected StoreRef store() {
            return StoreRef.of(Platform.CAFE24, "fake-store");
        }

        @Override
        protected io.github.astroryan.commerce.webhook.WebhookAssurance assurance() {
            return io.github.astroryan.commerce.webhook.WebhookAssurance.SHARED_KEY;
        }

        @Override
        protected WebhookRequest orderCreatedDelivery() {
            return FakeWebhookVerifier.delivery(KEY, "fake-store", "orders/create", "delivery-1", "{\"id\":\"order-1\"}");
        }

        @Override
        protected WebhookRequest unmappedTopicDelivery() {
            return FakeWebhookVerifier.delivery(KEY, "fake-store", "themes/publish", "delivery-2", "{}");
        }

        @Override
        protected WebhookRequest forgedDelivery() {
            return FakeWebhookVerifier.delivery("another-key", "fake-store", "orders/create", "delivery-3", "{}");
        }
    }

    abstract static class AllContracts {

        private final ContractBackend backend;

        AllContracts(ContractBackend backend) {
            this.backend = backend;
        }

        @Nested
        class Products extends ProductContract {
            @Override
            protected ContractBackend backend() {
                return backend;
            }
        }

        @Nested
        class Variants extends VariantContract {
            @Override
            protected ContractBackend backend() {
                return backend;
            }
        }

        @Nested
        class Inventory extends InventoryContract {
            @Override
            protected ContractBackend backend() {
                return backend;
            }
        }

        @Nested
        class Orders extends OrderContract {
            @Override
            protected ContractBackend backend() {
                return backend;
            }
        }

        @Nested
        class Fulfillments extends FulfillmentContract {
            @Override
            protected ContractBackend backend() {
                return backend;
            }
        }

        @Nested
        class Customers extends CustomerContract {
            @Override
            protected ContractBackend backend() {
                return backend;
            }
        }

        @Nested
        class WebhookSubscriptions extends WebhookSubscriptionContract {
            @Override
            protected ContractBackend backend() {
                return backend;
            }
        }

        @Nested
        class Store extends StoreContract {
            @Override
            protected ContractBackend backend() {
                return backend;
            }
        }

        @Nested
        class Paging extends PagingContract {
            @Override
            protected ContractBackend backend() {
                return backend;
            }
        }

        @Nested
        class Errors extends ErrorContract {
            @Override
            protected ContractBackend backend() {
                return backend;
            }
        }

        @Nested
        class CapabilityTable extends CapabilityContract {
            @Override
            protected ContractBackend backend() {
                return backend;
            }
        }
    }
}
