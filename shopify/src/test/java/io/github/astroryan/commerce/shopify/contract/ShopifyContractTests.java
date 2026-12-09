package io.github.astroryan.commerce.shopify.contract;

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
import io.github.astroryan.commerce.contract.WebhookSubscriptionContract;
import io.github.astroryan.commerce.shopify.ShopifyMockBackend;
import org.junit.jupiter.api.Nested;

/**
 * Every class of the contract kit on the Shopify adapter, in mock mode. No scenario is changed or
 * skipped here; {@code WebhookReceiveContract}, the twelfth class, needs no backend and runs as
 * {@code ShopifyWebhookReceiveContractTest}.
 */
class ShopifyContractTests {

    @Nested
    class Products extends ProductContract {
        private final ContractBackend backend = new ShopifyMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Variants extends VariantContract {
        private final ContractBackend backend = new ShopifyMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Inventory extends InventoryContract {
        private final ContractBackend backend = new ShopifyMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Orders extends OrderContract {
        private final ContractBackend backend = new ShopifyMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Fulfillments extends FulfillmentContract {
        private final ContractBackend backend = new ShopifyMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Customers extends CustomerContract {
        private final ContractBackend backend = new ShopifyMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Webhooks extends WebhookSubscriptionContract {
        private final ContractBackend backend = new ShopifyMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Store extends StoreContract {
        private final ContractBackend backend = new ShopifyMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Paging extends PagingContract {
        private final ContractBackend backend = new ShopifyMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Errors extends ErrorContract {
        private final ContractBackend backend = new ShopifyMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Capabilities extends CapabilityContract {
        private final ContractBackend backend = new ShopifyMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }
}
