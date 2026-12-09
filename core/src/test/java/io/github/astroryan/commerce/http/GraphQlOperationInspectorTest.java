package io.github.astroryan.commerce.http;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Whether a GraphQL request may be sent a second time is read from its document:
 * the operation type and Shopify's idempotency key.
 */
class GraphQlOperationInspectorTest {

    /** A schema in which one mutation documents the directive and one has the key as an argument. */
    private static final GraphQlIdempotency RULES = new GraphQlIdempotency(
        "idempotent", Set.of("inventoryAdjustQuantities"), "idempotencyKey", Set.of("appUsageRecordCreate"));

    private static final String KEYED = "mutation { inventoryAdjustQuantities(input: {}) @idempotent(key: \"key-1\") { userErrors { message } } }";
    private static final String UNKEYED = "mutation { productCreate(product: {title: \"T\"}) { product { id } } }";
    private static final Map<String, String> LINE_ENDINGS = Map.of("LF", "\n", "CR", "\r", "CRLF", "\r\n");

    private static boolean replaySafe(String document, Map<String, Object> variables) {
        return GraphQlOperationInspector.replaySafety(document, variables, RULES) == ReplaySafety.SAFE;
    }

    @Test
    @DisplayName("A comment ends at a line feed, a carriage return or both, before and inside a mutation")
    void commentsEndWithEveryLineTerminator() {
        LINE_ENDINGS.forEach((name, eol) -> {
            // The finding: a comment ended by a bare carriage return hid the mutation after it
            assertThat(replaySafe("# a comment" + eol + UNKEYED, null)).as(name).isFalse();
            assertThat(GraphQlOperationInspector.isMutation("# a comment" + eol + UNKEYED)).as(name).isTrue();
            assertThat(replaySafe("query { shop { name } } # done" + eol + UNKEYED, null)).as(name).isFalse();
            assertThat(replaySafe("mutation {" + eol + "# a comment" + eol + "productCreate(product: {title: \"T\"})"
                + eol + "{ product { id } }" + eol + "}", null)).as(name).isFalse();
            // A key that stands in a comment is no key, and the selection after the comment is still read
            assertThat(replaySafe("mutation { inventoryAdjustQuantities(input: {}) # @idempotent(key: \"key-1\")" + eol
                + "{ userErrors { message } } }", null)).as(name).isFalse();
            assertThat(replaySafe("mutation { inventoryAdjustQuantities(input: {}) @idempotent(key: \"key-1\") # {" + eol
                + "{ userErrors { message } } b: productCreate(product: {}) { product { id } } }", null)).as(name).isFalse();
            // The control: the line ending itself does not make a keyed mutation unsafe
            assertThat(replaySafe("# a comment" + eol + KEYED + eol, null)).as(name).isTrue();
            assertThat(replaySafe("# a comment" + eol + "query { shop { name } }", null)).as(name).isTrue();
            assertThat(GraphQlOperationInspector.isMutation("# mutation { a }" + eol + "query { shop { name } }")).as(name).isFalse();
        });
        // A comment at the end of the document needs no line terminator
        assertThat(replaySafe(KEYED + " # the end", null)).isTrue();
        assertThat(replaySafe(UNKEYED + " # @idempotent(key: \"key-1\")", null)).isFalse();
    }

    @Test
    @DisplayName("A comment may stand between any two tokens, with every line ending")
    void commentsAtEveryPosition() {
        List<String> keyed = List.of("mutation", "m", "(", "$", "k", ":", "String", "!", ")", "{", "a", ":",
            "inventoryAdjustQuantities", "(", "input", ":", "{", "name", ":", "\"available\"", "}", ")",
            "@", "idempotent", "(", "key", ":", "$", "k", ")", "{", "userErrors", "{", "message", "}", "}", "}");
        List<String> unkeyed = List.of("mutation", "m", "(", "$", "k", ":", "String", "!", ")", "{", "a", ":",
            "productCreate", "(", "product", ":", "{", "title", ":", "\"T\"", "}", ")",
            "{", "product", "{", "id", "}", "}", "}");
        Map<String, Object> variables = Map.of("k", "key-1");
        LINE_ENDINGS.forEach((name, eol) -> {
            String comment = " # mutation { x } @idempotent(key: \"c\") idempotencyKey: \"c\" \"\"\" { ( [" + eol;
            assertThat(replaySafe(comment + String.join(comment, keyed) + comment, variables)).as(name).isTrue();
            assertThat(replaySafe(comment + String.join(comment, unkeyed) + comment, variables)).as(name).isFalse();
            // One comment at one position at a time
            for (int at = 0; at <= unkeyed.size(); at++) {
                List<String> tokens = new ArrayList<>(unkeyed);
                tokens.add(at, comment);
                assertThat(replaySafe(String.join(" ", tokens), variables)).as(name + " at " + at).isFalse();
                assertThat(GraphQlOperationInspector.isMutation(String.join(" ", tokens))).as(name + " at " + at).isTrue();
            }
            for (int at = 0; at <= keyed.size(); at++) {
                List<String> tokens = new ArrayList<>(keyed);
                tokens.add(at, comment);
                assertThat(replaySafe(String.join(" ", tokens), variables)).as(name + " at " + at).isTrue();
            }
        });
    }

