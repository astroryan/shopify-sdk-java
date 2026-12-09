package io.github.astroryan.commerce.http;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Whether a GraphQL request may be sent a second time is read from its document:
 * the operation type and Shopify's idempotency key.
 */
class GraphQlOperationInspectorTest {

    private static boolean replaySafe(String document, Map<String, Object> variables) {
        return GraphQlOperationInspector.replaySafety(document, variables) == ReplaySafety.SAFE;
    }

    @Test
    @DisplayName("Queries are replay-safe, in every way a query can be written")
    void queries() {
        assertThat(replaySafe("{ shop { name } }", null)).isTrue();
        assertThat(replaySafe("query { shop { name } }", null)).isTrue();
        assertThat(replaySafe("query getProduct($id: ID!) { product(id: $id) { id } }", Map.of("id", "1"))).isTrue();
        assertThat(replaySafe("# mutation in a comment\nquery { shop { name } }", null)).isTrue();
        assertThat(replaySafe("fragment F on Shop { name }\nquery { shop { ...F } }", null)).isTrue();
    }

    @Test
    @DisplayName("The word mutation inside a query is not an operation")
    void mutationAsNameOrText() {
        // A field, an alias, an argument value and a string that contain the word
        assertThat(replaySafe("query { node(id: \"1\") { mutation: id } }", null)).isTrue();
        assertThat(replaySafe("query { products(first: 1, query: \"title:mutation\") { nodes { id } } }", null)).isTrue();
        assertThat(replaySafe("query mutationLog { shop { name } }", null)).isTrue();
        assertThat(replaySafe("query($mutation: String) { products(first: 1, query: $mutation) { nodes { id } } }", null)).isTrue();
        assertThat(replaySafe("query { shop { description(text: \"\"\"a mutation { }\"\"\") } }", null)).isTrue();
    }

    @Test
    @DisplayName("A mutation without an idempotency key is not replay-safe")
    void mutations() {
        String productCreate = """
            mutation productCreate($product: ProductCreateInput!) {
                productCreate(product: $product) { product { id } userErrors { field message } }
            }
            """;
        assertThat(GraphQlOperationInspector.isMutation(productCreate)).isTrue();
        assertThat(replaySafe(productCreate, Map.of("product", Map.of("title", "T")))).isFalse();
        assertThat(replaySafe("mutation { productDelete(input: {id: \"1\"}) { deletedProductId } }", null)).isFalse();
        // A mutation behind a fragment definition, as the Storefront cart service sends it
        assertThat(replaySafe("fragment CartFields on Cart { id }\n mutation cartCreate($input: CartInput!) "
            + "{ cartCreate(input: $input) { cart { ...CartFields } } }", Map.of())).isFalse();
        // A document with a query and a mutation is treated as a mutation
        assertThat(replaySafe("query A { shop { name } } mutation B { productDelete(input: {id: \"1\"}) { deletedProductId } }", null)).isFalse();
        // A variable named idempotencyKey that the mutation does not pass on is no key
        assertThat(replaySafe("mutation m($idempotencyKey: String) { productDelete(input: {id: \"1\"}) { deletedProductId } }",
            Map.of("idempotencyKey", "k"))).isFalse();
    }

    @Test
    @DisplayName("A mutation with the @idempotent directive and a key is replay-safe")
    void idempotentDirective() {
        String adjust = """
            mutation inventoryAdjustQuantities($input: InventoryAdjustQuantitiesInput!, $idempotencyKey: String!) {
                inventoryAdjustQuantities(input: $input) @idempotent(key: $idempotencyKey) {
                    inventoryAdjustmentGroup { id }
                }
            }
            """;
        assertThat(replaySafe(adjust, Map.of("input", Map.of(), "idempotencyKey", "3f6c1f0e-9d53-4a52-a7d1-1c0a8f2b6c11"))).isTrue();

        // Without a value for the key Shopify cannot recognise the duplicate
        Map<String, Object> withoutKey = new HashMap<>();
        withoutKey.put("input", Map.of());
        withoutKey.put("idempotencyKey", null);
        assertThat(replaySafe(adjust, withoutKey)).isFalse();
        assertThat(replaySafe(adjust, Map.of("input", Map.of(), "idempotencyKey", " "))).isFalse();
        assertThat(replaySafe(adjust, null)).isFalse();

        // A key under another variable name, and a literal key
        assertThat(replaySafe("mutation m($k: String!) { inventoryAdjustQuantities(input: {}) @idempotent(key: $k) { userErrors { message } } }",
            Map.of("k", "key-1"))).isTrue();
        assertThat(replaySafe("mutation { inventoryAdjustQuantities(input: {}) @idempotent(key: \"key-1\") { userErrors { message } } }",
            null)).isTrue();
    }

    @Test
    @DisplayName("A mutation with an idempotencyKey argument and a key is replay-safe")
    void idempotencyKeyArgument() {
        String usageRecord = """
            mutation appUsageRecordCreate($subscriptionLineItemId: ID!, $description: String!, $price: MoneyInput!, $idempotencyKey: String) {
                appUsageRecordCreate(subscriptionLineItemId: $subscriptionLineItemId, description: $description, price: $price, idempotencyKey: $idempotencyKey) {
                    appUsageRecord { id }
                }
            }
            """;
        assertThat(replaySafe(usageRecord, Map.of("idempotencyKey", "key-1"))).isTrue();
        assertThat(replaySafe(usageRecord, Map.of("description", "d"))).isFalse();
    }

