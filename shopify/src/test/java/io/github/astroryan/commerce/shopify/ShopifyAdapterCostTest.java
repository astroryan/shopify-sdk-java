package io.github.astroryan.commerce.shopify;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.graphql.Operation;
import io.github.astroryan.commerce.model.CreateFulfillment;
import io.github.astroryan.commerce.model.CustomerQuery;
import io.github.astroryan.commerce.model.OrderQuery;
import io.github.astroryan.commerce.model.ProductQuery;
import io.github.astroryan.commerce.shopify.admin.ShopifyQueryCost;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminQueries;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Shopify refuses a query whose requested cost is above 1,000 points. The Admin client refuses such a
 * query before it sends anything ({@code ShopifyAdminClientTest}), so a read of the adapter that reaches
 * the server at its largest page is within the limit by the estimate of {@link ShopifyQueryCost}.
 */
class ShopifyAdapterCostTest {

    private static final int LIMIT = 1000;
    private static final String PRODUCT = "gid://shopify/Product/1001";
    private static final String VARIANT = "gid://shopify/ProductVariant/2001";
    private static final String ORDER = "gid://shopify/Order/5001";

    private final MockShopify mock = new MockShopify().withToken("access-1");
    private final CommerceClient client = mock.shopify.adapter().client(MockShopify.STORE);

    @AfterEach
    void close() {
        mock.close();
    }

    /** The page sizes of the one request that the read sends: the variables {@code first}, {@code first2}, … in order. */
    private List<Integer> pageSizesSentBy(String read, Supplier<?> call) {
        int before = mock.server.getRequestCount();
        mock.enqueueJson("{\"data\": {}}");
        try {
            Object result = call.get();
            if (result instanceof reactor.core.publisher.Mono<?> mono) {
                mono.block();
            } else if (result instanceof reactor.core.publisher.Flux<?> flux) {
                flux.collectList().block();
            }
        } catch (RuntimeException e) {
            // the empty answer is not what the adapter reads; this test is about the request
        }
        assertThat(mock.server.getRequestCount()).as("%s was sent: its estimated cost is within the limit", read).isEqualTo(before + 1);
        List<Integer> sizes = new ArrayList<>();
        mock.takeJson().path("variables").fields().forEachRemaining(variable -> {
            if (variable.getKey().startsWith("first")) {
                sizes.add(variable.getValue().asInt());
            }
        });
        return sizes;
    }

    @Test
    void everyReadAtItsLargestPageIsSentAndAsksForNoMoreThanItsLimits() {
        // a caller that asks for more than the largest page gets the largest page
        int tooMany = 100_000;

        assertThat(pageSizesSentBy("products().list", () -> client.products().list(ProductQuery.builder().pageSize(tooMany).build())))
            .containsExactly(ShopifyPageLimits.PRODUCTS, ShopifyPageLimits.LIST_VARIANTS, ShopifyPageLimits.LIST_IMAGES);
        assertThat(pageSizesSentBy("products().get", () -> client.products().get(PRODUCT)))
            .containsExactly(ShopifyPageLimits.GET_VARIANTS, ShopifyPageLimits.GET_IMAGES);
        assertThat(pageSizesSentBy("variants().list", () -> client.variants().list(PRODUCT)))
            .containsExactly(ShopifyPageLimits.VARIANTS);
        assertThat(pageSizesSentBy("variants().get", () -> client.variants().get(PRODUCT, VARIANT))).isEmpty();
        assertThat(pageSizesSentBy("inventory().get", () -> client.inventory().get(PRODUCT, VARIANT)))
            .containsExactly(ShopifyPageLimits.INVENTORY_LEVELS);
        assertThat(pageSizesSentBy("inventory().locations", () -> client.inventory().locations()))
            .containsExactly(ShopifyPageLimits.PLAIN);
        assertThat(pageSizesSentBy("orders().list", () -> client.orders().list(OrderQuery.builder().pageSize(tooMany).build())))
            .containsExactly(ShopifyPageLimits.ORDERS, ShopifyPageLimits.LIST_LINES);
        assertThat(pageSizesSentBy("orders().get", () -> client.orders().get(ORDER)))
            .containsExactly(ShopifyPageLimits.GET_LINES);
        assertThat(pageSizesSentBy("fulfillments().list", () -> client.fulfillments().list(ORDER)))
            .containsExactly(ShopifyPageLimits.FULFILLMENTS, ShopifyPageLimits.FULFILLMENT_LINES);
        assertThat(pageSizesSentBy("the fulfillment orders that fulfillments().create reads",
            () -> client.fulfillments().create(ORDER, CreateFulfillment.builder().build())))
            .containsExactly(ShopifyPageLimits.FULFILLMENT_ORDERS, ShopifyPageLimits.FULFILLMENT_ORDER_LINES);
        assertThat(pageSizesSentBy("customers().list", () -> client.customers().list(CustomerQuery.builder().pageSize(tooMany).build())))
            .containsExactly(ShopifyPageLimits.CUSTOMERS);
        assertThat(pageSizesSentBy("customers().get", () -> client.customers().get("gid://shopify/Customer/4001"))).isEmpty();
        assertThat(pageSizesSentBy("webhooks().list", () -> client.webhooks().list()))
            .containsExactly(ShopifyPageLimits.PLAIN);
        assertThat(pageSizesSentBy("storeInfo().get", () -> client.storeInfo().get())).isEmpty();
    }

