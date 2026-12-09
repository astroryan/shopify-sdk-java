package io.github.astroryan.commerce.cafe24.contract;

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
import org.junit.jupiter.api.Nested;

/**
 * Every contract class of the kit that takes a backend, on the Cafe24 adapter in mock mode. The
 * twelfth, {@code WebhookReceiveContract}, needs no backend: {@code Cafe24WebhookReceiveContractTest}.
 */
class Cafe24ContractTests {

    @Nested
    class Products extends ProductContract {
        private final ContractBackend backend = new Cafe24MockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Variants extends VariantContract {
        private final ContractBackend backend = new Cafe24MockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Inventory extends InventoryContract {
        private final ContractBackend backend = new Cafe24MockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Orders extends OrderContract {
        private final ContractBackend backend = new Cafe24MockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Fulfillments extends FulfillmentContract {
        private final ContractBackend backend = new Cafe24MockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Customers extends CustomerContract {
        private final ContractBackend backend = new Cafe24MockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class WebhookSubscriptions extends WebhookSubscriptionContract {
        private final ContractBackend backend = new Cafe24MockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Store extends StoreContract {
        private final ContractBackend backend = new Cafe24MockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Paging extends PagingContract {
        private final ContractBackend backend = new Cafe24MockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Errors extends ErrorContract {
        private final ContractBackend backend = new Cafe24MockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class CapabilityTable extends CapabilityContract {
        private final ContractBackend backend = new Cafe24MockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }
}
