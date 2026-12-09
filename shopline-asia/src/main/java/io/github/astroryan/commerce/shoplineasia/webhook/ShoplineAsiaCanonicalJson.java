package io.github.astroryan.commerce.shoplineasia.webhook;

import java.util.Map;
import java.util.TreeMap;

/**
 * The text SHOPLINE Asia signs for a webhook payload: what JavaScript's
 * {@code JSON.stringify(sortByKeys(payload))} gives, built from the body as it arrived.
 *
 * <ul>
 *   <li>The keys of every object are sorted (by UTF-16 code unit, as JavaScript sorts strings);
 *       there is no whitespace.</li>
 *   <li>A number is copied character by character: {@code 10} stays {@code 10} and {@code 10.0}
 *       stays {@code 10.0}. Reading it into a Java number would change one into the other.</li>
 *   <li>A string is written the way {@code JSON.stringify} writes it: only the quote, the
 *       backslash and control characters are escaped. {@code <}, {@code >} and {@code &} are
 *       literal, also when they arrived as {@code <}, {@code >} and {@code &}
 *       (the "escape string" table of the documentation).</li>
 * </ul>
 * It never goes through the SDK's mapper: the body is not trusted yet when this runs.
 *
 * Source: https://shopline-developers.readme.io/docs/webhook-signature (read 2026-12-09).
 */
final class ShoplineAsiaCanonicalJson {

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
        // As in JavaScript, the last value of a repeated key stays
        Map<String, String> members = new TreeMap<>();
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
                members.put(key, member.toString());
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

    /** Reads a string token and returns its characters, escapes resolved. */
    private String string() {
        at++;
        StringBuilder text = new StringBuilder();
        while (true) {
            char c = next();
            if (c == '"') {
                return text.toString();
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
                    try {
                        text.append((char) Integer.parseInt(json.substring(at, at + 4), 16));
                    } catch (NumberFormatException e) {
                        throw malformed("a \\u escape that is not hexadecimal");
                    }
                    at += 4;
                }
                default -> throw malformed("an unknown escape");
            }
        }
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
        out.append(json, start, at);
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
