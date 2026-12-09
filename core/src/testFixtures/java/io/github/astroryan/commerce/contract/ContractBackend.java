package io.github.astroryan.commerce.contract;

import io.github.astroryan.commerce.api.CommerceClient;
import org.opentest4j.TestAbortedException;
import org.reactivestreams.Publisher;

import java.time.Duration;
import java.util.List;
import java.util.function.Supplier;

/**
 * What a platform module supplies so that the contract scenarios can run against its adapter: one
 * implementation per platform for the mock server, and one for a live store.
 *
 * <p>The store behind it must hold, at the start of every scenario: between 3 and 200 products, and
 * the resources named by {@link Seed}. A scenario creates what else it needs and deletes it again;
 * everything it creates comes from {@link #sample(Class)}, whose titles, SKUs and codes start with
 * {@code sdk-contract-}.
 */
public interface ContractBackend {

    /** A resource that exists in the store before a scenario starts. */
    enum Seed {
        /** A product with at least one variant. Scenarios read it and never change it. */
        PRODUCT,
        /** A variant of that product. Read only. */
        VARIANT,
        /** A customer. Read only. */
        CUSTOMER,
        /** An order with at least one line. Read only. */
        ORDER,
        /** An open order that the platform lets the app cancel. */
        CANCELLABLE_ORDER,
        /** An open order of which nothing was shipped. */
        UNSHIPPED_ORDER
    }

    /**
     * Starts a scenario and returns the client of the store under test.
     *
     * @param scenario the scenario's name, for example {@code product-create-get-delete}. In mock
     *                 mode it is the fixture directory {@code contract/<scenario>/}. A scenario
     *                 that ends in a refusal sends nothing, so it needs no fixtures
     */
    CommerceClient client(String scenario);

    /**
     * A request that is valid for the platform, including its required extension. The scenarios
     * ask for {@code CreateProduct} (with one variant that tracks inventory), {@code CreateVariant}
     * (one that can be added to the sample product), {@code CreateCustomer}, {@code UpdateCustomer}
     * (it does not change the e-mail address), {@code CancelOrder}, {@code CreateFulfillment} (with
     * a tracking number, without lines), {@code UpdateTracking} (with another tracking number) and
     * {@code java.net.URI} (a webhook address the platform accepts). No sample sets
     * {@code notifyCustomer} or {@code refund}: the scenarios run the case in which the caller did
     * not ask, and the fixtures hold the "no" that the adapter sends for it.
     *
     * @throws IllegalArgumentException for any other type
     */
    <T> T sample(Class<T> requestType);

    /** The ID of a seeded resource. */
    String seedId(Seed seed);

    /** A well-formed ID of that kind of resource that does not exist in the store. */
    String missingId(Seed kind);

    /**
     * A call of a supported operation with a value this platform cannot take, and the field the
     * refusal must name: an option on a platform without options, a line on a platform that ships
     * whole orders, a topic it cannot subscribe to.
     */
    record RefusedValue(String field, Supplier<? extends Publisher<?>> call) {
    }

    /**
     * The values of unified requests that this platform refuses, at least one per platform; each must
     * fail with {@code ValidationException} and its field before any request. They are the cases the
     * platform's capability notes call "rejected" or "refused".
     */
    List<RefusedValue> refusedValues(CommerceClient client);

    /**
     * Whether a page of an order list without a filter is newest first. A platform that cannot sort
     * on its server answers false, and its note on {@code ORDER_LIST} must then say "not sorted".
     */
    default boolean listsOrdersNewestFirst() {
        return true;
    }

    /**
     * Moves the adapter's clock forward, so that what it read from the store grows old without the
     * scenario waiting. A mock backend builds its runtime on a clock it can move
     * ({@link MockContractBackend#clock()}); a backend that cannot move time, such as a live store,
     * keeps this default, which skips the scenario.
     */
    default void advanceClock(Duration time) {
        throw new TestAbortedException("this backend cannot move the adapter's clock");
    }

    /**
     * How many requests the adapter has sent to the platform since {@link #client(String)}. The
     * scenarios use it to assert that a refused call sent nothing.
     */
    int requestCount();

    /**
     * The extension classes reported to {@code CommerceListener.onExtensionIgnored} since
     * {@link #client(String)}.
     */
    List<Class<?>> ignoredExtensions();

    /** Whether scenarios that write may run; a live backend answers from its configuration. */
    default boolean writesAllowed() {
        return true;
    }

    /**
     * Mock mode: compares the requests the adapter sent with the expected ones of the scenario
     * (method, path, the relevant headers, JSON body or GraphQL variables). Live mode: does nothing.
     */
    void verifyRecordedRequests(String scenario);
}