    @Test
    @DisplayName("What stands in a string or a block string is text: '#', braces and the name of the key")
    void stringsAndBlockStrings() {
        String create = "mutation { productCreate(product: {title: %s}) { product { id } } }";
        String adjust = "mutation { inventoryAdjustQuantities(input: {reason: %s}) @idempotent(key: \"key-1\") { userErrors { message } } }";
        String[] texts = {
            "\"# no comment\"",
            "\"}) @idempotent(key: \\\"k\\\") { a } } #\"",
            "\"idempotencyKey: \\\"k\\\"\"",
            "\"\\\\\"",
            "\"\\u0022 \\\" \\\\ \\/ \\b \\f \\n \\r \\t\"",
            "\"\"",
            "\"\"\"\"\"\"",
            "\"\"\"# no comment\"\"\"",
            "\"\"\" }) @idempotent(key: \"k\") { a } } \"\"\"",
            "\"\"\" \\\"\"\" }) @idempotent(key: \"k\") { \"\"\"",
            "\"\"\" a \"quoted\" word and \"\" two quotes \"\"\"",
            "\"\"\"line one\nline two\rline three\r\n# line four\"\"\"",
            "\"\"\" a backslash \\ and \\n are text here \"\"\""};
        for (String text : texts) {
            // An ordinary create stays unsafe whatever its text says, and the keyed mutation stays readable
            assertThat(replaySafe(create.formatted(text), null)).as(text).isFalse();
            assertThat(replaySafe(adjust.formatted(text), null)).as(text).isTrue();
        }
        // The key itself as a block string and with escapes
        String key = "mutation { inventoryAdjustQuantities(input: {}) @idempotent(key: %s) { userErrors { message } } }";
        assertThat(replaySafe(key.formatted("\"\"\"key-1\"\"\""), null)).isTrue();
        assertThat(replaySafe(key.formatted("\"\\u006bey\""), null)).isTrue();
        assertThat(replaySafe(key.formatted("\"\"\" \n\t \"\"\""), null)).isFalse();
        assertThat(replaySafe(key.formatted("\"\\u0020\\t\\u00a0\\u200B\\uFEFF\""), null)).isFalse();
        assertThat(replaySafe(key.formatted("\"\u3000\u2028\""), null)).isFalse();
    }

    @Test
    @DisplayName("Every construct of the grammar of an executable document is read")
    void grammarOfAnExecutableDocument() {
        String everything = "\uFEFF,,query Q($a: [Int!]! = [1, 2], $b: In = {x: 1.5e-3, y: -0, z: null, w: ENUM, v: true, u: 0.0E+1, t: -12} @d(a: 1), $c: T)"
            + " @live(x: [[\"a\"], []]) {,a: b(c: $a, d: \"s\", e: \"\"\"block \\\"\"\" \"\"\", f: {g: [$b, {h: $c}]}) @include(if: $b)"
            + " { ... on T @x { y } ...F ... { z } ... @x { z } on fragment query mutation subscription true null }\t}\r\n"
            + "fragment F on T @y { q(first: 10) }\nsubscription { s }\n{ anonymous }";
        assertThat(replaySafe(everything, null)).isTrue();
        assertThat(GraphQlOperationInspector.isMutation(everything)).isFalse();
        // The same constructs around a keyed mutation and around an unkeyed one
        assertThat(replaySafe(everything.replace("subscription { s }", KEYED), null)).isTrue();
        assertThat(replaySafe(everything.replace("subscription { s }", UNKEYED), null)).isFalse();
        // A mutation named like a keyword, with variable definitions and directives of its own
        assertThat(replaySafe("mutation mutation($k: String! = \"d\" @x) @y { inventoryAdjustQuantities(input: {}) @skip(if: false) "
            + "@idempotent(key: $k) @z { userErrors { message } } }", Map.of("k", "key-1"))).isTrue();
    }

