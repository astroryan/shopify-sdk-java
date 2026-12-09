package io.github.astroryan.commerce.http;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Reads from a raw GraphQL document whether the request may be sent a second time when it is
 * unknown whether the platform processed the first one (an HTTP 5xx, for example).
 *
 * A request is replay-safe when its document contains no mutation, or when <b>every root field of
 * every mutation</b> in the document carries an idempotency key of its own, in a form the schema
 * supports for that field ({@link GraphQlIdempotency}): the directive {@code @idempotent(key: ..)} on a
 * root field that documents the directive, or the argument {@code idempotencyKey: ..} of a root field
 * that has it. The key must be a value the platform can recognise a duplicate by: a string literal
 * that is not blank, or a variable whose value in the variables sent is a string that is not blank.
 * Not a key: an alias or a selection named {@code idempotencyKey}, {@code null}, an empty string, a
 * variable without a value (a default in the document is not read), a key somewhere below the root
 * field (also inside an input object), a directive or an argument given twice, and either form on a
 * root field that is not named for it. One keyed root field does not protect another, and a root
 * selection that is a fragment cannot be judged. Every mutation of the document is judged, whichever
 * one {@code operationName} selects.
 *
 * The document is read with the lexical and the syntactic grammar of the GraphQL specification
 * (October 2021) for an executable document, and <b>every doubt is not safe</b>: a character or a
 * token the grammar does not allow at its place, a definition that is not an operation or a fragment
 * (also a description before one), input that is left over, an end of input inside a construct and
 * a nesting deeper than {@value #MAX_DEPTH} all give {@link ReplaySafety#UNSAFE}. Ignored between
 * tokens are exactly: the byte order mark, tab, space, the line terminators (line feed, carriage
 * return, and both together), commas, and comments, which end at a line feed or a carriage return.
 *
 * A platform without idempotency keys decides with {@link #isMutation} alone.
 */
public final class GraphQlOperationInspector {

    /** The argument of the idempotency directive that holds the key. */
    private static final String DIRECTIVE_KEY = "key";
    static final int MAX_DEPTH = 200;

    private GraphQlOperationInspector() {
    }

    /**
     * @param variables   the variables as they are sent; null for none
     * @param idempotency the fields of the platform's schema that take a key; null for none
     */
    public static ReplaySafety replaySafety(String document, Map<String, ?> variables, GraphQlIdempotency idempotency) {
        return replaySafety(document, idempotency,
            name -> variables != null && variables.get(name) instanceof String text ? text : null);
    }

    /**
     * The same for the variables of a request body that was already written as JSON.
     *
     * @param variables the {@code variables} member of the body; null for none
     */
    static ReplaySafety replaySafetyOfSent(String document, JsonNode variables, GraphQlIdempotency idempotency) {
        return replaySafety(document, idempotency, name -> {
            JsonNode value = variables != null && variables.isObject() ? variables.get(name) : null;
            return value != null && value.isTextual() ? value.textValue() : null;
        });
    }

    private static ReplaySafety replaySafety(String document, GraphQlIdempotency idempotency, Function<String, String> stringVariable) {
        if (document == null) {
            return ReplaySafety.UNSAFE;
        }
        GraphQlIdempotency rules = idempotency != null ? idempotency : GraphQlIdempotency.NONE;
        try {
            for (RootField field : new Parser(document).mutationRootFields()) {
                if (field == null || !isKeyed(field, rules, stringVariable)) {
                    return ReplaySafety.UNSAFE;
                }
            }
            return ReplaySafety.SAFE;
        } catch (UnreadableDocument | StackOverflowError unreadable) {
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
        } catch (UnreadableDocument | StackOverflowError unreadable) {
            return true;
        }
    }

    private static boolean isKeyed(RootField field, GraphQlIdempotency rules, Function<String, String> stringVariable) {
        if (rules.directive() != null && rules.directiveFields().contains(field.name)) {
            List<Directive> directives = field.directives.stream().filter(d -> d.name.equals(rules.directive())).toList();
            // The directive is not repeatable: twice is a document the platform refuses, or worse
            return directives.size() == 1 && isKey(directives.get(0).arguments.get(DIRECTIVE_KEY), stringVariable);
        }
        if (rules.keyArgument() != null && rules.keyArgumentFields().contains(field.name)) {
            return isKey(field.arguments.get(rules.keyArgument()), stringVariable);
        }
        return false;
    }

    private static boolean isKey(Value key, Function<String, String> stringVariable) {
        if (key == null) {
            return false;
        }
        String text = key.variable ? stringVariable.apply(key.text) : key.text;
        return text != null && !blank(text);
    }

    // Wider than any platform's notion of blank on purpose: a key of invisible characters only is no key
    private static boolean blank(String text) {
        return text.codePoints().allMatch(c -> Character.isWhitespace(c) || Character.isSpaceChar(c)
            || Character.isISOControl(c) || Character.getType(c) == Character.FORMAT);
    }

    /**
     * A value of the document, as far as a key is concerned.
     *
     * @param variable whether it is a variable reference, with the variable's name as text
     * @param text     the value of a string literal; null for every other literal
     */
    private record Value(boolean variable, String text) {
        static final Value OTHER = new Value(false, null);
    }

    private record Directive(String name, Map<String, Value> arguments) {
    }

    /** A root field of a mutation: its name (not its alias), its arguments and its directives. */
    private record RootField(String name, Map<String, Value> arguments, List<Directive> directives) {
    }

    private static final class UnreadableDocument extends RuntimeException {
        UnreadableDocument(String message) {
            super(message, null, false, false);
        }
    }

    private enum Kind { END, PUNCTUATOR, NAME, INT, FLOAT, STRING }

    /** @param text the punctuator, the name, the number as written, or the value of the string */
    private record Token(Kind kind, String text) {
        boolean is(String punctuator) {
            return kind == Kind.PUNCTUATOR && text.equals(punctuator);
        }
    }

    /** The lexical grammar: section 2.1 of the specification. */
    private static final class Lexer {

        private static final Token END = new Token(Kind.END, "");

        private final String source;
        private int position;

        Lexer(String source) {
            this.source = source;
        }

        Token next() {
            skipIgnored();
            if (position >= source.length()) {
                return END;
            }
            char c = source.charAt(position);
            switch (c) {
                case '!', '$', '&', '(', ')', ':', '=', '@', '[', ']', '{', '|', '}' -> {
                    position++;
                    return new Token(Kind.PUNCTUATOR, String.valueOf(c));
                }
                case '.' -> {
                    if (!source.startsWith("...", position)) {
                        throw new UnreadableDocument("'...' was expected at " + position);
                    }
                    position += 3;
                    return new Token(Kind.PUNCTUATOR, "...");
                }
                case '"' -> {
                    return source.startsWith("\"\"\"", position) ? blockString() : string();
                }
                default -> {
                    if (isNameStart(c)) {
                        return name();
                    }
                    if (c == '-' || isDigit(c)) {
                        return number();
                    }
                    throw new UnreadableDocument("a character that starts no token at " + position);
                }
            }
        }

        // Ignored: UnicodeBOM, WhiteSpace (tab, space), LineTerminator, Comment, Comma. Nothing else.
        private void skipIgnored() {
            while (position < source.length()) {
                char c = source.charAt(position);
                if (c == '﻿' || c == '\t' || c == ' ' || c == '\n' || c == '\r' || c == ',') {
                    position++;
                } else if (c == '#') {
                    position++;
                    while (position < source.length() && source.charAt(position) != '\n' && source.charAt(position) != '\r') {
                        position += sourceCharacter();
                    }
                } else {
                    return;
                }
            }
        }

        // SourceCharacter: tab, line feed, carriage return and everything from U+0020; returns its length in chars
        private int sourceCharacter() {
            char c = source.charAt(position);
            if (c < ' ' && c != '\t' && c != '\n' && c != '\r') {
                throw new UnreadableDocument("a control character at " + position);
            }
            if (Character.isHighSurrogate(c)) {
                if (position + 1 < source.length() && Character.isLowSurrogate(source.charAt(position + 1))) {
                    return 2;
                }
                throw new UnreadableDocument("half a surrogate pair at " + position);
            }
            if (Character.isLowSurrogate(c)) {
                throw new UnreadableDocument("half a surrogate pair at " + position);
            }
            return 1;
        }

        private Token name() {
            int start = position;
            while (position < source.length() && (isNameStart(source.charAt(position)) || isDigit(source.charAt(position)))) {
                position++;
            }
            return new Token(Kind.NAME, source.substring(start, position));
        }

        // IntValue and FloatValue, neither followed by a digit, a dot or the start of a name
        private Token number() {
            int start = position;
            if (source.charAt(position) == '-') {
                position++;
            }
            if (position < source.length() && source.charAt(position) == '0') {
                position++;
            } else {
                digits();
            }
            boolean isFloat = false;
            if (position < source.length() && source.charAt(position) == '.') {
                position++;
                digits();
                isFloat = true;
            }
            if (position < source.length() && (source.charAt(position) == 'e' || source.charAt(position) == 'E')) {
                position++;
                if (position < source.length() && (source.charAt(position) == '+' || source.charAt(position) == '-')) {
                    position++;
                }
                digits();
                isFloat = true;
            }
            if (position < source.length()) {
                char next = source.charAt(position);
                if (isDigit(next) || next == '.' || isNameStart(next)) {
                    throw new UnreadableDocument("a number does not end at " + position);
                }
            }
            return new Token(isFloat ? Kind.FLOAT : Kind.INT, source.substring(start, position));
        }

        private void digits() {
            int start = position;
            while (position < source.length() && isDigit(source.charAt(position))) {
                position++;
            }
            if (position == start) {
                throw new UnreadableDocument("a digit was expected at " + position);
            }
        }

        private Token string() {
            StringBuilder value = new StringBuilder();
            position++;
            while (true) {
                if (position >= source.length()) {
                    throw new UnreadableDocument("a string does not end");
                }
                char c = source.charAt(position);
                if (c == '"') {
                    position++;
                    return new Token(Kind.STRING, value.toString());
                }
                if (c == '\n' || c == '\r') {
                    throw new UnreadableDocument("a line ends inside a string at " + position);
                }
                if (c == '\\') {
                    value.append(escape());
                    continue;
                }
                int length = sourceCharacter();
                value.append(source, position, position + length);
                position += length;
            }
        }

        // EscapedUnicode (four hexadecimal digits) and EscapedCharacter
        private char escape() {
            if (position + 1 >= source.length()) {
                throw new UnreadableDocument("a string does not end");
            }
            char c = source.charAt(position + 1);
            position += 2;
            switch (c) {
                case '"', '\\', '/' -> {
                    return c;
                }
                case 'b' -> {
                    return '\b';
                }
                case 'f' -> {
                    return '\f';
                }
                case 'n' -> {
                    return '\n';
                }
                case 'r' -> {
                    return '\r';
                }
                case 't' -> {
                    return '\t';
                }
                case 'u' -> {
                    if (position + 4 > source.length()) {
                        throw new UnreadableDocument("a string does not end");
                    }
                    int code = 0;
                    for (int i = 0; i < 4; i++) {
                        code = code * 16 + hex(source.charAt(position + i));
                    }
                    position += 4;
                    return (char) code;
                }
                default -> throw new UnreadableDocument("an escape the grammar does not have at " + (position - 2));
            }
        }

        private int hex(char c) {
            if (c >= '0' && c <= '9') {
                return c - '0';
            }
            if (c >= 'a' && c <= 'f') {
                return c - 'a' + 10;
            }
            if (c >= 'A' && c <= 'F') {
                return c - 'A' + 10;
            }
            throw new UnreadableDocument("a hexadecimal digit was expected at " + position);
        }

        // The raw content: enough to tell whether the value is blank, which is all a key is asked
        private Token blockString() {
            StringBuilder value = new StringBuilder();
            position += 3;
            while (true) {
                if (position >= source.length()) {
                    throw new UnreadableDocument("a block string does not end");
                }
                if (source.startsWith("\"\"\"", position)) {
                    position += 3;
                    return new Token(Kind.STRING, value.toString());
                }
                if (source.startsWith("\\\"\"\"", position)) {
                    value.append("\"\"\"");
                    position += 4;
                    continue;
                }
                int length = sourceCharacter();
                value.append(source, position, position + length);
                position += length;
            }
        }

        private static boolean isNameStart(char c) {
            return c == '_' || (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
        }

        private static boolean isDigit(char c) {
            return c >= '0' && c <= '9';
        }
    }

    /** The syntactic grammar of an executable document: sections 2.2 to 2.12 of the specification. */
    private static final class Parser {

        private final Lexer lexer;
        private Token token;
        private int depth;
        boolean mutation;

        Parser(String document) {
            this.lexer = new Lexer(document);
        }

        /** The root fields of all mutations; a null entry is a root selection that is not a field. */
        List<RootField> mutationRootFields() {
            List<RootField> fields = new ArrayList<>();
            advance();
            if (token.kind() == Kind.END) {
                throw new UnreadableDocument("no definition");
            }
            while (token.kind() != Kind.END) {
                if (token.is("{")) {
                    selectionSet(null);
                    continue;
                }
                switch (name()) {
                    case "query", "subscription" -> operation(null);
                    case "mutation" -> {
                        mutation = true;
                        operation(fields);
                    }
                    case "fragment" -> {
                        if (name().equals("on")) {
                            throw new UnreadableDocument("a fragment named on");
                        }
                        if (!name().equals("on")) {
                            throw new UnreadableDocument("a fragment without a type condition");
                        }
                        name();
                        directives(false);
                        selectionSet(null);
                    }
                    default -> throw new UnreadableDocument("not an executable definition");
                }
            }
            return fields;
        }

        // After the operation type: Name? VariableDefinitions? Directives? SelectionSet
        private void operation(List<RootField> rootFields) {
            if (token.kind() == Kind.NAME) {
                advance();
            }
            if (token.is("(")) {
                advance();
                do {
                    expect("$");
                    name();
                    expect(":");
                    type();
                    if (token.is("=")) {
                        advance();
                        value(true);
                    }
                    directives(true);
                } while (!token.is(")"));
                advance();
            }
            directives(false);
            selectionSet(rootFields);
        }

        private void type() {
            if (token.is("[")) {
                advance();
                enter();
                type();
                depth--;
                expect("]");
            } else {
                name();
            }
            if (token.is("!")) {
                advance();
            }
        }

        /** @param rootFields where to record the fields of this set; null below the root and outside a mutation */
        private void selectionSet(List<RootField> rootFields) {
            expect("{");
            enter();
            do {
                if (token.is("...")) {
                    // A fragment spread or an inline fragment: at the root its fields cannot be judged
                    advance();
                    if (token.kind() == Kind.NAME && !token.text().equals("on")) {
                        advance();
                        directives(false);
                    } else {
                        if (token.kind() == Kind.NAME) {
                            advance();
                            name();
                        }
                        directives(false);
                        selectionSet(null);
                    }
                    if (rootFields != null) {
                        rootFields.add(null);
                    }
                    continue;
                }
                String name = name();
                if (token.is(":")) {
                    // The name read was an alias
                    advance();
                    name = name();
                }
                Map<String, Value> arguments = token.is("(") ? arguments(false) : Map.of();
                List<Directive> directives = directives(false);
                if (token.is("{")) {
                    selectionSet(null);
                }
                if (rootFields != null) {
                    rootFields.add(new RootField(name, arguments, directives));
                }
            } while (!token.is("}"));
            advance();
            depth--;
        }

        private List<Directive> directives(boolean constant) {
            List<Directive> directives = new ArrayList<>();
            while (token.is("@")) {
                advance();
                String name = name();
                directives.add(new Directive(name, token.is("(") ? arguments(constant) : Map.of()));
            }
            return directives;
        }

        // "(name: value ...)" with at least one argument; a name given twice is refused
        private Map<String, Value> arguments(boolean constant) {
            expect("(");
            Map<String, Value> arguments = new LinkedHashMap<>();
            do {
                String name = name();
                expect(":");
                if (arguments.put(name, value(constant)) != null) {
                    throw new UnreadableDocument("the argument " + name + " twice");
                }
            } while (!token.is(")"));
            advance();
            return arguments;
        }

        private Value value(boolean constant) {
            if (token.is("$")) {
                if (constant) {
                    throw new UnreadableDocument("a variable where a constant is required");
                }
                advance();
                return new Value(true, name());
            }
            if (token.is("[")) {
                advance();
                enter();
                while (!token.is("]")) {
                    value(constant);
                }
                advance();
                depth--;
                return Value.OTHER;
            }
            if (token.is("{")) {
                advance();
                enter();
                while (!token.is("}")) {
                    name();
                    expect(":");
                    value(constant);
                }
                advance();
                depth--;
                return Value.OTHER;
            }
            Token literal = token;
            switch (literal.kind()) {
                case STRING -> {
                    advance();
                    return new Value(false, literal.text());
                }
                // A number; or true, false, null or an enum value
                case INT, FLOAT, NAME -> {
                    advance();
                    return Value.OTHER;
                }
                default -> throw new UnreadableDocument("a value was expected");
            }
        }

        private void advance() {
            token = lexer.next();
        }

        private void enter() {
            if (++depth > MAX_DEPTH) {
                throw new UnreadableDocument("nested too deep");
            }
        }

        private void expect(String punctuator) {
            if (!token.is(punctuator)) {
                throw new UnreadableDocument("'" + punctuator + "' was expected");
            }
            advance();
        }

        private String name() {
            if (token.kind() != Kind.NAME) {
                throw new UnreadableDocument("a name was expected");
            }
            String name = token.text();
            advance();
            return name;
        }
    }
}
