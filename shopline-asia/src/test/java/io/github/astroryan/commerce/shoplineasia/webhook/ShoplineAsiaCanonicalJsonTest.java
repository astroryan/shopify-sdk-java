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

    @Test
    @DisplayName("Should copy a number as it was written: 10 stays 10 and 10.0 stays 10.0")
    void copiesNumberText() {
        assertThat(ShoplineAsiaCanonicalJson.of("{\"quantity\": 10}")).isEqualTo("{\"quantity\":10}");
        assertThat(ShoplineAsiaCanonicalJson.of("{\"quantity\": 10.0}")).isEqualTo("{\"quantity\":10.0}");
        assertThat(ShoplineAsiaCanonicalJson.of("[-0.50, 1e3, 1.5E-7, 12345678901234567890123, 0]"))
            .isEqualTo("[-0.50,1e3,1.5E-7,12345678901234567890123,0]");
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
    @DisplayName("Should keep true, false and null, and the last value of a repeated key")
    void keepsLiterals() {
        assertThat(ShoplineAsiaCanonicalJson.of("{\"b\": null, \"a\": true, \"c\": false, \"a\": 1}"))
            .isEqualTo("{\"a\":1,\"b\":null,\"c\":false}");
    }

    @Test
    @DisplayName("Should sort keys by UTF-16 code unit, as JavaScript sorts strings")
    void sortsLikeJavaScript() {
        assertThat(ShoplineAsiaCanonicalJson.of("{\"b\":1,\"B\":2,\"_id\":3,\"a1\":4,\"a\":5,\"é\":6}"))
            .isEqualTo("{\"B\":2,\"_id\":3,\"a\":5,\"a1\":4,\"b\":1,\"é\":6}");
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
