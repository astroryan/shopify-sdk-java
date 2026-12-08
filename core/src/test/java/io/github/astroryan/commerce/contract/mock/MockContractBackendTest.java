package io.github.astroryan.commerce.contract.mock;

import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.contract.CapabilityContract;
import io.github.astroryan.commerce.contract.ContractBackend;
import io.github.astroryan.commerce.contract.ErrorContract;
import io.github.astroryan.commerce.contract.PagingContract;
import io.github.astroryan.commerce.contract.StoreContract;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.model.ProductQuery;
import io.github.astroryan.commerce.model.UpdateProduct;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The shared mock-server backend, proven twice: contract classes run through it against an adapter
 * that sends real HTTP requests through the core's pipeline, with the fixtures of
 * {@code src/test/resources/contract/}; and the comparison fails for each kind of difference.
 */
class MockContractBackendTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    // --- contract classes on the fixture player, as a platform module writes them ---

    @Nested
    class Store extends StoreContract {
        private final ContractBackend backend = new SampleMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Errors extends ErrorContract {
        private final ContractBackend backend = new SampleMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class Paging extends PagingContract {
        private final ContractBackend backend = new SampleMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    @Nested
    class CapabilityTable extends CapabilityContract {
        private final ContractBackend backend = new SampleMockBackend();

        @Override
        protected ContractBackend backend() {
            return backend;
        }
    }

    // --- the comparison itself ---

    private SampleMockBackend backend = new SampleMockBackend();

    @AfterEach
    void close() {
        backend.close();
    }

    @Test
    void theRequestsOfTheFixturesPassTheComparison() {
        CommerceClient client = backend.client("store-get");

        assertThat(client.storeInfo().get().block(TIMEOUT).name()).isEqualTo("Sample store");

        assertThat(backend.requestCount()).isEqualTo(1);
        assertThatCode(() -> backend.verifyRecordedRequests("store-get")).doesNotThrowAnyException();
    }

    @Test
    void anotherQueryThanTheFixtureFails() {
        CommerceClient client = backend.client("paging-oversized-page");

        client.products().list(ProductQuery.builder().pageSize(2).build()).block(TIMEOUT);

        assertThatThrownBy(() -> backend.verifyRecordedRequests("paging-oversized-page"))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("contract/paging-oversized-page/01-request.json: query");
    }

    @Test
    void anotherBodyThanTheFixtureFails() {
        CommerceClient client = backend.client("error-update-missing-product");

        assertThatThrownBy(() -> client.products().update("missing", UpdateProduct.builder().title("another title").build())
                .block(TIMEOUT)).isInstanceOf(CommerceException.class);

        assertThatThrownBy(() -> backend.verifyRecordedRequests("error-update-missing-product"))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("01-request.json: body");
    }

    @Test
    void anotherPathThanTheFixtureFails() {
        CommerceClient client = backend.client("error-get-missing-product");

        client.products().get("another-id").block(TIMEOUT);

        assertThatThrownBy(() -> backend.verifyRecordedRequests("error-get-missing-product"))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("01-request.json: path");
    }

    @Test
    void anotherValueOfANamedHeaderFails() {
        backend = new SampleMockBackend("another-token");
        CommerceClient client = backend.client("store-get");

        client.storeInfo().get().block(TIMEOUT);

        assertThatThrownBy(() -> backend.verifyRecordedRequests("store-get"))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("01-request.json: header Authorization");
    }

    @Test
    void aRequestBeyondTheFixturesIsAnsweredWithAnErrorAndFails() {
        CommerceClient client = backend.client("store-get");
        client.storeInfo().get().block(TIMEOUT);

        assertThatThrownBy(() -> client.storeInfo().get().block(TIMEOUT))
                .isInstanceOf(CommerceException.class)
                .satisfies(failure -> assertThat(((CommerceException) failure).rawBody()).contains("this is request 2"));

        assertThatThrownBy(() -> backend.verifyRecordedRequests("store-get"))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("expects 1");
    }

    @Test
    void aRequestThatWasNotSentFails() {
        backend.client("store-get");

        assertThatThrownBy(() -> backend.verifyRecordedRequests("store-get")).isInstanceOf(AssertionError.class);
    }

    @Test
    void theComparisonIsOfTheScenarioThatWasStarted() {
        backend.client("store-client");

        assertThatThrownBy(() -> backend.verifyRecordedRequests("store-get")).isInstanceOf(AssertionError.class);
    }

    @Test
    void fixturesWithoutTheirSourceAreRefused() {
        assertThatThrownBy(() -> backend.client("mock-backend-no-source"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("contract/mock-backend-no-source/source.txt");
    }

    @Test
    void aScenarioWithoutFixturesSendsNothingAndPasses() {
        backend.client("capability-unsupported");

        assertThat(backend.requestCount()).isZero();
        assertThatCode(() -> backend.verifyRecordedRequests("capability-unsupported")).doesNotThrowAnyException();
    }
}