    @Test
    @DisplayName("An alias or a selection named idempotencyKey is not a key")
    void aliasOrSelectionIsNoKey() {
        // The alias of a selection below an ordinary create
        assertThat(replaySafe("mutation { productCreate(product: {title: \"T\"}) { idempotencyKey: id } }", null)).isFalse();
        assertThat(replaySafe("mutation { productCreate(product: {title: \"T\"}) { product { idempotencyKey: title } } }", null)).isFalse();
        // The alias of the root field itself
        assertThat(replaySafe("mutation { idempotencyKey: productCreate(product: {title: \"T\"}) { product { id } } }", null)).isFalse();
        // An argument of that name below the root field
        assertThat(replaySafe("mutation { productCreate(product: {title: \"T\"}) { product { title(idempotencyKey: \"k\") } } }", null)).isFalse();
        assertThat(replaySafe("mutation { productCreate(product: {idempotencyKey: \"k\"}) { product { id } } }", null)).isFalse();
        // The directive on a selection, not on the root field
        assertThat(replaySafe("mutation { productCreate(product: {title: \"T\"}) { product @idempotent(key: \"k\") { id } } }", null)).isFalse();
        // The directive on the operation
        assertThat(replaySafe("mutation m @idempotent(key: \"k\") { productCreate(product: {title: \"T\"}) { product { id } } }", null)).isFalse();
    }

    @Test
    @DisplayName("null, an empty string and a value that is no string are not a key")
    void emptyLiteralsAreNoKey() {
        String create = "mutation { appUsageRecordCreate(description: \"d\", idempotencyKey: %s) { appUsageRecord { id } } }";
        assertThat(replaySafe(create.formatted("\"key-1\""), null)).isTrue();
        assertThat(replaySafe(create.formatted("null"), null)).isFalse();
        assertThat(replaySafe(create.formatted("\"\""), null)).isFalse();
        assertThat(replaySafe(create.formatted("\"  \""), null)).isFalse();
        assertThat(replaySafe(create.formatted("\"\"\"\"\"\""), null)).isFalse();
        assertThat(replaySafe(create.formatted("\"\\n\""), null)).isFalse();
        assertThat(replaySafe(create.formatted("KEY"), null)).isFalse();
        assertThat(replaySafe(create.formatted("12"), null)).isFalse();
        String directive = "mutation { inventoryAdjustQuantities(input: {}) @idempotent(key: %s) { userErrors { message } } }";
        assertThat(replaySafe(directive.formatted("null"), null)).isFalse();
        assertThat(replaySafe(directive.formatted("\"\""), null)).isFalse();
        assertThat(replaySafe("mutation { inventoryAdjustQuantities(input: {}) @idempotent { userErrors { message } } }", null)).isFalse();

        // A variable: the value must be a string that is not blank; a default in the document is not read
        String variable = "mutation m($k: String = \"default\") { inventoryAdjustQuantities(input: {}) @idempotent(key: $k) { userErrors { message } } }";
        assertThat(replaySafe(variable, Map.of("k", "key-1"))).isTrue();
        assertThat(replaySafe(variable, Map.of("k", ""))).isFalse();
        assertThat(replaySafe(variable, Map.of("k", 12))).isFalse();
        assertThat(replaySafe(variable, Map.of())).isFalse();
    }

    @Test
    @DisplayName("One keyed root field does not protect another")
    void everyRootFieldNeedsItsKey() {
        String keyed = "a: inventoryAdjustQuantities(input: {}) @idempotent(key: $k) { userErrors { message } }";
        String unkeyed = "b: productCreate(product: {title: \"T\"}) { product { id } }";
        Map<String, Object> variables = Map.of("k", "key-1");
        assertThat(replaySafe("mutation m($k: String!) { " + keyed + " }", variables)).isTrue();
        assertThat(replaySafe("mutation m($k: String!) { " + keyed + " " + unkeyed + " }", variables)).isFalse();
        assertThat(replaySafe("mutation m($k: String!) { " + unkeyed + " " + keyed + " }", variables)).isFalse();
        // Two keyed root fields
        assertThat(replaySafe("mutation m($k: String!) { " + keyed
            + " c: appUsageRecordCreate(description: \"d\", idempotencyKey: \"key-2\") { appUsageRecord { id } } }", variables)).isTrue();
        // A second mutation in the document, whichever of the two is executed
        assertThat(replaySafe("mutation m($k: String!) { " + keyed + " } mutation n { " + unkeyed + " }", variables)).isFalse();
        // Root selections behind a fragment cannot be judged
        assertThat(replaySafe("mutation m($k: String!) { " + keyed + " ...Other } fragment Other on Mutation { " + unkeyed + " }",
            variables)).isFalse();
        assertThat(replaySafe("mutation m($k: String!) { ... on Mutation { " + keyed + " } }", variables)).isFalse();
        assertThat(replaySafe("mutation m($k: String!) { ... @include(if: true) { " + keyed + " } }", variables)).isFalse();
    }

    @Test
    @DisplayName("A document that cannot be read is not replay-safe and counts as a mutation")
    void unreadableDocument() {
        assertThat(replaySafe("mutation { productCreate(product: {title: \"T\") { product { id } }", null)).isFalse();
        assertThat(replaySafe("query { shop { name }", null)).isFalse();
        assertThat(replaySafe("type Shop { name: String }", null)).isFalse();
        assertThat(replaySafe("mutation { }", null)).isFalse();
        assertThat(GraphQlOperationInspector.isMutation("query { shop { name }")).isTrue();
        assertThat(GraphQlOperationInspector.isMutation("query { shop { name } }")).isFalse();
        assertThat(GraphQlOperationInspector.isMutation("{ shop { name } }")).isFalse();
    }

    @Test
    @DisplayName("A request without a document is not replay-safe")
    void emptyRequest() {
        assertThat(replaySafe(null, null)).isFalse();
        assertThat(replaySafe("", null)).isFalse();
        assertThat(replaySafe("  ", null)).isFalse();
    }
}
