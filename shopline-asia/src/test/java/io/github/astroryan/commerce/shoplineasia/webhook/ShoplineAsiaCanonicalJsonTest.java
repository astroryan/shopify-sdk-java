package io.github.astroryan.commerce.shoplineasia.webhook;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The text that is signed: sorted keys, no whitespace, numbers and characters as SHOPLINE wrote them. */
class ShoplineAsiaCanonicalJsonTest {

    @Test
    @DisplayName("Should sort the keys of every level and drop whitespace, as the documentation's example")
    void sortsKeysAtEveryLevel() {
        String canonical = ShoplineAsiaCanonicalJson.of("""
            {
              "b": 1,
              "c": { "c": 1, "b": 2, "a": 3 },
              "a": 3
            }
            """);

        assertThat(canonical).isEqualTo("{\"a\":3,\"b\":1,\"c\":{\"a\":3,\"b\":2,\"c\":1}}");
    }

    @Test
    @DisplayName("Should keep the order of array elements and sort the objects inside them")
    void keepsArrayOrder() {
        assertThat(ShoplineAsiaCanonicalJson.of("[3, 1, {\"z\": [], \"y\": {}}, [2, 1]]"))
            .isEqualTo("[3,1,{\"y\":{},\"z\":[]},[2,1]]");
    }

    // Corrected by the review of 2026-12-09: this test held that 10.0 stays 10.0, which is not what the
    // documented receiver (JSON.parse, then JSON.stringify) computes
    @Test
    @DisplayName("Should write a number as JavaScript writes the number it parsed: 10.0 is 10")
    void writesNumbersAsJavaScriptDoes() {
        assertThat(ShoplineAsiaCanonicalJson.of("{\"quantity\": 10}")).isEqualTo("{\"quantity\":10}");
        assertThat(ShoplineAsiaCanonicalJson.of("{\"quantity\": 10.0}")).isEqualTo("{\"quantity\":10}");
        assertThat(ShoplineAsiaCanonicalJson.of("[-0.50, 1e3, 1.5E-7, 12345678901234567890123, 0, -0, 0.0, 1E0]"))
            .isEqualTo("[-0.5,1000,1.5e-7,1.2345678901234568e+22,0,0,0,1]");
    }

    @Test
    @DisplayName("Should spell numbers as Number.prototype.toString does, at the edges of its notations")
    void spellsNumbersLikeJavaScript() {
        // Each pair: a JSON number, and what String(JSON.parse(text)) is in JavaScript
        String[][] cases = {
            {"123.456", "123.456"}, {"0.1", "0.1"}, {"100", "100"}, {"1.10", "1.1"}, {"-12.50", "-12.5"},
            {"0.000001", "0.000001"}, {"0.0000001", "1e-7"}, {"1.5e-10", "1.5e-10"},
            {"100000000000000000000", "100000000000000000000"}, {"1e21", "1e+21"}, {"1.5e300", "1.5e+300"},
            {"9007199254740993", "9007199254740992"}, {"0.30000000000000004", "0.30000000000000004"},
            {"4.35", "4.35"}, {"5e-324", "5e-324"}, {"1.7976931348623157e308", "1.7976931348623157e+308"},
            {"19.99", "19.99"}, {"2e-7", "2e-7"}, {"123456789012345680000", "123456789012345680000"}};
        for (String[] numbers : cases) {
            assertThat(ShoplineAsiaCanonicalJson.of(numbers[0])).as(numbers[0]).isEqualTo(numbers[1]);
        }
    }

    @Test
    @DisplayName("Should write <, > and & literally, also when they arrived as \\u003c, \\u003e and \\u0026")
    void writesHtmlCharactersLiterally() {
        assertThat(ShoplineAsiaCanonicalJson.of("{\"note\": \"a < b && c > d\"}"))
            .isEqualTo("{\"note\":\"a < b && c > d\"}");
        assertThat(ShoplineAsiaCanonicalJson.of("{\"note\": \"a \\u003c b \\u0026\\u0026 c \\u003e d\"}"))
            .isEqualTo("{\"note\":\"a < b && c > d\"}");
    }

    @Test
    @DisplayName("Should escape only what JSON.stringify escapes: quote, backslash and control characters")
    void escapesAsJavaScriptDoes() {
        assertThat(ShoplineAsiaCanonicalJson.of("[\"say \\\"hi\\\"\", \"a\\\\b\", \"line\\nbreak\\ttab\", \"\\u0001\", \"a\\/b\"]"))
            .isEqualTo("[\"say \\\"hi\\\"\",\"a\\\\b\",\"line\\nbreak\\ttab\",\"\\u0001\",\"a/b\"]");
        // Text outside ASCII is never escaped, however it arrived
        assertThat(ShoplineAsiaCanonicalJson.of("{\"title\": \"加購品 \\u52a0 😀 \\ud83d\\ude00\"}"))
            .isEqualTo("{\"title\":\"加購品 加 😀 😀\"}");
    }

