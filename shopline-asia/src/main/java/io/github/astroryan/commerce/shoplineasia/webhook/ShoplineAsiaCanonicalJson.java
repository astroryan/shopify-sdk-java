package io.github.astroryan.commerce.shoplineasia.webhook;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * The text SHOPLINE Asia signs for a webhook payload. The documentation defines it by the code of
 * a JavaScript receiver: {@code JSON.stringify(sortByKeys(req.body))}, where {@code req.body} is the
 * body after {@code JSON.parse}. This class gives, from the body as it arrived, the text that
 * receiver computes; a delivery the documented receiver accepts is accepted here, and no other.
 *
 * <ul>
 *   <li>There is no whitespace, and the elements of an array keep their order.</li>
 *   <li>The keys of every object are in the order of a JavaScript object that was filled in sorted
 *       order: keys that are array indexes ({@code "0"}, {@code "7"}, {@code "10"}) first, by their
 *       number, then every other key by UTF-16 code unit, as JavaScript sorts strings.</li>
 *   <li>A number is written as JavaScript writes the number it parsed: {@code 10.0} is {@code 10},
 *       {@code 1e3} is {@code 1000}, {@code -0.50} is {@code -0.5}, and an integer beyond 2^53 loses
 *       its last digits ({@code 12345678901234567890123} is {@code 1.2345678901234568e+22}). The
 *       documentation names the first case: a receiver that turns {@code "quantity": 10} into
 *       {@code 10.0} computes another signature.</li>
 *   <li>A string is written the way {@code JSON.stringify} writes it: only the quote, the
 *       backslash and control characters are escaped. {@code <}, {@code >} and {@code &} are
 *       literal, also when they arrived as {@code <}, {@code >} and {@code &}
 *       (the "escape string" table of the documentation).</li>
 *   <li><b>A key that occurs twice in one object is refused.</b> JavaScript keeps the last value,
 *       so the signature would cover that one, while another reader of the same body may take the
 *       first. A body that two readers can understand differently is not verified at all.</li>
 *   <li><b>A number too large for a JavaScript number is refused</b> ({@code 1e400}). The documented
 *       receiver reads it as {@code Infinity} and {@code JSON.stringify} writes that as
 *       {@code null}, so its signature would cover {@code null} where the body has a number: again
 *       one body with two meanings. This is a restriction of the protocol as the SDK takes it, not
 *       an oversight; a signer that is itself JavaScript cannot have sent such a number. A number
 *       too small is zero, as in JavaScript.</li>
 *   <li><b>Text that is not JSON is refused</b> before anything is made of it: the grammar is that
 *       of RFC 8259 and no wider. In particular a control character stands in a string only as an
 *       escape, an escape is {@code \}{@code u} with exactly four hexadecimal digits or one of the eight
 *       short forms, a number has no leading zero, plus sign or bare point, the only white space is
 *       space, tab, line feed and carriage return, and nothing follows the one value. Otherwise bytes
 *       that a strict reader of {@code body()} rejects could carry the signature of a valid
 *       document.</li>
 * </ul>
 * It never goes through the SDK's mapper: the body is not trusted yet when this runs.
 *
 * <p>The number text is checked against a JavaScript engine: {@code src/test/resources/webhook/javascript-numbers.tsv}
 * holds what node writes for some 2,600 numbers (both sides of powers of two, subnormals, the
 * thresholds of the exponent form, integers beyond 2^53), written by
 * {@code spec/tools/javascript_numbers.py}.
 *
 * <p>What the documentation does not say, and only a delivery from a real store can settle: whether
 * {@code sortByKeys} also sorts the objects inside an array (done here), how it orders keys that are
 * not lower-case ASCII (code units here), whether SHOPLINE ever sends an integer-like key, a
 * fraction, an exponent or an integer beyond 2^53, and whether its own signer writes numbers and
 * the characters {@code < > &} as a JavaScript receiver does. The documented test vector has only
 * strings and lower-case keys.
 *
 * Source: https://shopline-developers.readme.io/docs/webhook-signature (read 2026-12-09).
 */
final class ShoplineAsiaCanonicalJson {

