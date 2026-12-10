package io.github.astroryan.commerce.graphql;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.json.CommerceJson;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The classes generated GraphQL clients are built on, used the way generated code uses them. The
 * generator's own tests (build-logic) cover every shape; this one holds the classes in the core,
 * where the modules of two platforms share them.
 */
class GraphQlRuntimeTest {

    private static final class ProductSelection extends Selection<ProductSelection> {

        ProductSelection() {
            super(false);
        }

        @Override
        public ProductSelection scalars() {
            return title();
        }

        ProductSelection title() {
            return $field("title", null);
        }
    }

    private static final class Products extends Operation<Connection<JsonNode>> {

        Products() {
            super(false, "products", JsonNode.class, Shape.CONNECTION, new ProductSelection().scalars());
            $pageable();
        }

        Products query(String query) {
            $argument("query", "String", query);
            return this;
        }
    }

    private static final class ProductDelete extends Operation<JsonNode> {

        ProductDelete(String id) {
            super(true, "productDelete", JsonNode.class, Shape.ONE, null);
            $argument("id", "ID!", id);
        }

        ProductDelete idempotent(String key) {
            $key("idempotent", key);
            return this;
        }
    }

    @Test
    @DisplayName("Should write a paged connection as a document with variables and read a page of it")
    void aConnectionIsRequestedPageByPageAndRead() throws Exception {
        Products products = new Products().query("shirt");
        Map<String, Object> variables = new HashMap<>();
        variables.put("query", "shirt");
        variables.put("first", 2);
        variables.put("after", null);

        Operation.Request request = products.request(2, null);

        assertThat(request.document()).isEqualTo("query products($query: String, $first: Int, $after: String) "
            + "{ products(query: $query, first: $first, after: $after) { nodes { title } pageInfo { hasNextPage endCursor } } }");
        assertThat(request.variables()).isEqualTo(variables);

        ObjectMapper mapper = CommerceJson.mapper();
        Connection<JsonNode> page = products.read(mapper.readTree("""
            {"products": {"nodes": [{"title": "Linen shirt"}], "pageInfo": {"hasNextPage": true, "endCursor": "c1"}}}"""), mapper);

        assertThat(page.nodes()).hasSize(1);
        assertThat(page.nodes().get(0).path("title").asText()).isEqualTo("Linen shirt");
        assertThat(page.nextCursor()).isEqualTo("c1");
        assertThat(products.read(mapper.readTree("{\"products\": null}"), mapper)).isNull();
    }

    @Test
    @DisplayName("Should call a mutation replay-safe only with an idempotency key that has a value")
    void aMutationIsReplaySafeOnlyWithAKey() {
        assertThat(new Products().replaySafe()).isTrue();
        assertThat(new ProductDelete("gid://1").replaySafe()).isFalse();
        assertThat(new ProductDelete("gid://1").idempotent(" ").replaySafe()).isFalse();

        ProductDelete keyed = new ProductDelete("gid://1").idempotent("3f6c1f0e");

        assertThat(keyed.replaySafe()).isTrue();
        assertThat(keyed.request().document()).isEqualTo("mutation productDelete($id: ID!, $idempotencyKey: String!) "
            + "{ productDelete(id: $id) @idempotent(key: $idempotencyKey) }");
        assertThat(keyed.request().variables()).containsEntry("idempotencyKey", "3f6c1f0e");
    }
}
