package fixture;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import fixture.v1.ChargeInput;
import fixture.v1.FixtureMutations;
import fixture.v1.FixtureQueries;
import fixture.v1.Named;
import fixture.v1.Node;
import fixture.v1.Owner;
import fixture.v1.Product;
import fixture.v1.ProductIdentifier;
import fixture.v1.ProductInput;
import fixture.v1.ProductStatus;
import fixture.v1.Shop;
import fixture.v1.VariantSortKeys;
import io.github.astroryan.commerce.graphql.Connection;
import io.github.astroryan.commerce.graphql.Operation;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The client generated from the synthetic schema: the documents it writes and the responses it reads. */
class GeneratedClientTest {

    // The settings of the SDK's mapper that the generated classes rely on
    private final ObjectMapper mapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .enable(DeserializationFeature.READ_UNKNOWN_ENUM_VALUES_USING_DEFAULT_VALUE);

    @Test
    void anOperationWithoutSelectionSelectsTheScalarFieldsThatNeedNoArgument() {
        Operation.Request request = FixtureQueries.product("gid://1").request();

        // legacyName is deprecated, tag needs an argument, the others are not scalars
        assertEquals("query product($id: ID!) { product(id: $id) "
                + "{ id name status price createdAt return notify fields scalars description matrix } }", request.document());
        assertEquals(Map.of("id", "gid://1"), request.variables());
    }

    @Test
    void aSelectionWritesArgumentsAsVariablesConnectionsAsNodesAndFragmentsWithTypename() {
        Operation.Request request = FixtureQueries.product("gid://1").select(p -> p
                .id()
                .tag(2)
                .description(a -> a.truncateAt(10))
                .variants(5, a -> a.sortKey(VariantSortKeys.SKU).after("c1"), v -> v.sku())
                .metafield("k", a -> a.namespace("n"), m -> m.value().reference(o -> o.onShop(s -> s.name())))
                .owner(o -> o.onProduct(x -> x.id()))
                .search(a -> a.first(3), s -> s.totalCount().nodes(n -> n.id()))).request();

        assertEquals("query product($id: ID!, $index: Int!, $truncateAt: Int, $first: Int, $sortKey: VariantSortKeys, "
                + "$after: String, $key: String!, $namespace: String, $first2: Int) { product(id: $id) { id tag(index: $index) "
                + "description(truncateAt: $truncateAt) "
                + "variants(first: $first, sortKey: $sortKey, after: $after) { nodes { sku } pageInfo { hasNextPage endCursor } } "
                + "metafield(key: $key, namespace: $namespace) { value reference { __typename ... on Shop { name } } } "
                + "owner { __typename ... on Product { id } } "
                + "search(first: $first2) { totalCount nodes { id } } } }", request.document());
        assertEquals(List.of("id", "index", "truncateAt", "first", "sortKey", "after", "key", "namespace", "first2"),
                List.copyOf(request.variables().keySet()));
        assertEquals(5, request.variables().get("first"));
        assertEquals(VariantSortKeys.SKU, request.variables().get("sortKey"));
        assertEquals(3, request.variables().get("first2"));
    }

    @Test
    void anEmptySelectionAsksForTheTypeName() {
        assertEquals("query shop { shop { __typename } }", FixtureQueries.shop().select(s -> { }).request().document());
    }

    @Test
    void aFieldSelectedTwiceIsSentAsSelectedLast() {
        String document = FixtureQueries.product("1").select(p -> p.tag(1).id().tag(2)).request().document();

        assertEquals("query product($id: ID!, $index: Int!) { product(id: $id) { id tag(index: $index) } }", document);
    }

