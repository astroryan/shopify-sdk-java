package io.github.astroryan.commerce.shoplineglobal.contract;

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

/**
 * The contract kit of the core on the SHOPLINE global adapter, in mock mode: one class per contract class,
 * each on its own backend. The twelfth contract class, {@code WebhookReceiveContract}, needs no backend and
 * is {@code ShoplineGlobalWebhookVerifierTest}.
 */
final class ShoplineGlobalContractTest {

    private ShoplineGlobalContractTest() {
    }

    static class Products extends ProductContract {
        private final ContractBackend backend = new ShoplineGlobalMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    static class Variants extends VariantContract {
        private final ContractBackend backend = new ShoplineGlobalMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    static class Inventory extends InventoryContract {
        private final ContractBackend backend = new ShoplineGlobalMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    static class Orders extends OrderContract {
        private final ContractBackend backend = new ShoplineGlobalMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    static class Fulfillments extends FulfillmentContract {
        private final ContractBackend backend = new ShoplineGlobalMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    static class Customers extends CustomerContract {
        private final ContractBackend backend = new ShoplineGlobalMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    static class WebhookSubscriptions extends WebhookSubscriptionContract {
        private final ContractBackend backend = new ShoplineGlobalMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    static class Store extends StoreContract {
        private final ContractBackend backend = new ShoplineGlobalMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    static class Paging extends PagingContract {
        private final ContractBackend backend = new ShoplineGlobalMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    static class Errors extends ErrorContract {
        private final ContractBackend backend = new ShoplineGlobalMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    static class CapabilityTable extends CapabilityContract {
        private final ContractBackend backend = new ShoplineGlobalMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }
}