    /** JavaScript's order of the own keys of an object: array indexes by number, then the rest by code unit. */
    private static final Comparator<String> JAVASCRIPT_KEY_ORDER = (a, b) -> {
        long indexA = arrayIndex(a);
        long indexB = arrayIndex(b);
        if (indexA >= 0 || indexB >= 0) {
            return indexA >= 0 && indexB >= 0 ? Long.compare(indexA, indexB) : (indexA >= 0 ? -1 : 1);
        }
        return a.compareTo(b);
    };
    private static final Pattern NUMBER = Pattern.compile("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?");

    /** Deeper nesting is refused: the body is unauthenticated input. */
    private static final int MAX_DEPTH = 100;

    private final String json;
    private int at;

    private ShoplineAsiaCanonicalJson(String json) {
        this.json = json;
    }

    /** @throws IllegalArgumentException when the text is not one JSON value */
    static String of(String json) {
        ShoplineAsiaCanonicalJson reader = new ShoplineAsiaCanonicalJson(json);
        StringBuilder out = new StringBuilder(json.length());
        reader.value(out, 0);
        reader.skipWhitespace();
        if (reader.at != json.length()) {
            throw reader.malformed("text after the JSON value");
        }
        return out.toString();
    }

    private void value(StringBuilder out, int depth) {
        if (depth > MAX_DEPTH) {
            throw malformed("nesting deeper than " + MAX_DEPTH);
        }
        skipWhitespace();
        char c = peek();
        if (c == '{') {
            object(out, depth);
        } else if (c == '[') {
            array(out, depth);
        } else if (c == '"') {
            write(string(), out);
        } else if (c == '-' || (c >= '0' && c <= '9')) {
            number(out);
        } else {
            literal(out);
        }
    }

    private void object(StringBuilder out, int depth) {
        at++;
        Map<String, String> members = new TreeMap<>(JAVASCRIPT_KEY_ORDER);
        skipWhitespace();
        if (peek() == '}') {
            at++;
        } else {
            while (true) {
                skipWhitespace();
                if (peek() != '"') {
                    throw malformed("a key must be a string");
                }
                String key = string();
                skipWhitespace();
                expect(':');
                StringBuilder member = new StringBuilder();
                value(member, depth + 1);
                if (members.put(key, member.toString()) != null) {
                    // The signer keeps the last value and another reader may keep the first
                    throw malformed("a key occurs twice in one object");
                }
                skipWhitespace();
                if (peek() == ',') {
                    at++;
                } else {
                    expect('}');
                    break;
                }
            }
        }
        out.append('{');
        boolean first = true;
        for (Map.Entry<String, String> member : members.entrySet()) {
            if (!first) {
                out.append(',');
            }
            first = false;
            write(member.getKey(), out);
            out.append(':').append(member.getValue());
        }
        out.append('}');
    }

    private void array(StringBuilder out, int depth) {
        at++;
        out.append('[');
        skipWhitespace();
        if (peek() == ']') {
            at++;
        } else {
            while (true) {
                value(out, depth + 1);
                skipWhitespace();
                if (peek() == ',') {
                    at++;
                    out.append(',');
                } else {
                    expect(']');
                    break;
                }
            }
        }
        out.append(']');
    }

    /**
     * Reads a string token and returns its characters, escapes resolved. The token is the one of
     * RFC 8259, section 7: no control character below U+0020 stands in it unescaped, and an escape
     * is one of the eight two-character forms or {@code \}{@code u} and four hexadecimal digits.
     */
    private String string() {
        at++;
        StringBuilder text = new StringBuilder();
        while (true) {
            char c = next();
            if (c == '"') {
                return text.toString();
            }
            if (c < 0x20) {
                at--;
                throw malformed("a control character in a string must be escaped");
            }
            if (c != '\\') {
                text.append(c);
                continue;
            }
            char escaped = next();
            switch (escaped) {
                case '"', '\\', '/' -> text.append(escaped);
                case 'b' -> text.append('\b');
                case 'f' -> text.append('\f');
                case 'n' -> text.append('\n');
                case 'r' -> text.append('\r');
                case 't' -> text.append('\t');
                case 'u' -> {
                    if (at + 4 > json.length()) {
                        throw malformed("an unfinished \\u escape");
                    }
                    // Four of 0-9, a-f, A-F and nothing else: no sign, and no digit of another script
                    int code = 0;
                    for (int i = 0; i < 4; i++) {
                        int digit = hexadecimal(json.charAt(at + i));
                        if (digit < 0) {
                            throw malformed("a \\u escape that is not four hexadecimal digits");
                        }
                        code = code * 16 + digit;
                    }
                    text.append((char) code);
                    at += 4;
                }
                default -> throw malformed("an unknown escape");
            }
        }
    }