    @Test
    void aMutationAlwaysSelectsItsUserErrors() throws Exception {
        Operation<?> defaults = FixtureMutations.jobRun();
        FixtureMutations.ProductCreateMutation create = FixtureMutations.productCreate()
                .input(ProductInput.builder().name("A").price(new BigDecimal("1.50")).default_(true).build())
                .select(r -> r.product(p -> p.id()));

        assertEquals("mutation jobRun { jobRun { id done } }", defaults.request().document());
        assertEquals(List.of(), defaults.userErrorFields());
        assertEquals("mutation productCreate($input: ProductInput) { productCreate(input: $input) "
                + "{ product { id } userErrors { field message code } } }", create.request().document());
        assertEquals(List.of("userErrors"), create.userErrorFields());
        // an input is written without the fields that were not set, a decimal as a string, a keyword under its own name
        assertEquals("{\"input\":{\"name\":\"A\",\"price\":\"1.50\",\"default\":true}}",
                mapper.writeValueAsString(create.request().variables()));
        assertEquals("{\"handle\":\"h\"}", mapper.writeValueAsString(ProductIdentifier.builder().handle("h").build()));
    }

    @Test
    void aOneOfInputTakesExactlyOneField() throws Exception {
        assertEquals("{\"id\":\"gid://1\"}", mapper.writeValueAsString(ProductIdentifier.builder().id("gid://1").build()));

        // None, both, and one that is only an explicit null: refused when the input is made, by the builder and by the constructor
        IllegalArgumentException none = assertThrows(IllegalArgumentException.class, () -> ProductIdentifier.builder().build());
        assertTrue(none.getMessage().contains("Exactly one field of ProductIdentifier must be set"), none.getMessage());
        assertThrows(IllegalArgumentException.class, () -> ProductIdentifier.builder().id("gid://1").handle("h").build());
        assertThrows(IllegalArgumentException.class, () -> ProductIdentifier.builder().sentAsNull("id").build());
        assertThrows(IllegalArgumentException.class, () -> ProductIdentifier.builder().handle("h").sentAsNull("id").build());
        assertThrows(IllegalArgumentException.class, () -> new ProductIdentifier(null, null, null));
        assertThrows(IllegalArgumentException.class, () -> new ProductIdentifier("gid://1", "h", null));
    }

    @Test
    void anInputFieldCanBeSentAsAnExplicitNullAndAnUnsetOneIsAbsent() throws Exception {
        // price is not set: absent. name must be on the wire with the value null
        ProductInput input = ProductInput.builder().status(ProductStatus.ACTIVE).sentAsNull("name").build();

        assertEquals("{\"status\":\"ACTIVE\",\"name\":null}", mapper.writeValueAsString(input));
        // Also with a mapper that leaves nulls out everywhere, as an application's may
        assertEquals("{\"status\":\"ACTIVE\",\"name\":null}", mapper.copy()
                .setSerializationInclusion(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL).writeValueAsString(input));
        assertEquals("{\"status\":\"ACTIVE\"}", mapper.writeValueAsString(ProductInput.builder().status(ProductStatus.ACTIVE).build()));

        // Not a field, a field that cannot be null, and a field that has a value as well
        assertThrows(IllegalArgumentException.class, () -> ProductInput.builder().sentAsNull("title"));
        assertThrows(IllegalArgumentException.class, () -> ChargeInput.builder().sentAsNull("amount"));
        assertThrows(IllegalArgumentException.class, () -> ProductInput.builder().name("A").sentAsNull("name").build());
    }

    @Test
    void aGeneratedRecordPrintsTheNamesOfItsFieldsAndNoValue() throws Exception {
        ChargeInput charge = ChargeInput.builder().amount(new BigDecimal("12.50")).idempotencyKey("s3cret-key").build();
        Product product = mapper.readValue("{\"id\":\"gid://1\",\"name\":\"Secret shirt\"}", Product.class);
        Owner unknown = mapper.readValue("{\"__typename\":\"Robot\",\"token\":\"shpat_t0ken\"}", Owner.class);

        assertEquals("ChargeInput[set: amount, idempotencyKey]", charge.toString());
        assertEquals("Product[set: id, name]", product.toString());
        assertEquals("Unknown[set: raw]", unknown.toString());
        assertFalse((charge.toString() + product + unknown).matches("(?s).*(s3cret|12\\.50|Secret shirt|shpat_t0ken).*"));
    }

    @Test
    void anArgumentThatWasSetToNullIsSentAsNull() {
        Operation.Request request = FixtureMutations.productCreate().name(null).request();

        assertEquals("mutation productCreate($name: String) { productCreate(name: $name) { userErrors { field message code } } }",
                request.document());
        assertTrue(request.variables().containsKey("name"));
    }

