package io.github.astroryan.commerce.http;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Reads from a raw GraphQL document whether the request may be sent a second time when it is
 * unknown whether the platform processed the first one (an HTTP 5xx, for example).
 *
 * A request is replay-safe when its document contains no mutation, or when <b>every root field of
 * every mutation</b> in the document carries an idempotency key of its own: the directive
 * {@code @idempotent(key: ..)} on the root field, or an argument {@code idempotencyKey: ..} of the root
 * field. The key must be a value Shopify can recognise a duplicate by: a string literal that is not
 * blank, or a variable whose value in {@code variables} is a string that is not blank. Not a key: an
 * alias or a selection named {@code idempotencyKey}, {@code null}, an empty string, a variable without
 * a value (a default in the document is not read), and a key somewhere below the root field. One
 * keyed root field does not protect another, and a root selection that is a fragment cannot be
 * judged. Whatever cannot be established from the document and the variables counts as not safe,
 * also a document that cannot be read.
 *
 * Both forms of the key are Shopify's; a platform without idempotency keys decides with
 * {@link #isMutation} alone.
 */
public final class GraphQlOperationInspector {

    private static final String IDEMPOTENCY_KEY = "idempotencyKey";
    private static final String IDEMPOTENT = "idempotent";

    private GraphQlOperationInspector() {
    }

    public static ReplaySafety replaySafety(String document, Map<String, Object> variables) {
        if (document == null || document.isBlank()) {
            return ReplaySafety.UNSAFE;
        }
        try {
            for (RootField field : new Parser(document).mutationRootFields()) {
                if (field == null || !isKey(field.key, variables)) {
                    return ReplaySafety.UNSAFE;
                }
            }
            return ReplaySafety.SAFE;
        } catch (UnreadableDocument unreadable) {
            return ReplaySafety.UNSAFE;
        }
    }

    /**
     * Whether the document defines a mutation, decided from its operation definitions. A document
     * that cannot be read counts as one.
     */
    public static boolean isMutation(String document) {
        if (document == null) {
            return false;
        }
        try {
            Parser parser = new Parser(document);
            parser.mutationRootFields();
            return parser.mutation;
        } catch (UnreadableDocument unreadable) {
            return true;
        }
    }

    private static boolean isKey(Value key, Map<String, Object> variables) {
        if (key == null) {
            return false;
        }
        Object value = key.variable ? (variables != null ? variables.get(key.text) : null) : key.text;
        return value instanceof String text && !text.isBlank();
    }

    /**
     * A value of the document, as far as a key is concerned.
     *
     * @param variable whether it is a variable reference, with the variable's name as text
     * @param text     the content of a string literal; null for every other literal
     */
    private record Value(boolean variable, String text) {
        static final Value OTHER = new Value(false, null);
    }

    /** @param key the value of the root field's idempotency key, or null without one */
    private record RootField(Value key) {
    }

    private static final class UnreadableDocument extends RuntimeException {
        UnreadableDocument(String message) {
            super(message, null, false, false);
        }
    }

    /** A recursive-descent reader of an executable document, down to the root fields of its mutations. */
    private static final class Parser {

        private final String document;
        private int position;
        boolean mutation;

        Parser(String document) {
            this.document = document;
        }

        /** The root fields of all mutations; a null entry is a root selection that is not a field. */
        List<RootField> mutationRootFields() {
            List<RootField> fields = new ArrayList<>();
            while (peek() != '\0') {
                if (peek() == '{') {
                    skipBalanced('{', '}');
                    continue;
                }
                String keyword = name();
                switch (keyword) {
                    case "query", "subscription" -> {
                        operationHead();
                        skipBalanced('{', '}');
                    }
                    case "mutation" -> {
                        mutation = true;
                        operationHead();
                        rootSelections(fields);
                    }
                    case "fragment" -> {
                        name();
                        if (!name().equals("on")) {
                            throw new UnreadableDocument("fragment without a type condition");
                        }
                        name();
                        directives();
                        skipBalanced('{', '}');
                    }
                    default -> throw new UnreadableDocument("not an executable definition: " + keyword);
                }
            }
            return fields;
        }

        // The name, the variable definitions and the directives of an operation
        private void operationHead() {
            if (isNameStart(peek())) {
                name();
            }
            if (peek() == '(') {
                skipBalanced('(', ')');
            }
            directives();
        }

        private void rootSelections(List<RootField> fields) {
            expect('{');
            if (peek() == '}') {
                throw new UnreadableDocument("empty selection set");
            }
            while (peek() != '}') {
                if (peek() == '.') {
                    // A fragment spread or an inline fragment: its fields are not read
                    if (!document.startsWith("...", position)) {
                        throw new UnreadableDocument("'...' was expected at " + position);
                    }
                    fields.add(null);
                    position += 3;
                    if (isNameStart(peek()) && !lookingAtWord("on")) {
                        name();
                        directives();
                    } else {
                        if (lookingAtWord("on")) {
                            name();
                            name();
                        }
                        directives();
                        skipBalanced('{', '}');
                    }
                    continue;
                }
                name();
                if (peek() == ':') {
                    // The name read was an alias
                    position++;
                    name();
                }
                Value key = peek() == '(' ? arguments(IDEMPOTENCY_KEY) : null;
                Value directiveKey = directives();
                if (peek() == '{') {
                    skipBalanced('{', '}');
                }
                fields.add(new RootField(key != null ? key : directiveKey));
            }
            position++;
        }

        // Reads directives; returns the key of @idempotent(key: ..) when it is among them
        private Value directives() {
            Value key = null;
            while (peek() == '@') {
                position++;
                String directive = name();
                Value argument = peek() == '(' ? arguments("key") : null;
                if (directive.equals(IDEMPOTENT) && argument != null) {
                    key = argument;
                }
            }
            return key;
        }

        // Reads "(name: value ...)"; returns the value of the argument wanted, or null without it
        private Value arguments(String wanted) {
            expect('(');
            Value found = null;
            while (peek() != ')') {
                String argument = name();
                expect(':');
                Value value = value();
                if (argument.equals(wanted)) {
                    found = value;
                }
            }
            position++;
            return found;
        }

        private Value value() {
            char c = peek();
            if (c == '$') {
                position++;
                return new Value(true, name());
            }
            if (c == '"') {
                String text = string();
                // Escapes are not resolved here, so a string with one is not taken for a key
                return text.indexOf('\\') >= 0 ? Value.OTHER : new Value(false, text);
            }
            if (c == '[') {
                skipBalanced('[', ']');
                return Value.OTHER;
            }
            if (c == '{') {
                skipBalanced('{', '}');
                return Value.OTHER;
            }
            // A number, an enum value, true, false or null
            int start = position;
            while (position < document.length() && (Character.isLetterOrDigit(document.charAt(position))
                || "_-+.".indexOf(document.charAt(position)) >= 0)) {
                position++;
            }
            if (position == start) {
                throw new UnreadableDocument("a value was expected at " + start);
            }
            return Value.OTHER;
        }

        // The next character that is not ignored (white space, commas, comments), or '\0' at the end
        private char peek() {
            while (position < document.length()) {
                char c = document.charAt(position);
                if (c == '#') {
                    while (position < document.length() && document.charAt(position) != '\n') {
                        position++;
                    }
                } else if (Character.isWhitespace(c) || c == ',' || c == '﻿') {
                    position++;
                } else {
                    return c;
                }
            }
            return '\0';
        }

        private void expect(char c) {
            if (peek() != c) {
                throw new UnreadableDocument("'" + c + "' was expected at " + position);
            }
            position++;
        }

        private static boolean isNameStart(char c) {
            return c == '_' || (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
        }

        private boolean lookingAtWord(String word) {
            peek();
            int end = position + word.length();
            return document.startsWith(word, position)
                && (end >= document.length() || !(isNameStart(document.charAt(end)) || Character.isDigit(document.charAt(end))));
        }

        private String name() {
            if (!isNameStart(peek())) {
                throw new UnreadableDocument("a name was expected at " + position);
            }
            int start = position;
            while (position < document.length()
                && (isNameStart(document.charAt(position)) || Character.isDigit(document.charAt(position)))) {
                position++;
            }
            return document.substring(start, position);
        }

        // Skips from the opening bracket to its partner, over strings, comments and nested brackets
        private void skipBalanced(char open, char close) {
            expect(open);
            int depth = 1;
            while (depth > 0) {
                char c = peek();
                if (c == '\0') {
                    throw new UnreadableDocument("'" + close + "' is missing");
                }
                if (c == '"') {
                    string();
                    continue;
                }
                if (c == open) {
                    depth++;
                } else if (c == close) {
                    depth--;
                }
                position++;
            }
        }

        // Reads a string or a block string that starts at the position; returns its content, escapes unresolved
        private String string() {
            int length = document.length();
            if (document.startsWith("\"\"\"", position)) {
                int start = position + 3;
                int end = document.indexOf("\"\"\"", start);
                while (end > 0 && document.charAt(end - 1) == '\\') {
                    end = document.indexOf("\"\"\"", end + 3);
                }
                if (end < 0) {
                    throw new UnreadableDocument("a block string does not end");
                }
                position = end + 3;
                return document.substring(start, end);
            }
            int start = position + 1;
            int i = start;
            while (i < length && document.charAt(i) != '"') {
                if (document.charAt(i) == '\n') {
                    throw new UnreadableDocument("a string does not end");
                }
                i += document.charAt(i) == '\\' ? 2 : 1;
            }
            if (i >= length) {
                throw new UnreadableDocument("a string does not end");
            }
            position = i + 1;
            return document.substring(start, i);
        }
    }
}
