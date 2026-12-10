package io.github.astroryan.commerce.shopify.graphql;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.astroryan.commerce.graphql.Connection;
import io.github.astroryan.commerce.graphql.Operation;
import io.github.astroryan.commerce.json.CommerceJson;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminMutations;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminQueries;
import io.github.astroryan.commerce.shopify.admin.v2026_10.Order;
import io.github.astroryan.commerce.shopify.admin.v2026_10.Product;
import io.github.astroryan.commerce.shopify.storefront.v2026_10.StorefrontMutations;
import io.github.astroryan.commerce.shopify.storefront.v2026_10.StorefrontQueries;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The response fixtures of the legacy tests ({@code fixtures/admin-graphql}, {@code fixtures/storefront}),
 * read into the generated types: every root field of every fixture's {@code data} is read by the
 * generated operation of that name. The fixtures were recorded for documents that select
 * {@code edges { node }}; the generated documents select {@code nodes}, so the test rewrites a
 * connection to that shape first.
 */
class FixtureDeserialisationTest {

    private final ObjectMapper mapper = CommerceJson.mapper();

    @Test
    void everyAdminFixtureIsReadByTheOperationOfItsRootField() throws Exception {
        Map<String, Object> read = readAll("src/test/resources/fixtures/admin-graphql", AdminQueries.class, AdminMutations.class);

        assertThat(read).hasSizeGreaterThanOrEqualTo(45);
        assertThat(read.get("products/product.json:product")).isInstanceOfSatisfying(Product.class, product -> {
            assertThat(product.id()).isEqualTo("gid://shopify/Product/108828309");
            assertThat(product.tags()).containsExactly("wooden", "winter");
            assertThat(product.variantsCount().count()).isEqualTo(3);
        });
        assertThat(read.get("products/products-page-1.json:products")).isInstanceOfSatisfying(Connection.class, page -> {
            assertThat(page.nodes()).hasSize(2);
            assertThat(page.nextCursor()).isEqualTo("eyJsYXN0X2lkIjoxMDg4MjgzMDl9");
        });
        assertThat(read.get("orders/order.json:order")).isInstanceOf(Order.class);
    }

    @Test
    void everyStorefrontFixtureIsReadByTheOperationOfItsRootField() throws Exception {
        Map<String, Object> read = readAll("src/test/resources/fixtures/storefront", StorefrontQueries.class, StorefrontMutations.class);

        assertThat(read).containsKey("shop.json:shop");
    }

    /** Returns what was read: "file:rootField" to the value. A root field without an operation fails. */
    private Map<String, Object> readAll(String directory, Class<?>... factories) throws Exception {
        Path root = Path.of(directory);
        Map<String, Object> read = new TreeMap<>();
        List<String> unknown = new ArrayList<>();
        List<Path> files;
        try (Stream<Path> walk = Files.walk(root)) {
            files = walk.filter(file -> file.toString().endsWith(".json")).sorted().toList();
        }
        for (Path file : files) {
            JsonNode data = mapper.readTree(file.toFile()).path("data");
            for (String field : (Iterable<String>) data::fieldNames) {
                String key = root.relativize(file).toString().replace('\\', '/') + ":" + field;
                Operation<?> operation = operation(field, factories);
                if (operation == null) {
                    unknown.add(key);
                } else if (!data.get(field).isNull()) {
                    Object value = operation.read(nodesForEdges(data.deepCopy()), mapper);
                    assertThat(value).as(key).isNotNull();
                    read.put(key, value);
                }
            }
        }
        assertThat(unknown).as("root fields of fixtures that the schema does not have").isEmpty();
        return read;
    }

    private static Operation<?> operation(String field, Class<?>... factories) throws Exception {
        for (Class<?> factory : factories) {
            for (Method method : factory.getDeclaredMethods()) {
                if (method.getName().equals(field)) {
                    Object[] arguments = new Object[method.getParameterCount()];
                    for (int i = 0; i < arguments.length; i++) {
                        arguments[i] = method.getParameterTypes()[i] == int.class ? 1 : null;
                    }
                    return (Operation<?>) method.invoke(null, arguments);
                }
            }
        }
        return null;
    }

    // {"edges": [{"node": X}]} without "nodes" becomes {"nodes": [X]}
    private static JsonNode nodesForEdges(JsonNode node) {
        if (node instanceof ObjectNode object) {
            if (object.path("edges").isArray() && !object.has("nodes")) {
                ArrayNode nodes = object.putArray("nodes");
                object.get("edges").forEach(edge -> nodes.add(edge.path("node")));
            }
            object.forEach(FixtureDeserialisationTest::nodesForEdges);
        } else if (node instanceof ArrayNode array) {
            array.forEach(FixtureDeserialisationTest::nodesForEdges);
        }
        return node;
    }
}