    @Test
    void aMutationIsReplaySafeOnlyWithAnIdempotencyKey() {
        FixtureMutations.StockAdjustMutation adjust = FixtureMutations.stockAdjust("gid://1", 3);
        assertFalse(adjust.replaySafe());
        assertFalse(adjust.idempotent(" ").replaySafe());
        assertTrue(adjust.idempotent("key-1").replaySafe());
        assertEquals("mutation stockAdjust($id: ID!, $delta: Int!, $idempotencyKey: String!) { stockAdjust(id: $id, delta: $delta) "
                + "@idempotent(key: $idempotencyKey) { userErrors { field message code } } }", adjust.request().document());
        assertEquals("key-1", adjust.request().variables().get("idempotencyKey"));

        // only a mutation whose description names the directive offers it
        assertTrue(Arrays.stream(FixtureMutations.ProductCreateMutation.class.getMethods()).noneMatch(m -> m.getName().equals("idempotent")));
        assertFalse(FixtureMutations.productCreate().replaySafe());

        // a key as an argument, and as a field of an input
        assertTrue(FixtureMutations.usageRecord("k", new BigDecimal("2")).replaySafe());
        assertFalse(FixtureMutations.usageRecord("", new BigDecimal("2")).replaySafe());
        assertEquals("2", FixtureMutations.usageRecord("k", new BigDecimal("2")).request().variables().get("amount"));
        assertTrue(FixtureMutations.charge(ChargeInput.builder().amount(BigDecimal.ONE).idempotencyKey("k").build()).replaySafe());
        assertFalse(FixtureMutations.charge(ChargeInput.builder().amount(BigDecimal.ONE).build()).replaySafe());

        assertTrue(FixtureQueries.shop().replaySafe());
    }

    @Test
    void theMutationsThatTakeAnIdempotencyKeyAreListedFromTheSchema() {
        assertEquals("idempotent", FixtureMutations.IDEMPOTENCY_DIRECTIVE);
        assertEquals("idempotencyKey", FixtureMutations.IDEMPOTENCY_KEY_ARGUMENT);
        // the one mutation whose description names the directive
        assertEquals(java.util.Set.of("stockAdjust"), FixtureMutations.IDEMPOTENCY_DIRECTIVE_FIELDS);
        // the one with the key as its own argument; a key inside an input (charge) is not an argument
        assertEquals(java.util.Set.of("usageRecord"), FixtureMutations.IDEMPOTENCY_KEY_ARGUMENT_FIELDS);
    }

    @Test
    void aConnectionOperationAsksForOnePageAtATime() {
        FixtureQueries.ProductsQuery products = FixtureQueries.products().query("x").select(p -> p.id());

        assertTrue(products.pageable());
        Operation.Request page = products.request(2, "c1");
        assertEquals("query products($query: String, $first: Int, $after: String) { products(query: $query, first: $first, after: $after) "
                + "{ nodes { id } pageInfo { hasNextPage endCursor } } }", page.document());
        assertEquals(2, page.variables().get("first"));
        assertEquals("c1", page.variables().get("after"));
        assertNull(products.request(2, null).variables().get("after"));
        // the operation itself is unchanged
        assertEquals(Map.of("query", "x"), products.request().variables());

        assertFalse(FixtureQueries.shop().pageable());
        assertThrows(IllegalStateException.class, () -> FixtureQueries.shop().request(2, null));
    }