    @Test
    @DisplayName("A document the grammar does not allow is never safe, wherever its fault is")
    void invalidDocuments() {
        String field = "inventoryAdjustQuantities(input: {}) @idempotent(key: \"key-1\") { userErrors { message } }";
        List<String> invalid = new ArrayList<>(List.of(
            // input left over after the last definition
            KEYED + " }", KEYED + " 12", KEYED + " \"text\"", KEYED + " $", KEYED + " )", KEYED + " name", KEYED + " ...",
            KEYED + " @d", KEYED + " :", KEYED + " !", KEYED + " =", KEYED + " |", KEYED + " &", KEYED + " .", KEYED + " ..",
            // the end of the input inside a construct
            "mutation { " + field, "mutation { " + field.replace("{ message } }", "{ message }"), "mutation {",
            "mutation", "mutation m(", "mutation m($k", "mutation m($k:", "mutation m($k: String", "mutation m($k: [String",
            "mutation { inventoryAdjustQuantities(", "mutation { inventoryAdjustQuantities(input", "mutation { inventoryAdjustQuantities(input:",
            "mutation { inventoryAdjustQuantities(input: {}) @", "mutation { inventoryAdjustQuantities(input: {}) @idempotent(key: \"key-1\"",
            "mutation { " + field + " } \"an open string", "mutation { " + field + " } \"\"\"an open block string\"\"",
            "mutation { a: " + field.replace("\"key-1\"", "\"key-1") + " }",
            "mutation { " + field + " ...", "mutation { " + field + " ... on", "fragment", "fragment F", "fragment F on", "fragment F on T",
            // tokens the lexical grammar does not have
            "mutation { " + field.replace("{}", "{a: 01}") + " }", "mutation { " + field.replace("{}", "{a: 1.}") + " }",
            "mutation { " + field.replace("{}", "{a: .5}") + " }", "mutation { " + field.replace("{}", "{a: 1e}") + " }",
            "mutation { " + field.replace("{}", "{a: 0x1F}") + " }", "mutation { " + field.replace("{}", "{a: 1a}") + " }",
            "mutation { " + field.replace("{}", "{a: --1}") + " }", "mutation { " + field.replace("{}", "{a: +1}") + " }",
            "mutation { " + field.replace("{}", "{a: 1.5.2}") + " }", "mutation { " + field.replace("{}", "{a: 1_000}") + " }",
            "mutation { " + field.replace("{}", "{a: -}") + " }", "mutation { " + field.replace("{}", "{a: 1e+}") + " }",
            "mutation { " + field.replace("{}", "{a: \"\\q\"}") + " }", "mutation { " + field.replace("{}", "{a: \"\\u12G4\"}") + " }",
            "mutation { " + field.replace("{}", "{a: \"\\u{1F600}\"}") + " }", "mutation { " + field.replace("{}", "{a: \"\\u12\"}") + " }",
            "mutation { " + field.replace("{}", "{a: \"line\nbreak\"}") + " }", "mutation { " + field.replace("{}", "{a: \"line\rbreak\"}") + " }",
            "mutation { " + field.replace("{}", "{a: 'single'}") + " }", "mutation { " + field.replace("{}", "{a: \"tab\u0001\"}") + " }",
            "mutation { " + field + " } # a control character \u0007 in a comment",
            "mutation { " + field + " ; }", "mutation { " + field + " % }", "mutation { " + field + " ? }", "mutation { " + field + " \\ }",
            "mutation { " + field + " * }", "mutation { " + field + " < }", "mutation { " + field + " é }", "mutation { " + field + " ~ }",
            "mutation { " + field + " \uD83D }", "mutation { " + field + " } # half a pair \uDE00",
            // tokens at a place the syntactic grammar does not allow
            "mutation { }", "mutation m() { " + field + " }", "mutation { inventoryAdjustQuantities() @idempotent(key: \"key-1\") { userErrors { message } } }",
            "mutation { inventoryAdjustQuantities(input: {}) @idempotent() { userErrors { message } } }",
            "mutation { " + field.replace("{ userErrors { message } }", "{ }") + " }",
            "mutation { inventoryAdjustQuantities(input: $) @idempotent(key: \"key-1\") { userErrors { message } } }",
            "mutation m($k: String = $other) { " + field + " }", "mutation m($k: String @d(a: $other)) { " + field + " }",
            "mutation m($k String) { " + field + " }", "mutation m(k: String) { " + field + " }", "mutation m($k: [String) { " + field + " }",
            "mutation m($k: String!!) { " + field + " }", "mutation m($k: !) { " + field + " }",
            "mutation m { " + field + " } extra { a }", "mutation m n { " + field + " }",
            "mutation { " + field + " : }", "mutation { a: b: " + field + " }", "mutation { a: " + field + " ...on }",
            "mutation { inventoryAdjustQuantities(input: {}, input: {}) @idempotent(key: \"key-1\") { userErrors { message } } }",
            "mutation { inventoryAdjustQuantities(input: {}) @idempotent(key: \"key-1\", key: \"key-1\") { userErrors { message } } }",
            "mutation { inventoryAdjustQuantities(input: {a}) @idempotent(key: \"key-1\") { userErrors { message } } }",
            "mutation { inventoryAdjustQuantities(input: [1) @idempotent(key: \"key-1\") { userErrors { message } } }",
            "mutation { inventoryAdjustQuantities(input: {}) @idempotent(key = \"key-1\") { userErrors { message } } }",
            "mutation { inventoryAdjustQuantities(input: {}) @ (key: \"key-1\") { userErrors { message } } }",
            KEYED + " fragment on on T { a }", KEYED + " fragment F T { a }", KEYED + " fragment F on T",
            // definitions that are not executable, and a description, which an executable definition has not
            KEYED + " type Shop { name: String }", KEYED + " schema { query: Q }", KEYED + " extend type Shop { a: Int }",
            KEYED + " scalar Date", KEYED + " directive @d on FIELD", KEYED + " enum E { A }", KEYED + " input I { a: Int }",
            KEYED + " union U = A | B", KEYED + " interface I { a: Int }", "\"a description\" " + KEYED, "\"\"\"a description\"\"\" " + KEYED));
        // characters that are white space to Java or to Unicode and not to the grammar, between two tokens
        for (char c : new char[] {'\u0000', '\u000B', '\f', '\u001C', '\u001D', '\u001E', '\u001F', '\u0085', '\u00A0',
            '\u1680', '\u2000', '\u2028', '\u2029', '\u202F', '\u205F', '\u3000', '\u200B'}) {
            invalid.add("mutation {" + c + field + " }");
            invalid.add(KEYED + c);
            invalid.add(c + KEYED);
        }
        // nested deeper than the inspector follows
        invalid.add("mutation { " + field + " a" + " { a".repeat(300) + " }".repeat(300) + " }");
        invalid.add("mutation { " + field.replace("{}", "[".repeat(100_000)) + " }");
        invalid.add("{ a".repeat(100_000));

        for (String document : invalid) {
            assertThat(replaySafe(document, null)).as(document.length() > 300 ? document.substring(0, 300) : document).isFalse();
            assertThat(GraphQlOperationInspector.isMutation(document)).as(document.length() > 300 ? document.substring(0, 300) : document).isTrue();
        }
        // The control: the document these were made from is safe
        assertThat(replaySafe(KEYED, null)).isTrue();
        assertThat(replaySafe("mutation { " + field + " }", null)).isTrue();
    }

