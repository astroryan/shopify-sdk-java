package io.github.astroryan.commerce.shoplineasia.contract;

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
 * Every contract class of the kit against the SHOPLINE Asia adapter, in mock mode. The twelfth,
 * {@code WebhookReceiveContract}, needs no backend and is
 * {@code webhook.ShoplineAsiaWebhookReceiveContractTest}.
 */
class ShoplineAsiaContractTests {

    @Nested
    class Products extends ProductContract {
        private final ContractBackend backend = new ShoplineAsiaMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Variants extends VariantContract {
        private final ContractBackend backend = new ShoplineAsiaMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Inventory extends InventoryContract {
        private final ContractBackend backend = new ShoplineAsiaMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Orders extends OrderContract {
        private final ContractBackend backend = new ShoplineAsiaMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Fulfillments extends FulfillmentContract {
        private final ContractBackend backend = new ShoplineAsiaMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Customers extends CustomerContract {
        private final ContractBackend backend = new ShoplineAsiaMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class WebhookSubscriptions extends WebhookSubscriptionContract {
        private final ContractBackend backend = new ShoplineAsiaMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Store extends StoreContract {
        private final ContractBackend backend = new ShoplineAsiaMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Paging extends PagingContract {
        private final ContractBackend backend = new ShoplineAsiaMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Errors extends ErrorContract {
        private final ContractBackend backend = new ShoplineAsiaMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class CapabilityTable extends CapabilityContract {
        private final ContractBackend backend = new ShoplineAsiaMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }
}