    @Test
    void aResponseIsReadIntoRecordsWithUnknownValuesKept() throws Exception {
        JsonNode data = mapper.readTree("""
                {"product": {"__typename": "Product", "id": "1", "status": "NEW_STATUS", "return": "r", "notify": true,
                  "price": "12.50", "createdAt": "2026-01-02T03:04:05Z", "matrix": [[1, 2], [3]], "addedLater": 1,
                  "owner": {"__typename": "Robot", "id": "9"},
                  "variants": {"nodes": [{"sku": "s"}], "pageInfo": {"hasNextPage": true, "endCursor": "e"}}}}""");

        Product product = FixtureQueries.product("1").read(data, mapper);

        assertEquals("1", product.id());
        assertEquals(ProductStatus.UNKNOWN_TO_SDK, product.status());
        assertEquals("r", product.return_());
        assertEquals(true, product.notify_());
        assertEquals(new BigDecimal("12.50"), product.price());
        assertEquals(OffsetDateTime.parse("2026-01-02T03:04:05Z").toInstant(), product.createdAt().toInstant());
        assertEquals(List.of(List.of(1, 2), List.of(3)), product.matrix());
        assertNull(product.name());
        Owner.Unknown owner = assertInstanceOf(Owner.Unknown.class, product.owner());
        assertEquals("Robot", owner.typename());
        assertEquals("9", owner.raw().path("id").asText());
        assertEquals("s", product.variants().nodes().get(0).sku());
        assertEquals("e", product.variants().nextCursor());
    }

    @Test
    void anInterfaceOrUnionIsReadByItsTypeName() throws Exception {
        Owner owner = FixtureQueries.owner("1").read(mapper.readTree("{\"owner\": {\"__typename\": \"Shop\", \"id\": \"1\", \"name\": \"n\"}}"), mapper);
        Node node = FixtureQueries.node("1").read(mapper.readTree("{\"node\": {\"__typename\": \"Product\", \"id\": \"1\"}}"), mapper);
        Node unknown = FixtureQueries.node("1").read(mapper.readTree("{\"node\": {\"__typename\": \"Robot\", \"id\": \"1\"}}"), mapper);
        Node untyped = FixtureQueries.node("1").read(mapper.readTree("{\"node\": {\"id\": \"1\"}}"), mapper);
        List<Node> nodes = FixtureQueries.nodes(List.of("1", "2")).read(mapper.readTree("{\"nodes\": [{\"__typename\": \"Shop\", \"id\": \"1\"}, null]}"), mapper);

        assertEquals("n", assertInstanceOf(Shop.class, owner).name());
        assertEquals("1", assertInstanceOf(Product.class, node).id());
        assertEquals("Robot", assertInstanceOf(Node.Unknown.class, unknown).typename());
        assertNull(unknown.id());
        assertNull(assertInstanceOf(Node.Unknown.class, untyped).typename());
        assertInstanceOf(Shop.class, nodes.get(0));
        assertNull(nodes.get(1));
        // an interface that implements an interface is one in Java too
        Named named = (Shop) owner;
        Node asNode = named;
        assertEquals("1", asNode.id());
    }

    @Test
    void connectionsListsAndMissingValuesAreRead() throws Exception {
        Connection<Product> page = FixtureQueries.products().read(mapper.readTree(
                "{\"products\": {\"nodes\": [{\"id\": \"1\"}, {\"id\": \"2\"}], \"pageInfo\": {\"hasNextPage\": false, \"endCursor\": \"e\"}}}"), mapper);
        List<String> tags = FixtureQueries.tags().read(mapper.readTree("{\"tags\": [\"a\", \"b\"]}"), mapper);

        assertEquals(List.of("1", "2"), page.nodes().stream().map(Product::id).toList());
        assertNull(page.nextCursor());
        assertEquals(List.of("a", "b"), tags);
        assertEquals("query tags { tags }", FixtureQueries.tags().request().document());
        assertNull(FixtureQueries.product("1").read(mapper.readTree("{\"product\": null}"), mapper));
        assertNull(FixtureQueries.product("1").read(null, mapper));
    }

    @Test
    void whatTheSchemaDeprecatesIsDeprecatedInJava() throws Exception {
        assertTrue(Product.Selection.class.getMethod("legacyName").isAnnotationPresent(Deprecated.class));
        assertFalse(Product.Selection.class.getMethod("name").isAnnotationPresent(Deprecated.class));
        assertTrue(Product.Selection.DescriptionArguments.class.getMethod("locale", String.class).isAnnotationPresent(Deprecated.class));
        assertTrue(ProductStatus.class.getField("OLD").isAnnotationPresent(Deprecated.class));
        assertTrue(ProductInput.Builder.class.getMethod("oldName", String.class).isAnnotationPresent(Deprecated.class));
        assertTrue(FixtureQueries.class.getMethod("oldShop").isAnnotationPresent(Deprecated.class));
    }
}
