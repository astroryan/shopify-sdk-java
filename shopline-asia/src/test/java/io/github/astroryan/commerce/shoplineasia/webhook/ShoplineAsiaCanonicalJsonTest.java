package io.github.astroryan.commerce.shoplineasia.webhook;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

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

    // Re-review of 2026-12-10: only the nearest decimal of each length was tried, which is not always the one
    // JavaScript writes next to a power of two
    @Test
    @DisplayName("Should write every number of the fixture as the JavaScript engine that produced the fixture wrote it")
    void writesNumbersAsAJavaScriptEngineDoes() throws Exception {
        List<String> lines;
        try (InputStream fixture = getClass().getResourceAsStream("/webhook/javascript-numbers.tsv")) {
            lines = new String(fixture.readAllBytes(), StandardCharsets.UTF_8).lines().filter(line -> !line.startsWith("#")).toList();
        }
        assertThat(lines).hasSizeGreaterThan(2_500);

        int subnormal = 0;
        int beyondExactIntegers = 0;
        for (String line : lines) {
            String[] parts = line.split("\t");
            double number = Double.longBitsToDouble(Long.parseUnsignedLong(parts[0], 16));
            String javaScript = parts[1];
            subnormal += number != 0 && Math.abs(number) < Double.MIN_NORMAL ? 1 : 0;
            beyondExactIntegers += Math.abs(number) > 0x1p53 ? 1 : 0;

            // From the number itself
            assertThat(ShoplineAsiaCanonicalJson.javaScriptNumber(number)).as("bits %s", parts[0]).isEqualTo(javaScript);
            // From JSON texts of the same number: JavaScript's own, Java's, 18 significant digits, and every digit it has
            assertThat(ShoplineAsiaCanonicalJson.of(javaScript)).as("its own text %s", javaScript).isEqualTo(javaScript);
            assertThat(ShoplineAsiaCanonicalJson.of(Double.toString(number))).as("Java's text of %s", javaScript).isEqualTo(javaScript);
            assertThat(ShoplineAsiaCanonicalJson.of(String.format(Locale.ROOT, "%.17e", number))).as("18 digits of %s", javaScript)
                .isEqualTo(javaScript);
            assertThat(ShoplineAsiaCanonicalJson.of(new BigDecimal(number).toPlainString())).as("all digits of %s", javaScript)
                .isEqualTo(javaScript);
        }
        // The fixture has what the finding asks for
        assertThat(subnormal).isGreaterThan(30);
        assertThat(beyondExactIntegers).isGreaterThan(500);
        assertThat(lines).contains("3e70000000000000\t5.960464477539063e-8", "0000000000000001\t5e-324", "8000000000000000\t0",
            "444b1ae4d6e2ef50\t1e+21", "3e7ad7f29abcaf48\t1e-7", "3eb0c6f7a0b5ed8d\t0.000001", "4340000000000001\t9007199254740994");
    }

    @Test
    @DisplayName("Should write 2^-24 with the 16 digits JavaScript writes, not the 17 of its exact value")
    void writesTheNumberOfTheReview() {
        assertThat(ShoplineAsiaCanonicalJson.javaScriptNumber(0x1p-24)).isEqualTo("5.960464477539063e-8");
        assertThat(ShoplineAsiaCanonicalJson.of("5.9604644775390625e-8")).isEqualTo("5.960464477539063e-8");
        assertThat(ShoplineAsiaCanonicalJson.of("[0.000000059604644775390625]")).isEqualTo("[5.960464477539063e-8]");
        // Its neighbours on both sides are in the fixture of writesNumbersAsAJavaScriptEngineDoes
    }

    @Test
    @DisplayName("Should refuse a number that JavaScript reads as Infinity, and read one too small as zero")
    void decidesNumbersBeyondTheRange() {
        // JSON.stringify(JSON.parse("1e400")) is "null": the signature would cover null where the body has a number
        for (String text : new String[] {"1e400", "-1e400", "1.7976931348623159e308", "[1, 2e308]", "{\"a\": 1e999999999999}",
            "1" + "0".repeat(400)}) {
            assertThatThrownBy(() -> ShoplineAsiaCanonicalJson.of(text)).as(text)
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("beyond the range");
        }
        // The largest number, and one that still rounds to it
        assertThat(ShoplineAsiaCanonicalJson.of("1.7976931348623157e308")).isEqualTo("1.7976931348623157e+308");
        assertThat(ShoplineAsiaCanonicalJson.of("1.7976931348623158e308")).isEqualTo("1.7976931348623157e+308");
        assertThat(ShoplineAsiaCanonicalJson.of("[1e-400, -1e-400, 1e-999999999999, 0e999]")).isEqualTo("[0,0,0,0]");
    }

    @Test
    @DisplayName("Should read a number of very many digits without reading its digits more than once")
    void readsALongNumber() {
        assertThat(org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(10),
            () -> ShoplineAsiaCanonicalJson.of("0." + "1".repeat(200_000)))).isEqualTo("0.1111111111111111");
        assertThat(org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(10),
            () -> ShoplineAsiaCanonicalJson.of("1" + "0".repeat(200_000) + "e-200000"))).isEqualTo("1");
    }

    // Re-review of 2026-12-10: a control character was read as it stood and then escaped, and an escape was
    // read by a parser that takes a sign and the digits of any script
    @Test
    @DisplayName("Should refuse a string that RFC 8259 does not allow: a bare control character, an escape that is not four hexadecimal digits")
    void refusesStringsOutsideTheGrammar() {
        List<String> refused = new ArrayList<>();
        for (char control = 0; control < 0x20; control++) {
            refused.add("\"a" + control + "b\"");
            refused.add("{\"key" + control + "\": 1}");
        }
        refused.addAll(List.of("\"\\u+041\"", "\"\\u-041\"", "\"\\u 041\"", "\"\\u00G1\"", "\"\\u004\"", "\"\\u१२३४\"",
            "\"\\uＡＢＣＤ\"", "\"\\u00a\"", "\"\\U0041\"", "\"\\u\"", "\"\\u{41}\"", "\"\\a\"", "\"\\'\"", "\"\\0\"", "\"\\v\"",
            "\"\\\"", "\"\\", "'single'", "\"line\nbreak\"", "\"tab\tin a string\""));

        for (String text : refused) {
            assertThatThrownBy(() -> ShoplineAsiaCanonicalJson.of(text)).as(text).isInstanceOf(IllegalArgumentException.class);
        }
        // The same characters as escapes are JSON, and are written as JSON.stringify writes them
        assertThat(ShoplineAsiaCanonicalJson.of("\"a\\u0000b\\u001f\\n\\u000a\\u0009\\u007f\\u00e9\\u00E9\\uD83D\\uDE00\\ud800\""))
            .isEqualTo("\"a\\u0000b\\u001f\\n\\n\\t\u007féé%s\\ud800\"".formatted("\uD83D\uDE00"));
        // A character from U+0020 on stands for itself, also the two JavaScript once took for line ends
        assertThat(ShoplineAsiaCanonicalJson.of("\" \u007f\u0080\u2028\u2029\uFEFF\"")).isEqualTo("\" \u007f\u0080\u2028\u2029\uFEFF\"");
    }

    @Test
    @DisplayName("Should refuse every text outside the grammar of RFC 8259 and read every form inside it")
    void followsTheGrammarOfJson() {
        String[] outside = {
            // white space that is none in JSON, before, between and after
            "\u00A0{}", "{}\u00A0", "\f[]", "[1,\u000B2]", "\uFEFF{}", "{}\uFEFF", "[1,\u20282]", "\u3000null",
            // literals
            "True", "FALSE", "Null", "nul", "truee", "nulll", "undefined", "NaN", "Infinity", "-Infinity", "tru e",
            // numbers
            "01", "-01", "00", "1.", ".5", "-.5", "+1", "1e", "1e+", "1E-", "--1", "-", "1.2.3", "0x10", "1_000", "1,000", "0b1",
            "1.e3", "1 2", "1e1.5", "0.", "-", "- 1", "１２",
            // structure
            "", " ", "{", "}", "[", "]", "{\"a\":1,}", "[1,]", "[,1]", "{,}", "{\"a\" 1}", "{\"a\":}", "{:1}", "{\"a\":1 \"b\":2}",
            "[1 2]", "{a:1}", "{'a':1}", "{1:1}", "{null:1}", "[1]]", "{}}", "{} x", "[] []", "{\"a\":1}{\"b\":2}", "[1;2]",
            "{\"a\"=1}", "(1)", "[1,2", "{\"a\":[}", "[{]", "// comment\n1", "/* c */ 1", "1 // c", "# c\n1"};
        for (String text : outside) {
            assertThatThrownBy(() -> ShoplineAsiaCanonicalJson.of(text)).as(text).isInstanceOf(IllegalArgumentException.class);
        }

        Map<String, String> inside = Map.ofEntries(
            Map.entry(" \t\n\r{ \t\n\r\"b\" \t\n\r: \t\n\r[ \t\n\r1 \t\n\r, \t\n\rtrue \t\n\r] \t\n\r, \t\n\r\"a\" : null } \t\n\r",
                "{\"a\":null,\"b\":[1,true]}"),
            Map.entry("[]", "[]"), Map.entry("{}", "{}"), Map.entry("[[],{},[{}],{\"a\":[]}]", "[[],{},[{}],{\"a\":[]}]"),
            Map.entry("null", "null"), Map.entry("true", "true"), Map.entry("false", "false"), Map.entry("\"\"", "\"\""),
            Map.entry("0", "0"), Map.entry("-0", "0"), Map.entry("-0.0", "0"), Map.entry("-0e5", "0"), Map.entry("1E+2", "100"),
            Map.entry("1e-2", "0.01"), Map.entry("0.5", "0.5"), Map.entry("-1.5e+3", "-1500"), Map.entry("0e0", "0"),
            Map.entry("120.00E-1", "12"), Map.entry("9", "9"), Map.entry("10", "10"),
            Map.entry("\"\\\"\\\\\\/\\b\\f\\n\\r\\t\"", "\"\\\"\\\\/\\b\\f\\n\\r\\t\""),
            Map.entry("{\"\":\"\",\" \":\" \"}", "{\"\":\"\",\" \":\" \"}"));
        inside.forEach((text, canonical) -> assertThat(ShoplineAsiaCanonicalJson.of(text)).as(text).isEqualTo(canonical));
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