    @Test
    void theEstimatedCostOfEachListQueryAtItsLargestPageIsAtMostOneThousandPoints() {
        Map<String, Operation<?>> queries = new LinkedHashMap<>();
        queries.put("products().list", AdminQueries.products().first(ShopifyPageLimits.PRODUCTS)
            .select(product -> ShopifyMapping.product(product, ShopifyPageLimits.LIST_VARIANTS, ShopifyPageLimits.LIST_IMAGES)));
        queries.put("products().get", AdminQueries.product(PRODUCT)
            .select(product -> ShopifyMapping.product(product, ShopifyPageLimits.GET_VARIANTS, ShopifyPageLimits.GET_IMAGES)));
        queries.put("variants().list", AdminQueries.product(PRODUCT)
            .select(product -> product.id().variants(ShopifyPageLimits.VARIANTS, ShopifyMapping::variant)));
        queries.put("orders().list", AdminQueries.orders().first(ShopifyPageLimits.ORDERS)
            .select(order -> ShopifyMapping.order(order, ShopifyPageLimits.LIST_LINES)));
        queries.put("orders().get", AdminQueries.order(ORDER)
            .select(order -> ShopifyMapping.order(order, ShopifyPageLimits.GET_LINES)));
        queries.put("fulfillments().list", AdminQueries.order(ORDER).select(order -> order.id().fulfillments(
            arguments -> arguments.first(ShopifyPageLimits.FULFILLMENTS), ShopifyMapping::fulfillment)));
        queries.put("customers().list", AdminQueries.customers().first(ShopifyPageLimits.CUSTOMERS).select(ShopifyMapping::customer));

        Map<String, Integer> costs = new LinkedHashMap<>();
        queries.forEach((name, query) -> costs.put(name, ShopifyQueryCost.estimate(query, null)));

        assertThat(costs.values()).allSatisfy(cost -> assertThat(cost).isLessThanOrEqualTo(LIMIT));
        // the numbers of the report; a change of a selection or of a limit shows here
        assertThat(costs.toString()).isEqualTo("{products().list=922, products().get=800, variants().list=753, "
            + "orders().list=962, orders().get=713, fulfillments().list=453, customers().list=997}");
        // one more product, order or customer per page would be refused
        assertThat(ShopifyQueryCost.estimate(AdminQueries.customers().first(ShopifyPageLimits.CUSTOMERS + 1)
            .select(ShopifyMapping::customer), null)).isGreaterThan(LIMIT);
    }

    @Test
    void aSmallerPageOfTheCallerIsAskedForAsItIs() {
        assertThat(pageSizesSentBy("products().list", () -> client.products().list(ProductQuery.builder().pageSize(7).build())))
            .startsWith(7);
        assertThat(pageSizesSentBy("orders().list", () -> client.orders().list(OrderQuery.builder().pageSize(3).build())))
            .startsWith(3);
        assertThat(pageSizesSentBy("customers().list", () -> client.customers().list(CustomerQuery.builder().pageSize(50).build())))
            .containsExactly(50);
    }
}