    @Test
    @DisplayName("A key counts only on a root field the schema names for that form of key")
    void onlyFieldsTheSchemaNames() {
        // The directive on a mutation that does not document it
        assertThat(replaySafe("mutation { productCreate(product: {title: \"T\"}) @idempotent(key: \"key-1\") { product { id } } }", null)).isFalse();
        // The argument on a mutation that has none of that name
        assertThat(replaySafe("mutation { productCreate(product: {title: \"T\"}, idempotencyKey: \"key-1\") { product { id } } }", null)).isFalse();
        // Each form on the field of the other
        assertThat(replaySafe("mutation { appUsageRecordCreate(description: \"d\") @idempotent(key: \"key-1\") { appUsageRecord { id } } }", null)).isFalse();
        assertThat(replaySafe("mutation { inventoryAdjustQuantities(input: {}, idempotencyKey: \"key-1\") { userErrors { message } } }", null)).isFalse();
        // An alias that is a listed name on a field that is not
        assertThat(replaySafe("mutation { inventoryAdjustQuantities: productCreate(product: {}) @idempotent(key: \"key-1\") { product { id } } }", null)).isFalse();
        // The directive twice
        assertThat(replaySafe("mutation { inventoryAdjustQuantities(input: {}) @idempotent(key: \"key-1\") @idempotent(key: \"key-2\") "
            + "{ userErrors { message } } }", null)).isFalse();
        // A key inside an input object is not read
        assertThat(replaySafe("mutation { appUsageRecordCreate(input: {idempotencyKey: \"key-1\"}) { appUsageRecord { id } } }", null)).isFalse();
        // Without a list of the schema no mutation is safe
        for (GraphQlIdempotency none : new GraphQlIdempotency[] {null, GraphQlIdempotency.NONE,
            new GraphQlIdempotency("idempotent", Set.of(), "idempotencyKey", null)}) {
            assertThat(GraphQlOperationInspector.replaySafety(KEYED, null, none)).isEqualTo(ReplaySafety.UNSAFE);
            assertThat(GraphQlOperationInspector.replaySafety("{ shop { name } }", null, none)).isEqualTo(ReplaySafety.SAFE);
        }
        assertThat(replaySafe(KEYED, null)).isTrue();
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
