package io.github.astroryan.commerce.contract;

import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.contract.ContractBackend.Seed;
import io.github.astroryan.commerce.error.UnsupportedCapabilityException;
import io.github.astroryan.commerce.model.CancelOrder;
import io.github.astroryan.commerce.model.Order;
import io.github.astroryan.commerce.model.OrderQuery;
import io.github.astroryan.commerce.model.OrderStatus;
import io.github.astroryan.commerce.model.PaymentStatus;
import io.github.astroryan.commerce.paging.Page;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;

import static org.assertj.core.api.Assertions.assertThat;

public abstract class OrderContract extends AbstractContract {

    /** What a cancellation without {@code refund} must not leave behind. */
    private static final List<PaymentStatus> REFUNDED = List.of(PaymentStatus.REFUNDED, PaymentStatus.PARTIALLY_REFUNDED);

    @Test
    void getReturnsTheOrderWithItsLines() {
        String scenario = "order-get";
        CommerceClient client = backend().client(scenario);
        String orderId = backend().seedId(Seed.ORDER);
        if (refused(client, Capability.ORDER_GET, () -> client.orders().get(orderId))) {
            return;
        }

        Order order = await(client.orders().get(orderId));
        assertThat(order).isNotNull();
        assertThat(order.id()).isEqualTo(orderId);
        assertThat(order.store()).isEqualTo(client.store());
        assertThat(order.status()).isNotNull();
        assertThat(order.paymentStatus()).isNotNull();
        assertThat(order.fulfillmentStatus()).isNotNull();
        assertThat(order.currency()).isNotBlank();
        assertThat(order.total().currency()).isEqualTo(order.currency());
        assertThat(order.createdAt()).isNotNull();
        assertThat(order.lines()).isNotEmpty();
        assertThat(order.lines()).allSatisfy(line -> {
            assertThat(line.id()).isNotBlank();
            assertThat(line.quantity()).isPositive();
            assertOwnPlatformOnly(client, line.extensions());
        });
        assertOwnPlatformOnly(client, order.extensions());
        backend().verifyRecordedRequests(scenario);
    }

    @Test
    void listReturnsOrders() {
        String scenario = "order-list";
        CommerceClient client = backend().client(scenario);
        OrderQuery query = OrderQuery.builder().build();
        if (refused(client, Capability.ORDER_LIST, () -> client.orders().list(query))) {
            return;
        }

        Page<Order> page = await(client.orders().list(query));
        assertThat(page.items()).isNotEmpty();
        assertThat(page.items()).extracting(Order::id).doesNotHaveDuplicates();
        assertThat(page.items()).allSatisfy(order -> assertThat(order.store()).isEqualTo(client.store()));
        if (backend().listsOrdersNewestFirst()) {
            assertThat(page.items()).extracting(Order::createdAt).as("an unfiltered list is newest first")
                    .isSortedAccordingTo(Comparator.reverseOrder());
        } else {
            assertThat(client.capabilities().describe(Capability.ORDER_LIST).note())
                    .as("a platform that cannot sort its order list says so").contains("not sorted");
        }
        backend().verifyRecordedRequests(scenario);
    }

    @Test
    void createdAfterIsAppliedOrRefused() {
        filterIsAppliedOrRefused("order-list-created-after", "createdAfter",
                (query, seed) -> query.createdAfter(seed.createdAt().minusSeconds(1)),
                (order, seed) -> !order.createdAt().isBefore(seed.createdAt().minusSeconds(1)));
    }

    @Test
    void createdBeforeIsAppliedOrRefused() {
        filterIsAppliedOrRefused("order-list-created-before", "createdBefore",
                (query, seed) -> query.createdBefore(seed.createdAt().plusSeconds(1)),
                (order, seed) -> !order.createdAt().isAfter(seed.createdAt().plusSeconds(1)));
    }

    @Test
    void updatedAfterIsAppliedOrRefused() {
        filterIsAppliedOrRefused("order-list-updated-after", "updatedAfter",
                (query, seed) -> query.updatedAfter(lastChange(seed).minusSeconds(1)),
                (order, seed) -> order.updatedAt() == null || !order.updatedAt().isBefore(lastChange(seed).minusSeconds(1)));
    }

    @Test
    void updatedBeforeIsAppliedOrRefused() {
        filterIsAppliedOrRefused("order-list-updated-before", "updatedBefore",
                (query, seed) -> query.updatedBefore(lastChange(seed).plusSeconds(1)),
                (order, seed) -> order.updatedAt() == null || !order.updatedAt().isAfter(lastChange(seed).plusSeconds(1)));
    }

    @Test
    void statusIsAppliedOrRefused() {
        filterIsAppliedOrRefused("order-list-status", "status",
                (query, seed) -> query.status(seed.status() == OrderStatus.UNKNOWN ? OrderStatus.OPEN : seed.status()),
                (order, seed) -> order.status() == (seed.status() == OrderStatus.UNKNOWN ? OrderStatus.OPEN : seed.status()));
    }

    @Test
    void cancelMarksTheOrderCancelled() {
        String scenario = "order-cancel";
        CommerceClient client = backend().client(scenario);
        assumeWritesAllowed();
        String orderId = backend().seedId(Seed.CANCELLABLE_ORDER);
        CancelOrder request = backend().sample(CancelOrder.class);
        // The caller asks for neither: the scenario is the cancellation that must not move money
        // and must not write to the customer, and the fixtures hold the "no" the adapter sends
        assertThat(request.refund()).as("the sample asks for no refund").isNull();
        assertThat(request.notifyCustomer()).as("the sample asks for no message to the customer").isNull();
        if (refused(client, Capability.ORDER_CANCEL, () -> client.orders().cancel(orderId, request))) {
            return;
        }

        Order cancelled = await(client.orders().cancel(orderId, request));
        assertThat(cancelled.id()).isEqualTo(orderId);
        assertThat(cancelled.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(cancelled.paymentStatus()).as("no refund unless asked").isNotIn(REFUNDED);
        Order read = await(client.orders().get(orderId));
        assertThat(read.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(read.paymentStatus()).as("no refund unless asked").isNotIn(REFUNDED);
        backend().verifyRecordedRequests(scenario);
    }

    /**
     * A filter is either applied by the platform, so that every returned order matches it, or
     * refused with an error that names it, before anything is sent. It is never ignored.
     */
    private void filterIsAppliedOrRefused(String scenario, String filter, BiConsumer<OrderQuery.Builder, Order> apply,
                                          BiPredicate<Order, Order> matches) {
        CommerceClient client = backend().client(scenario);
        if (refused(client, Capability.ORDER_LIST, () -> client.orders().list(OrderQuery.builder().build()))) {
            return;
        }
        Order seed = await(client.orders().get(backend().seedId(Seed.ORDER)));
        OrderQuery.Builder query = OrderQuery.builder();
        apply.accept(query, seed);

        int sentBefore = backend().requestCount();
        Page<Order> page;
        try {
            page = await(client.orders().list(query.build()));
        } catch (UnsupportedCapabilityException refusal) {
            assertThat(refusal).hasMessageContaining(filter);
            assertThat(backend().requestCount()).as("requests sent for the unsupported filter").isEqualTo(sentBefore);
            return;
        }
        assertThat(page.items()).as("the seeded order matches the filter, so the first page is not empty").isNotEmpty();
        assertThat(page.items()).allMatch(order -> matches.test(order, seed));
        backend().verifyRecordedRequests(scenario);
    }

    private static Instant lastChange(Order order) {
        return order.updatedAt() != null ? order.updatedAt() : order.createdAt();
    }
}
