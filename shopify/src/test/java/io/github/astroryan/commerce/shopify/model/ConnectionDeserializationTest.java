package io.github.astroryan.commerce.shopify.model;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.JacksonConfiguration;
import io.github.astroryan.commerce.shopify.model.billing.AppSubscriptionConnection;
import io.github.astroryan.commerce.shopify.model.common.Edge;
import io.github.astroryan.commerce.shopify.model.order.OrderLineItemConnection;
import io.github.astroryan.commerce.shopify.model.product.CollectionConnection;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every {@code *Connection} DTO must keep the edges of a GraphQL connection when it is read from JSON.
 * Three of them did not before the DTO audit: two returned no edges and one threw.
 */
class ConnectionDeserializationTest {

    private static final String CONNECTION_JSON = """
        {"edges":[{"cursor":"eyJsYXN0X2lkIjoxfQ==","node":{}}],
         "pageInfo":{"hasNextPage":true,"hasPreviousPage":false,"startCursor":"eyJsYXN0X2lkIjoxfQ==","endCursor":"eyJsYXN0X2lkIjoxfQ=="}}
        """;

    private final ObjectMapper objectMapper = new JacksonConfiguration().objectMapper();

    private List<Class<?>> connectionTypes() throws ClassNotFoundException {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter((reader, factory) -> reader.getClassMetadata().getClassName().endsWith("Connection"));
        List<Class<?>> types = new ArrayList<>();
        for (String name : new TreeSet<>(scanner.findCandidateComponents("io.github.astroryan.commerce.shopify.model").stream()
                .map(definition -> definition.getBeanClassName()).toList())) {
            Class<?> type = Class.forName(name);
            // The generic Connection<T> has no node type to read
            if (type.getTypeParameters().length == 0) {
                types.add(type);
            }
        }
        return types;
    }

    @Test
    @DisplayName("Should keep edges, cursors and nodes in every Connection DTO")
    void everyConnectionKeepsItsEdges() throws Exception {
        List<Class<?>> types = connectionTypes();
        List<String> withoutEdgesAccessor = new ArrayList<>();
        List<String> failures = new ArrayList<>();

        for (Class<?> type : types) {
            Method getEdges;
            try {
                getEdges = type.getMethod("getEdges");
            } catch (NoSuchMethodException e) {
                withoutEdgesAccessor.add(type.getSimpleName());
                continue;
            }
            try {
                Object connection = objectMapper.readValue(CONNECTION_JSON, type);
                Object edges = getEdges.invoke(connection);
                if (!(edges instanceof List<?> list) || list.size() != 1) {
                    failures.add(type.getName() + ": getEdges() returned " + edges);
                } else if (list.get(0) instanceof Edge<?> edge && (edge.getNode() == null || edge.getCursor() == null)) {
                    failures.add(type.getName() + ": edge without node or cursor");
                }
            } catch (Exception e) {
                Throwable cause = e.getCause() != null ? e.getCause() : e;
                failures.add(type.getName() + ": " + cause);
            }
        }

        // The model has 65 non-generic connection types; a much smaller number means the scan is broken
        assertThat(types).hasSizeGreaterThanOrEqualTo(60);
        assertThat(failures).isEmpty();
        // Not connection shapes: DeliveryLocationConnection holds nodes only, and
        // AppSubscriptionLineItem.UsageRecordConnection is a single REST usage record
        assertThat(withoutEdgesAccessor).containsExactlyInAnyOrder("DeliveryLocationConnection", "UsageRecordConnection");
    }

    @Test
    @DisplayName("Should read the three connections that the DTO audit repaired")
    void repairedConnections() throws Exception {
        CollectionConnection collections = objectMapper.readValue(CONNECTION_JSON, CollectionConnection.class);
        assertThat(collections.getEdges()).hasSize(1);
        assertThat(collections.getEdges().get(0).getCursor()).isEqualTo("eyJsYXN0X2lkIjoxfQ==");

        OrderLineItemConnection lineItems = objectMapper.readValue(CONNECTION_JSON, OrderLineItemConnection.class);
        assertThat(lineItems.getEdges()).hasSize(1);
        assertThat(lineItems.getOrderLineItemEdges().get(0).getNode()).isNotNull();
        assertThat(lineItems.getPageInfo().getHasNextPage()).isTrue();

        // Threw ClassCastException before the fix
        AppSubscriptionConnection subscriptions = objectMapper.readValue(CONNECTION_JSON, AppSubscriptionConnection.class);
        assertThat(subscriptions.getEdges()).hasSize(1);
        assertThat(subscriptions.getAppSubscriptionEdges().get(0).getNode()).isNotNull();
        assertThat(subscriptions.getPageInfo().getEndCursor()).isEqualTo("eyJsYXN0X2lkIjoxfQ==");
    }
}