    @Test
    @DisplayName("Should keep true, false and null")
    void keepsLiterals() {
        assertThat(ShoplineAsiaCanonicalJson.of("{\"b\": null, \"a\": true, \"c\": false}"))
            .isEqualTo("{\"a\":true,\"b\":null,\"c\":false}");
    }

    // Corrected by the review of 2026-12-09: a repeated key used to keep its last value, as JavaScript
    // does, while a consumer of the same bytes could read the first
    @Test
    @DisplayName("Should refuse a key that occurs twice in one object, however it is spelled and at any depth")
    void refusesDuplicateKeys() {
        for (String text : new String[] {
            "{\"a\": true, \"a\": 1}",
            "{\"token\": \"genuine\", \"b\": 2, \"token\": \"forged\"}",
            "{\"resource\": {\"token\": \"x\", \"token\": \"x\"}}",
            "[{\"a\": 1, \"a\": 1}]",
            // The same key, once with an escape
            "{\"a\": 1, \"\\u0061\": 2}"}) {
            assertThatThrownBy(() -> ShoplineAsiaCanonicalJson.of(text))
                .as(text)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("twice");
        }
        // The same key in two objects is no repetition
        assertThat(ShoplineAsiaCanonicalJson.of("{\"a\": {\"a\": 1}, \"b\": [{\"a\": 2}, {\"a\": 3}]}"))
            .isEqualTo("{\"a\":{\"a\":1},\"b\":[{\"a\":2},{\"a\":3}]}");
    }

    @Test
    @DisplayName("Should sort keys by UTF-16 code unit, as JavaScript sorts strings")
    void sortsLikeJavaScript() {
        assertThat(ShoplineAsiaCanonicalJson.of("{\"b\":1,\"B\":2,\"_id\":3,\"a1\":4,\"a\":5,\"é\":6}"))
            .isEqualTo("{\"B\":2,\"_id\":3,\"a\":5,\"a1\":4,\"b\":1,\"é\":6}");
    }

    @Test
    @DisplayName("Should put keys that are array indexes first and in the order of their numbers, as a JavaScript object does")
    void ordersIntegerLikeKeysNumerically() {
        // Object.keys({"10":1,"9":2,"b":3,"1":4,"a":5,"01":6,"-1":7,"1.5":8}) after any fill order
        assertThat(ShoplineAsiaCanonicalJson.of("{\"10\":1,\"9\":2,\"b\":3,\"1\":4,\"a\":5,\"01\":6,\"-1\":7,\"1.5\":8}"))
            .isEqualTo("{\"1\":4,\"9\":2,\"10\":1,\"-1\":7,\"01\":6,\"1.5\":8,\"a\":5,\"b\":3}");
        // 4294967294 is the last array index; 4294967295 is an ordinary key
        assertThat(ShoplineAsiaCanonicalJson.of("{\"4294967295\":1,\"4294967294\":2,\"5\":3}"))
            .isEqualTo("{\"5\":3,\"4294967294\":2,\"4294967295\":1}");
    }

    @Test
    @DisplayName("Should refuse a number that is not JSON or is beyond a JavaScript number")
    void refusesMalformedNumbers() {
        for (String text : new String[] {"01", "1.", ".5", "+1", "1e", "--1", "1e999", "-", "1.2.3", "0x10"}) {
            assertThatThrownBy(() -> ShoplineAsiaCanonicalJson.of(text))
                .as(text)
                .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    @DisplayName("Should refuse text that is not one JSON value")
    void refusesMalformedText() {
        for (String text : new String[] {"", "{", "{\"a\":1,}", "{\"a\" 1}", "[1 2]", "{a:1}", "\"open", "{} x", "nul",
            "\"\\x\"", "\"\\u12\""}) {
            assertThatThrownBy(() -> ShoplineAsiaCanonicalJson.of(text))
                .as(text)
                .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    @DisplayName("Should refuse nesting deep enough to exhaust the stack")
    void refusesDeepNesting() {
        String deep = "[".repeat(100_000) + "]".repeat(100_000);

        assertThatThrownBy(() -> ShoplineAsiaCanonicalJson.of(deep))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("nesting");
    }
}