    private static int hexadecimal(char c) {
        if (c >= '0' && c <= '9') {
            return c - '0';
        }
        if (c >= 'a' && c <= 'f') {
            return c - 'a' + 10;
        }
        if (c >= 'A' && c <= 'F') {
            return c - 'A' + 10;
        }
        return -1;
    }

    /** Writes a string as {@code JSON.stringify} does. */
    private static void write(String text, StringBuilder out) {
        out.append('"');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    boolean loneSurrogate = Character.isSurrogate(c) && !(
                        (Character.isHighSurrogate(c) && i + 1 < text.length() && Character.isLowSurrogate(text.charAt(i + 1)))
                            || (Character.isLowSurrogate(c) && i > 0 && Character.isHighSurrogate(text.charAt(i - 1))));
                    if (c < 0x20 || loneSurrogate) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
    }

    private void number(StringBuilder out) {
        int start = at;
        while (at < json.length() && "+-0123456789.eE".indexOf(json.charAt(at)) >= 0) {
            at++;
        }
        String token = json.substring(start, at);
        if (!NUMBER.matcher(token).matches()) {
            at = start;
            throw malformed("not a number");
        }
        double value = Double.parseDouble(token);
        if (Double.isInfinite(value)) {
            // Decided, not overlooked: see "A number too large" in the description of the class
            at = start;
            throw malformed("a number beyond the range of a JavaScript number");
        }
        out.append(javaScriptNumber(value, token));
    }

    /**
     * The text of {@code Number.prototype.toString} (ECMAScript, Number::toString with radix 10): the
     * fewest significant digits that give the same number back; of several such digit strings the one
     * closest to the number, and of two equally close the even one; without an exponent from 1e-6
     * up to (not including) 1e21. Negative zero is {@code 0}, as {@code JSON.stringify} writes it.
     */
    static String javaScriptNumber(double value) {
        return javaScriptNumber(value, null);
    }

    /** @param token the JSON number the value was read from, when there is one: it can save the search for the digits */
    private static String javaScriptNumber(double value, String token) {
        if (value == 0) {
            // JSON.stringify(-0) is "0"
            return "0";
        }
        String sign = value < 0 ? "-" : "";
        double magnitude = Math.abs(value);
        if (magnitude < 0x1p53 && magnitude == Math.rint(magnitude)) {
            // An integer below 2^53 is written with all its digits: its neighbours are other integers
            return sign + (long) magnitude;
        }
        BigDecimal shortest = token != null ? asWritten(token, magnitude) : null;
        if (shortest == null) {
            shortest = shortestDigits(magnitude);
        }
        shortest = shortest.stripTrailingZeros();
        String digits = shortest.unscaledValue().toString();
        int count = digits.length();
        // The number is 0.digits times ten to the power of point
        int point = count - shortest.scale();
        if (count <= point && point <= 21) {
            return sign + digits + "0".repeat(point - count);
        }
        if (0 < point && point <= 21) {
            return sign + digits.substring(0, point) + "." + digits.substring(point);
        }
        if (-6 < point && point <= 0) {
            return sign + "0." + "0".repeat(-point) + digits;
        }
        int exponent = point - 1;
        return sign + digits.charAt(0) + (count > 1 ? "." + digits.substring(1) : "")
            + "e" + (exponent < 0 ? "-" : "+") + Math.abs(exponent);
    }

    /**
     * The digits of a number as its token wrote them, when those are already the shortest: a decimal
     * of at most 15 significant digits is the only one of that length or less that is read as its
     * number (15 digits survive the way through a binary64 number and back), as long as the number is
     * not subnormal. Null when that cannot be said, and for a token too long to be worth reading twice.
     */
    private static BigDecimal asWritten(String token, double magnitude) {
        if (token.length() > 40 || magnitude < Double.MIN_NORMAL) {
            return null;
        }
        BigDecimal written = new BigDecimal(token).abs().stripTrailingZeros();
        return written.precision() <= 15 ? written : null;
    }

    /**
     * The shortest decimal that is read as this number, found exactly: for a count of significant
     * digits, the two decimals of that length next to the number's exact value are tried (the one
     * below and the one above; if any decimal of that length is read as the number, one of these
     * is). The smallest count for which one of them is read as the number is searched by halving:
     * a count that works keeps working when it grows, and 17 always works.
     *
     * <p>The earlier version tried only the nearest decimal of each length. Next to a power of two
     * the numbers below are twice as dense as those above, so the nearest decimal can lie outside the
     * range that is read as the number while the other one lies inside: 2^-24 is
     * {@code 5.9604644775390625e-8} exactly, and JavaScript writes {@code 5.960464477539063e-8}.
     */
    private static BigDecimal shortestDigits(double magnitude) {
        BigDecimal exact = new BigDecimal(magnitude);
        int low = 1;
        int high = 17;
        while (low < high) {
            int middle = (low + high) / 2;
            if (readAs(exact, middle, magnitude) != null) {
                high = middle;
            } else {
                low = middle + 1;
            }
        }
        BigDecimal shortest = readAs(exact, low, magnitude);
        // Cannot happen for a finite number: 17 digits identify every binary64 number
        return shortest != null ? shortest : exact;
    }

    /** The decimal of {@code precision} significant digits that is read as the number and is closest to it; null when none is. */
    private static BigDecimal readAs(BigDecimal exact, int precision, double magnitude) {
        BigDecimal below = exact.round(new MathContext(precision, RoundingMode.DOWN));
        BigDecimal above = exact.round(new MathContext(precision, RoundingMode.UP));
        boolean belowIsRead = Double.parseDouble(below.toString()) == magnitude;
        boolean aboveIsRead = Double.parseDouble(above.toString()) == magnitude;
        if (belowIsRead && aboveIsRead) {
            int nearer = exact.subtract(below).compareTo(above.subtract(exact));
            if (nearer != 0) {
                return nearer < 0 ? below : above;
            }
            // Equally close: the one whose last digit is even
            return below.unscaledValue().testBit(0) ? above : below;
        }
        return belowIsRead ? below : aboveIsRead ? above : null;
    }

    /** The number of a key that JavaScript treats as an array index (0 to 2^32 - 2, written canonically), or -1. */
    private static long arrayIndex(String key) {
        if (key.isEmpty() || key.length() > 10 || (key.length() > 1 && key.charAt(0) == '0')) {
            return -1;
        }
        long index = 0;
        for (int i = 0; i < key.length(); i++) {
            char c = key.charAt(i);
            if (c < '0' || c > '9') {
                return -1;
            }
            index = index * 10 + (c - '0');
        }
        return index <= 4294967294L ? index : -1;
    }

    private void literal(StringBuilder out) {
        for (String word : new String[] {"true", "false", "null"}) {
            if (json.startsWith(word, at)) {
                at += word.length();
                out.append(word);
                return;
            }
        }
        throw malformed("an unexpected character");
    }

    private void skipWhitespace() {
        while (at < json.length() && " \t\n\r".indexOf(json.charAt(at)) >= 0) {
            at++;
        }
    }

    private char peek() {
        if (at >= json.length()) {
            throw malformed("the text ends early");
        }
        return json.charAt(at);
    }

    private char next() {
        char c = peek();
        at++;
        return c;
    }

    private void expect(char wanted) {
        if (next() != wanted) {
            at--;
            throw malformed("'" + wanted + "' expected");
        }
    }

    private IllegalArgumentException malformed(String what) {
        return new IllegalArgumentException("Not JSON at character " + at + ": " + what);
    }
}
